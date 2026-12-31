package com.dhandhawala.product;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Storefront presentation for an existing product: photo, details,
 * pack size and MRP for the offer badge. Null clears a field, so the
 * shopkeeper can remove a photo or an offer the same way they set it.
 */
public record UpdateProductDetailsRequest(
        @Size(max = 80) String category,
        @Size(max = 600) String description,
        @Size(max = 40) String unitLabel,
        @Size(max = 500) String imageUrl,
        @Positive Long mrpPaise) {
}
