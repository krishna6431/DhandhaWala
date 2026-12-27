package com.dhandhawala.billing;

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
import org.springframework.stereotype.Service;

/**
 * POS billing: one bill deducts stock for every line and snapshots prices.
 *
 * Duplicate SKUs in one request are merged first, so stock is checked once
 * for the full quantity. If any line fails (unknown SKU, not enough stock),
 * lines already deducted are put back, so a failed bill never leaves stock
 * half-deducted. With PostgreSQL this whole method becomes one transaction
 * and the database provides that all-or-nothing guarantee instead.
 */
@Service
public class BillService {

    private final ProductService productService;
    private final Map<String, List<Bill>> billsByShop = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> nextBillNumberByShop = new ConcurrentHashMap<>();

    public BillService(ProductService productService) {
        this.productService = productService;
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
                lines.add(new Bill.BillLine(
                        product.sku(), product.name(), product.pricePaise(),
                        entry.getValue(), lineTotalPaise));
            }
        } catch (RuntimeException failure) {
            for (Map.Entry<String, Integer> entry : deducted) {
                productService.adjustStock(shopSlug, entry.getKey(), entry.getValue());
            }
            throw failure;
        }

        long billNumber = nextBillNumberByShop
                .computeIfAbsent(shopSlug, slug -> new AtomicLong())
                .incrementAndGet();
        Bill bill = new Bill(UUID.randomUUID(), shopSlug, billNumber, List.copyOf(lines),
                totalPaise, request.paymentMethod(), Instant.now());
        billsByShop.computeIfAbsent(shopSlug, slug -> new ArrayList<>()).add(bill);
        return bill;
    }

    public List<Bill> listBills(String shopSlug) {
        productService.listProducts(shopSlug);
        return List.copyOf(billsByShop.getOrDefault(shopSlug, List.of()));
    }
}
