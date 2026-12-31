package com.dhandhawala.billing;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A completed sale. Each line snapshots the product name and unit price at
 * billing time, so editing a product price later never rewrites an old bill.
 * All amounts are paise as long, matching the product catalog.
 * customerId is set on UDHAAR bills, whose total is posted as a DUE
 * entry to that customer's khata, and null for counter settlements.
 */
public record Bill(
        UUID id,
        String shopSlug,
        long billNumber,
        List<BillLine> lines,
        long totalPaise,
        PaymentMethod paymentMethod,
        UUID customerId,
        Instant createdAt) {

    public record BillLine(
            String sku,
            String productName,
            long unitPricePaise,
            int quantity,
            long lineTotalPaise) {
    }
}
