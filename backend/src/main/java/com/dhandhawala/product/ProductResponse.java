package com.dhandhawala.product;

import java.time.Instant;
import java.util.UUID;

public record ProductResponse(
        UUID id,
        String shopSlug,
        String name,
        String sku,
        long pricePaise,
        int stockQuantity,
        String category,
        boolean active,
        Instant createdAt) {

    static ProductResponse from(Product product) {
        return new ProductResponse(
                product.id(),
                product.shopSlug(),
                product.name(),
                product.sku(),
                product.pricePaise(),
                product.stockQuantity(),
                product.category(),
                product.active(),
                product.createdAt());
    }
}
