package com.dhandhawala.billing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CreateBillRequest(
        @NotEmpty @Size(max = 100) List<@Valid BillItemRequest> items,
        @NotNull PaymentMethod paymentMethod) {

    public record BillItemRequest(
            @NotBlank @Size(max = 64) String sku,
            @Positive int quantity) {
    }
}
