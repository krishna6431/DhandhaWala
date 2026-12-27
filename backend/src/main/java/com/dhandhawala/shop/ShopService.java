package com.dhandhawala.shop;

import com.dhandhawala.persistence.ShopEntity;
import com.dhandhawala.persistence.ShopRepository;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Shop creation and lookup.
 *
 * Storage is PostgreSQL (Neon) when DATABASE_URL is configured, with a
 * unique constraint on slug; before that secret exists the same rules run
 * against an in-memory map so the app keeps working. The API contract is
 * identical either way.
 */
@Service
public class ShopService {

    private final Map<String, Shop> shopsBySlug = new ConcurrentHashMap<>();
    private final ShopRepository shopRepository;

    @Autowired
    public ShopService(ObjectProvider<ShopRepository> shopRepository) {
        this.shopRepository = shopRepository.getIfAvailable();
    }

    /** In-memory constructor for unit tests. */
    public ShopService() {
        this.shopRepository = null;
    }

    public boolean isPersistent() {
        return shopRepository != null;
    }

    public Shop createShop(CreateShopRequest request) {
        String slug = slugify(request.name());
        Shop shop = new Shop(
                UUID.randomUUID(),
                request.name().trim(),
                request.ownerName().trim(),
                request.type(),
                request.city().trim(),
                request.upiId() == null ? null : request.upiId().trim(),
                slug,
                Instant.now());

        if (shopRepository != null) {
            if (shopRepository.existsBySlug(slug)) {
                throw new DuplicateShopSlugException(slug);
            }
            try {
                shopRepository.save(ShopEntity.from(shop));
            } catch (DataIntegrityViolationException race) {
                // Two creations raced past the exists check; the unique
                // constraint is the real guard.
                throw new DuplicateShopSlugException(slug);
            }
            return shop;
        }
        Shop existing = shopsBySlug.putIfAbsent(slug, shop);
        if (existing != null) {
            throw new DuplicateShopSlugException(slug);
        }
        return shop;
    }

    public Optional<Shop> findBySlug(String slug) {
        if (shopRepository != null) {
            return shopRepository.findBySlug(slug).map(ShopEntity::toShop);
        }
        return Optional.ofNullable(shopsBySlug.get(slug));
    }

    static String slugify(String name) {
        String slug = name.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (slug.isBlank()) {
            throw new IllegalArgumentException("Shop name must contain letters or numbers");
        }
        return slug;
    }
}
