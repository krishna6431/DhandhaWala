package com.dhandhawala.customer;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Used both to add udhaar and to record a payment against it. */
public record AdjustDueRequest(
        @Positive long amountPaise,
        @Size(max = 160) String note) {
}
