package com.dhandhawala.listing;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * What the shopkeeper has typed so far. Only the name is required;
 * price, pack size and category sharpen the suggestion when present.
 */
public record SmartListingRequest(
        @NotBlank @Size(max = 160) String name,
        @Positive Long pricePaise,
        @Size(max = 40) String unitLabel,
        @Size(max = 80) String category) {
}
