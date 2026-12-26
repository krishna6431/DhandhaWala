package com.dukaanos.product;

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
}
