package com.dhandhawala.product;

import java.time.Instant;
import java.util.UUID;

/**
 * A sellable item. pricePaise is what the customer pays; mrpPaise is the
 * printed maximum retail price when the shopkeeper sets one, and the
 * offer percentage is derived from the two instead of stored, so the
 * badge can never disagree with the prices. description, unitLabel
 * ("1 kg", "500 ml") and imageUrl are the storefront presentation
 * fields; all optional so a counter-only product needs none of them.
 */
public record Product(
        UUID id,
        String shopSlug,
        String name,
        String sku,
        long pricePaise,
        int stockQuantity,
        String category,
        String description,
        String unitLabel,
        String imageUrl,
        Long mrpPaise,
        boolean active,
        Instant createdAt) {

    /** Whole-percent saving against MRP, 0 when there is no offer. */
    public int discountPercent() {
        if (mrpPaise == null || mrpPaise <= pricePaise) {
            return 0;
        }
        return (int) Math.round((mrpPaise - pricePaise) * 100.0 / mrpPaise);
    }

    Product withStockQuantity(int newStockQuantity) {
        return new Product(id, shopSlug, name, sku, pricePaise, newStockQuantity,
                category, description, unitLabel, imageUrl, mrpPaise, active, createdAt);
    }

    Product withDetails(String category, String description, String unitLabel,
                        String imageUrl, Long mrpPaise) {
        return new Product(id, shopSlug, name, sku, pricePaise, stockQuantity,
                category, description, unitLabel, imageUrl, mrpPaise, active, createdAt);
    }
}
