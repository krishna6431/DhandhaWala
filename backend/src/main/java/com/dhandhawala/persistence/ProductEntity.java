package com.dhandhawala.persistence;

import com.dhandhawala.product.Product;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

/**
 * SKU is unique per shop, not globally: two shops may both sell "ATTA-5KG".
 * That composite unique constraint is the multi-tenancy rule in the schema.
 */
@Entity
@Table(name = "products",
        uniqueConstraints = @UniqueConstraint(name = "uq_product_shop_sku",
                columnNames = {"shop_slug", "sku"}))
public class ProductEntity {

    @Id
    private UUID id;

    @Column(name = "shop_slug", nullable = false)
    private String shopSlug;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String sku;

    @Column(nullable = false)
    private long pricePaise;

    @Column(nullable = false)
    private int stockQuantity;

    private String category;

    @Column(length = 600)
    private String description;

    @Column(length = 40)
    private String unitLabel;

    @Column(length = 500)
    private String imageUrl;

    private Long mrpPaise;

    @Column(nullable = false)
    private boolean active;

    @Column(nullable = false)
    private Instant createdAt;

    protected ProductEntity() {
    }

    public static ProductEntity from(Product product) {
        ProductEntity entity = new ProductEntity();
        entity.id = product.id();
        entity.shopSlug = product.shopSlug();
        entity.name = product.name();
        entity.sku = product.sku();
        entity.pricePaise = product.pricePaise();
        entity.stockQuantity = product.stockQuantity();
        entity.category = product.category();
        entity.description = product.description();
        entity.unitLabel = product.unitLabel();
        entity.imageUrl = product.imageUrl();
        entity.mrpPaise = product.mrpPaise();
        entity.active = product.active();
        entity.createdAt = product.createdAt();
        return entity;
    }

    public Product toProduct() {
        return new Product(id, shopSlug, name, sku, pricePaise, stockQuantity,
                category, description, unitLabel, imageUrl, mrpPaise, active, createdAt);
    }
}
