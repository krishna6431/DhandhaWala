package com.dhandhawala.persistence;

import com.dhandhawala.shop.Shop;
import com.dhandhawala.shop.ShopType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shops")
public class ShopEntity {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String ownerName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ShopType type;

    @Column(nullable = false)
    private String city;

    private String upiId;

    @Column(nullable = false, unique = true)
    private String slug;

    @Column(nullable = false)
    private Instant createdAt;

    protected ShopEntity() {
    }

    public static ShopEntity from(Shop shop) {
        ShopEntity entity = new ShopEntity();
        entity.id = shop.id();
        entity.name = shop.name();
        entity.ownerName = shop.ownerName();
        entity.type = shop.type();
        entity.city = shop.city();
        entity.upiId = shop.upiId();
        entity.slug = shop.slug();
        entity.createdAt = shop.createdAt();
        return entity;
    }

    public Shop toShop() {
        return new Shop(id, name, ownerName, type, city, upiId, slug, createdAt);
    }

    public String getSlug() {
        return slug;
    }
}
