package com.dhandhawala.billing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * customerId is required for UDHAAR bills (the due is posted to that
 * customer's khata) and optional otherwise, where it only links the
 * bill to a known customer without creating a due.
 */
public record CreateBillRequest(
        @NotEmpty @Size(max = 100) List<@Valid BillItemRequest> items,
        @NotNull PaymentMethod paymentMethod,
        UUID customerId) {

    public CreateBillRequest(List<BillItemRequest> items, PaymentMethod paymentMethod) {
        this(items, paymentMethod, null);
    }

    public record BillItemRequest(
            @NotBlank @Size(max = 64) String sku,
            @Positive int quantity) {
    }
}
