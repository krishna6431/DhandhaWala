package com.dhandhawala.shop;

import java.time.Instant;
import java.util.UUID;

public record ShopResponse(
        UUID id,
        String name,
        String ownerName,
        ShopType type,
        String city,
        String slug,
        String storefrontUrl,
        Instant createdAt) {

    public static ShopResponse from(Shop shop) {
        return new ShopResponse(
                shop.id(),
                shop.name(),
                shop.ownerName(),
                shop.type(),
                shop.city(),
                shop.slug(),
                "dhandhawala.vercel.app/shop/" + shop.slug(),
                shop.createdAt());
    }
}
