package com.dhandhawala.product;

import java.time.Instant;
import java.util.UUID;

public record Product(
        UUID id,
        String shopSlug,
        String name,
        String sku,
        long pricePaise,
        int stockQuantity,
        String category,
        boolean active,
        Instant createdAt) {

    Product withStockQuantity(int newStockQuantity) {
        return new Product(id, shopSlug, name, sku, pricePaise, newStockQuantity, category, active, createdAt);
    }
}
