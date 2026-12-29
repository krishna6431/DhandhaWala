package com.dhandhawala.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CreateOrderRequest(
        @NotBlank @Size(max = 120) String customerName,
        @Pattern(regexp = "^[+0-9][0-9 \\-]{6,17}$",
                message = "customerPhone must be a valid phone number")
        String customerPhone,
        @NotEmpty @Size(max = 100) List<@Valid OrderItemRequest> items) {

    public record OrderItemRequest(
            @NotBlank @Size(max = 64) String sku,
            @Positive int quantity) {
    }
}
