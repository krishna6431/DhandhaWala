package com.dhandhawala.persistence;

import com.dhandhawala.customer.Customer;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

/**
 * Phone is unique per shop, not globally: two shops can both have the
 * same customer. That composite unique constraint is the multi-tenancy
 * rule in the schema, same as (shop_slug, sku) for products.
 */
@Entity
@Table(name = "customers",
        uniqueConstraints = @UniqueConstraint(name = "uq_customer_shop_phone",
                columnNames = {"shop_slug", "phone"}))
public class CustomerEntity {

    @Id
    private UUID id;

    @Column(name = "shop_slug", nullable = false)
    private String shopSlug;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, length = 16)
    private String phone;

    @Column(nullable = false)
    private long outstandingDuePaise;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected CustomerEntity() {
    }

    public static CustomerEntity from(Customer customer) {
        CustomerEntity entity = new CustomerEntity();
        entity.id = customer.id();
        entity.shopSlug = customer.shopSlug();
        entity.name = customer.name();
        entity.phone = customer.phone();
        entity.outstandingDuePaise = customer.outstandingDuePaise();
        entity.createdAt = customer.createdAt();
        entity.updatedAt = customer.updatedAt();
        return entity;
    }

    public Customer toCustomer() {
        return new Customer(id, shopSlug, name, phone, outstandingDuePaise,
                createdAt, updatedAt);
    }
}
