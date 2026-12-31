package com.dhandhawala.persistence;

import com.dhandhawala.billing.Bill;
import com.dhandhawala.billing.PaymentMethod;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A completed sale. Bill numbers restart per shop, so uniqueness is
 * (shop_slug, bill_number). Lines snapshot name and price at sale time.
 */
@Entity
@Table(name = "bills",
        uniqueConstraints = @UniqueConstraint(name = "uq_bill_shop_number",
                columnNames = {"shop_slug", "bill_number"}))
public class BillEntity {

    @Id
    private UUID id;

    @Column(name = "shop_slug", nullable = false)
    private String shopSlug;

    @Column(name = "bill_number", nullable = false)
    private long billNumber;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "bill_id", nullable = false)
    private List<BillLineEntity> lines = new ArrayList<>();

    @Column(nullable = false)
    private long totalPaise;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private PaymentMethod paymentMethod;

    /** Set on UDHAAR bills; the matching DUE entry lives in the khata. */
    @Column(name = "customer_id")
    private UUID customerId;

    @Column(nullable = false)
    private Instant createdAt;

    protected BillEntity() {
    }

    public static BillEntity from(Bill bill) {
        BillEntity entity = new BillEntity();
        entity.id = bill.id();
        entity.shopSlug = bill.shopSlug();
        entity.billNumber = bill.billNumber();
        entity.lines = bill.lines().stream().map(BillLineEntity::from).toList();
        entity.totalPaise = bill.totalPaise();
        entity.paymentMethod = bill.paymentMethod();
        entity.customerId = bill.customerId();
        entity.createdAt = bill.createdAt();
        return entity;
    }

    public Bill toBill() {
        return new Bill(id, shopSlug, billNumber,
                lines.stream().map(BillLineEntity::toBillLine).toList(),
                totalPaise, paymentMethod, customerId, createdAt);
    }
}
