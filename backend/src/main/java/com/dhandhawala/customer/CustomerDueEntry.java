package com.dhandhawala.customer;

import java.time.Instant;
import java.util.UUID;

/**
 * One line in the customer's khata ledger. Entries are append-only and
 * each records the balance after it applied, so the shopkeeper can audit
 * how the outstanding amount was reached instead of trusting one number.
 */
public record CustomerDueEntry(
        UUID id,
        UUID customerId,
        String shopSlug,
        DueEntryType type,
        long amountPaise,
        long balanceAfterPaise,
        String note,
        Instant createdAt) {
}
