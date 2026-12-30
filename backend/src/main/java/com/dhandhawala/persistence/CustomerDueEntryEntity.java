package com.dhandhawala.persistence;

import com.dhandhawala.customer.CustomerDueEntry;
import com.dhandhawala.customer.DueEntryType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Append-only khata ledger line; rows are never updated or deleted. */
@Entity
@Table(name = "customer_due_entries")
public class CustomerDueEntryEntity {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID customerId;

    @Column(name = "shop_slug", nullable = false)
    private String shopSlug;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private DueEntryType type;

    @Column(nullable = false)
    private long amountPaise;

    @Column(nullable = false)
    private long balanceAfterPaise;

    @Column(length = 160)
    private String note;

    @Column(nullable = false)
    private Instant createdAt;

    protected CustomerDueEntryEntity() {
    }

    public static CustomerDueEntryEntity from(CustomerDueEntry entry) {
        CustomerDueEntryEntity entity = new CustomerDueEntryEntity();
        entity.id = entry.id();
        entity.customerId = entry.customerId();
        entity.shopSlug = entry.shopSlug();
        entity.type = entry.type();
        entity.amountPaise = entry.amountPaise();
        entity.balanceAfterPaise = entry.balanceAfterPaise();
        entity.note = entry.note();
        entity.createdAt = entry.createdAt();
        return entity;
    }

    public CustomerDueEntry toEntry() {
        return new CustomerDueEntry(id, customerId, shopSlug, type, amountPaise,
                balanceAfterPaise, note, createdAt);
    }
}
