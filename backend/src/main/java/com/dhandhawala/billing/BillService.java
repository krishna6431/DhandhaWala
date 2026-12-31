package com.dhandhawala.billing;

import com.dhandhawala.customer.AdjustDueRequest;
import com.dhandhawala.customer.CustomerService;
import com.dhandhawala.idempotency.IdempotencyKey;
import com.dhandhawala.idempotency.IdempotencyOperation;
import com.dhandhawala.idempotency.IdempotencyService;
import com.dhandhawala.idempotency.IdempotentResult;
import com.dhandhawala.idempotency.RequestFingerprint;
import com.dhandhawala.persistence.BillEntity;
import com.dhandhawala.persistence.BillRepository;
import com.dhandhawala.product.Product;
import com.dhandhawala.product.ProductService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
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
 *
 * An UDHAAR bill also posts a DUE entry to the customer's khata via
 * CustomerService, so the bill and the ledger never disagree about
 * who owes what. The customer is validated before stock moves, and
 * if posting the due fails after the bill is saved, the bill is
 * removed and stock restored (compensating actions, since balance,
 * ledger and bill are not yet one transaction - see DESIGN_PATTERNS).
 *
 * Creation accepts an Idempotency-Key like order creation: a retry
 * with the same key and payload replays the first bill, so stock and
 * the UDHAAR khata posting can never double-apply on a double-tap.
 */
@Service
public class BillService {

    private final ProductService productService;
    private final CustomerService customerService;
    private final IdempotencyService idempotencyService;
    private final Map<String, List<Bill>> billsByShop = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> nextBillNumberByShop = new ConcurrentHashMap<>();
    private final BillRepository billRepository;

    @Autowired
    public BillService(ProductService productService, CustomerService customerService,
                       IdempotencyService idempotencyService,
                       ObjectProvider<BillRepository> billRepository) {
        this.productService = productService;
        this.customerService = customerService;
        this.idempotencyService = idempotencyService;
        this.billRepository = billRepository.getIfAvailable();
    }

    /** In-memory constructor for unit tests. */
    public BillService(ProductService productService, CustomerService customerService) {
        this.productService = productService;
        this.customerService = customerService;
        this.idempotencyService = new IdempotencyService();
        this.billRepository = null;
    }

    public Bill createBill(String shopSlug, CreateBillRequest request) {
        return createBill(shopSlug, request, null).value();
    }

    /**
     * Idempotent bill creation. The fingerprint is built from the
     * merged, sorted lines plus payment method and customer, so a
     * retry that only reorders JSON items still replays, while the
     * same key with a changed cart conflicts instead of silently
     * returning the first bill.
     */
    public IdempotentResult<Bill> createBill(String shopSlug,
                                             CreateBillRequest request,
                                             String idempotencyKey) {
        String fingerprint = RequestFingerprint.sha256(canonicalRequest(request));
        return idempotencyService.execute(shopSlug,
                IdempotencyOperation.CREATE_BILL,
                IdempotencyKey.ofNullable(idempotencyKey),
                fingerprint,
                () -> createBillInternal(shopSlug, request),
                Bill::id,
                billId -> getBill(shopSlug, billId));
    }

    private String canonicalRequest(CreateBillRequest request) {
        Map<String, Integer> quantityBySku = new TreeMap<>();
        for (CreateBillRequest.BillItemRequest item : request.items()) {
            quantityBySku.merge(item.sku().trim().toUpperCase(),
                    item.quantity(), Integer::sum);
        }
        StringBuilder canonical = new StringBuilder()
                .append(request.paymentMethod()).append('\n')
                .append(request.customerId() == null ? "" : request.customerId());
        for (Map.Entry<String, Integer> entry : quantityBySku.entrySet()) {
            canonical.append('\n').append(entry.getKey())
                    .append('=').append(entry.getValue());
        }
        return canonical.toString();
    }

    /** Loads a stored bill for an idempotent replay. */
    public Bill getBill(String shopSlug, UUID billId) {
        if (billRepository != null) {
            return billRepository.findById(billId)
                    .map(BillEntity::toBill)
                    .filter(bill -> bill.shopSlug().equals(shopSlug))
                    .orElseThrow(() -> new BillNotFoundException(shopSlug, billId));
        }
        return billsByShop.getOrDefault(shopSlug, List.of()).stream()
                .filter(bill -> bill.id().equals(billId))
                .findFirst()
                .orElseThrow(() -> new BillNotFoundException(shopSlug, billId));
    }

    private Bill createBillInternal(String shopSlug, CreateBillRequest request) {
        if (request.paymentMethod().requiresCustomer() && request.customerId() == null) {
            throw new IllegalArgumentException(
                    "customerId is required for " + request.paymentMethod() + " bills");
        }
        if (request.customerId() != null) {
            // Fail before stock moves if the customer is not this shop's.
            customerService.getCustomer(shopSlug, request.customerId());
        }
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
                totalPaise, request.paymentMethod(), request.customerId(), Instant.now());
        try {
            if (billRepository != null) {
                billRepository.save(BillEntity.from(bill));
            } else {
                billsByShop.computeIfAbsent(shopSlug, slug -> new ArrayList<>()).add(bill);
            }
            if (request.paymentMethod().requiresCustomer()) {
                customerService.addDue(shopSlug, request.customerId(),
                        new AdjustDueRequest(totalPaise, "Bill #" + billNumber));
            }
        } catch (RuntimeException failure) {
            removeBill(shopSlug, bill.id());
            restore(shopSlug, deducted);
            throw failure;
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

    private void removeBill(String shopSlug, UUID billId) {
        if (billRepository != null) {
            billRepository.deleteById(billId);
            return;
        }
        billsByShop.getOrDefault(shopSlug, List.of())
                .removeIf(bill -> bill.id().equals(billId));
    }

    private void restore(String shopSlug, List<Map.Entry<String, Integer>> deducted) {
        for (Map.Entry<String, Integer> entry : deducted) {
            productService.adjustStock(shopSlug, entry.getKey(), entry.getValue());
        }
    }
}
