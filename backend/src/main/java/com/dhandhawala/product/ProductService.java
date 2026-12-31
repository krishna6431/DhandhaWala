package com.dhandhawala.product;

import com.dhandhawala.persistence.ProductEntity;
import com.dhandhawala.persistence.ProductRepository;
import com.dhandhawala.shop.ShopNotFoundException;
import com.dhandhawala.shop.ShopService;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Product catalog for one shop at a time. Prices are paise as a long,
 * never floating-point rupees. A SKU is unique inside its own shop but
 * two shops may share a SKU: that per-shop scoping is the multi-tenancy
 * rule, a composite unique constraint on (shop_slug, sku) in PostgreSQL
 * when DATABASE_URL is configured, the map key before that.
 */
@Service
public class ProductService {

    private final ShopService shopService;
    private final Map<String, Product> productsByShopAndSku = new ConcurrentHashMap<>();
    private final ProductRepository productRepository;

    @Autowired
    public ProductService(ShopService shopService,
                          ObjectProvider<ProductRepository> productRepository) {
        this.shopService = shopService;
        this.productRepository = productRepository.getIfAvailable();
    }

    /** In-memory constructor for unit tests. */
    public ProductService(ShopService shopService) {
        this.shopService = shopService;
        this.productRepository = null;
    }

    public Product createProduct(String shopSlug, CreateProductRequest request) {
        requireShop(shopSlug);
        String sku = normalizeSku(request.sku());
        validateDetails(request.pricePaise(), request.imageUrl(), request.mrpPaise());
        Product product = new Product(UUID.randomUUID(), shopSlug, request.name().trim(), sku,
                request.pricePaise(), request.stockQuantity(),
                trimOrNull(request.category()), trimOrNull(request.description()),
                trimOrNull(request.unitLabel()), trimOrNull(request.imageUrl()),
                request.mrpPaise(), true, Instant.now());
        if (productRepository != null) {
            if (productRepository.existsByShopSlugAndSku(shopSlug, sku)) {
                throw new DuplicateSkuException(shopSlug, sku);
            }
            try {
                productRepository.save(ProductEntity.from(product));
            } catch (DataIntegrityViolationException race) {
                throw new DuplicateSkuException(shopSlug, sku);
            }
            return product;
        }
        if (productsByShopAndSku.putIfAbsent(key(shopSlug, sku), product) != null) {
            throw new DuplicateSkuException(shopSlug, sku);
        }
        return product;
    }

    /**
     * Atomic stock change. PostgreSQL: conditional UPDATE ... WHERE
     * stock + delta >= 0. In memory: ConcurrentHashMap.compute per-key
     * lock. Either way two sales of the last unit cannot both succeed.
     */
    public Product adjustStock(String shopSlug, String sku, int delta) {
        requireShop(shopSlug);
        if (delta == 0) {
            throw new IllegalArgumentException("Stock delta must not be zero");
        }
        String normalizedSku = normalizeSku(sku);
        if (productRepository != null) {
            Product current = getProduct(shopSlug, normalizedSku);
            if (productRepository.adjustStock(shopSlug, normalizedSku, delta) == 0) {
                throw new InsufficientStockException(normalizedSku, current.stockQuantity(), -delta);
            }
            return getProduct(shopSlug, normalizedSku);
        }
        return productsByShopAndSku.compute(key(shopSlug, normalizedSku), (key, product) -> {
            if (product == null) {
                throw new ProductNotFoundException(shopSlug, normalizedSku);
            }
            int newQuantity = product.stockQuantity() + delta;
            if (newQuantity < 0) {
                throw new InsufficientStockException(normalizedSku, product.stockQuantity(), -delta);
            }
            return product.withStockQuantity(newQuantity);
        });
    }

    public List<Product> listLowStockProducts(String shopSlug, int threshold) {
        requireShop(shopSlug);
        if (threshold < 0) {
            throw new IllegalArgumentException("Low-stock threshold must not be negative");
        }
        if (productRepository != null) {
            return productRepository
                    .findByShopSlugAndActiveTrueAndStockQuantityLessThanEqualOrderByStockQuantityAscNameAsc(
                            shopSlug, threshold)
                    .stream().map(ProductEntity::toProduct).toList();
        }
        return productsByShopAndSku.values().stream()
                .filter(p -> p.shopSlug().equals(shopSlug) && p.active())
                .filter(p -> p.stockQuantity() <= threshold)
                .sorted(Comparator.comparingInt(Product::stockQuantity)
                        .thenComparing(Product::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public Product getProduct(String shopSlug, String sku) {
        requireShop(shopSlug);
        String normalizedSku = normalizeSku(sku);
        if (productRepository != null) {
            return productRepository.findByShopSlugAndSku(shopSlug, normalizedSku)
                    .map(ProductEntity::toProduct)
                    .orElseThrow(() -> new ProductNotFoundException(shopSlug, normalizedSku));
        }
        Product product = productsByShopAndSku.get(key(shopSlug, normalizedSku));
        if (product == null) {
            throw new ProductNotFoundException(shopSlug, normalizedSku);
        }
        return product;
    }

    public List<Product> listProducts(String shopSlug) {
        requireShop(shopSlug);
        if (productRepository != null) {
            return productRepository.findByShopSlugOrderByNameAsc(shopSlug)
                    .stream().map(ProductEntity::toProduct).toList();
        }
        return productsByShopAndSku.values().stream()
                .filter(p -> p.shopSlug().equals(shopSlug))
                .sorted(Comparator.comparing(Product::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /**
     * Sets the storefront presentation (photo, details, pack size, MRP)
     * on an existing product without touching price or stock, so a
     * shopkeeper can dress up the catalog after creating it.
     */
    public Product updateDetails(String shopSlug, String sku,
                                 UpdateProductDetailsRequest request) {
        Product current = getProduct(shopSlug, sku);
        validateDetails(current.pricePaise(), request.imageUrl(), request.mrpPaise());
        Product updated = current.withDetails(
                trimOrNull(request.category()), trimOrNull(request.description()),
                trimOrNull(request.unitLabel()), trimOrNull(request.imageUrl()),
                request.mrpPaise());
        if (productRepository != null) {
            productRepository.save(ProductEntity.from(updated));
        } else {
            productsByShopAndSku.put(key(shopSlug, updated.sku()), updated);
        }
        return updated;
    }

    /**
     * An offer must be real (MRP at or above the selling price) and a
     * photo must be an https URL the customer's browser can load; a
     * javascript: or data: URL on a public page would be an XSS hole.
     */
    private static void validateDetails(long pricePaise, String imageUrl, Long mrpPaise) {
        if (mrpPaise != null && mrpPaise < pricePaise) {
            throw new IllegalArgumentException("MRP must not be below the selling price");
        }
        if (imageUrl != null && !imageUrl.isBlank()
                && !imageUrl.trim().toLowerCase(Locale.ROOT).startsWith("https://")) {
            throw new IllegalArgumentException("Product photo must be an https image URL");
        }
    }

    private static String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void requireShop(String shopSlug) {
        if (shopService.findBySlug(shopSlug).isEmpty()) {
            throw new ShopNotFoundException(shopSlug);
        }
    }

    private static String key(String shopSlug, String sku) {
        return shopSlug + ":" + sku;
    }

    static String normalizeSku(String sku) {
        return sku.trim().toUpperCase(Locale.ROOT);
    }
}
