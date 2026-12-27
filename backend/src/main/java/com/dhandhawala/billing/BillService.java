package com.dhandhawala.billing;

import com.dhandhawala.persistence.BillEntity;
import com.dhandhawala.persistence.BillRepository;
import com.dhandhawala.product.Product;
import com.dhandhawala.product.ProductService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * POS billing: one bill deducts stock for every line and snapshots prices.
 * Duplicate SKUs merge first; if any line fails, deducted lines go back.
 * Bills persist to PostgreSQL when DATABASE_URL is configured and the
 * per-shop bill number continues from the stored maximum.
 */
@Service
public class BillService {

    private final ProductService productService;
    private final Map<String, List<Bill>> billsByShop = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> nextBillNumberByShop = new ConcurrentHashMap<>();
    private final BillRepository billRepository;

    @Autowired
    public BillService(ProductService productService,
                       ObjectProvider<BillRepository> billRepository) {
        this.productService = productService;
        this.billRepository = billRepository.getIfAvailable();
    }

    /** In-memory constructor for unit tests. */
    public BillService(ProductService productService) {
        this.productService = productService;
        this.billRepository = null;
    }

    public Bill createBill(String shopSlug, CreateBillRequest request) {
        Map<String, Integer> quantityBySku = new LinkedHashMap<>();
        for (CreateBillRequest.BillItemRequest item : request.items()) {
            quantityBySku.merge(item.sku().trim().toUpperCase(), item.quantity(), Integer::sum);
        }
        List<Bill.BillLine> lines = new ArrayList<>();
        List<Map.Entry<String, Integer>> deducted = new ArrayList<>();
        long totalPaise = 0;
        try {
            for (Map.Entry<String, Integer> entry : quantityBySku.entrySet()) {
                Product product = productService.getProduct(shopSlug, entry.getKey());
                productService.adjustStock(shopSlug, entry.getKey(), -entry.getValue());
                deducted.add(entry);
                long lineTotalPaise = product.pricePaise() * entry.getValue();
                totalPaise += lineTotalPaise;
                lines.add(new Bill.BillLine(product.sku(), product.name(),
                        product.pricePaise(), entry.getValue(), lineTotalPaise));
            }
        } catch (RuntimeException failure) {
            restore(shopSlug, deducted);
            throw failure;
        }
        long billNumber = billRepository != null
                ? billRepository.maxBillNumber(shopSlug) + 1
                : nextBillNumberByShop.computeIfAbsent(shopSlug, slug -> new AtomicLong())
                        .incrementAndGet();
        Bill bill = new Bill(UUID.randomUUID(), shopSlug, billNumber, List.copyOf(lines),
                totalPaise, request.paymentMethod(), Instant.now());
        if (billRepository != null) {
            try {
                billRepository.save(BillEntity.from(bill));
            } catch (RuntimeException failure) {
                restore(shopSlug, deducted);
                throw failure;
            }
        } else {
            billsByShop.computeIfAbsent(shopSlug, slug -> new ArrayList<>()).add(bill);
        }
        return bill;
    }

    public List<Bill> listBills(String shopSlug) {
        productService.listProducts(shopSlug);
        if (billRepository != null) {
            return billRepository.findByShopSlugOrderByBillNumberAsc(shopSlug)
                    .stream().map(BillEntity::toBill).toList();
        }
        return List.copyOf(billsByShop.getOrDefault(shopSlug, List.of()));
    }

    private void restore(String shopSlug, List<Map.Entry<String, Integer>> deducted) {
        for (Map.Entry<String, Integer> entry : deducted) {
            productService.adjustStock(shopSlug, entry.getKey(), entry.getValue());
        }
    }
}
