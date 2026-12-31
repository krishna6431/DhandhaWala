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
        String description,
        String unitLabel,
        String imageUrl,
        Long mrpPaise,
        int discountPercent,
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
                product.description(),
                product.unitLabel(),
                product.imageUrl(),
                product.mrpPaise(),
                product.discountPercent(),
                product.active(),
                product.createdAt());
    }
}
