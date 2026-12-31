package com.dhandhawala.product;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record CreateProductRequest(
        @NotBlank @Size(max = 160) String name,
        @NotBlank @Size(max = 64) String sku,
        @Positive long pricePaise,
        @PositiveOrZero int stockQuantity,
        @Size(max = 80) String category,
        @Size(max = 600) String description,
        @Size(max = 40) String unitLabel,
        @Size(max = 500) String imageUrl,
        @Positive Long mrpPaise) {

    /** Counter-only product without storefront presentation fields. */
    public CreateProductRequest(String name, String sku, long pricePaise,
                                int stockQuantity, String category) {
        this(name, sku, pricePaise, stockQuantity, category, null, null, null, null);
    }
}
