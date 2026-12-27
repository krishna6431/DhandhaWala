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
        @Size(max = 80) String category) {
}
