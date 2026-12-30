package com.dhandhawala.customer;

import java.time.Instant;
import java.util.UUID;

/**
 * A shop customer with an udhaar (credit) balance. The phone number is the
 * identity inside one shop: the same person can be a customer of many
 * shops, but one shop must not create them twice. Amounts are paise as
 * long, never floating-point rupees.
 */
public record Customer(
        UUID id,
        String shopSlug,
        String name,
        String phone,
        long outstandingDuePaise,
        Instant createdAt,
        Instant updatedAt) {

    public Customer withOutstandingDue(long newOutstandingDuePaise, Instant now) {
        return new Customer(id, shopSlug, name, phone, newOutstandingDuePaise,
                createdAt, now);
    }
}
