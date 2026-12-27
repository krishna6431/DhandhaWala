package com.dhandhawala.product;

import com.dhandhawala.shop.ShopNotFoundException;
import com.dhandhawala.shop.ShopService;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Product catalog for one shop at a time.
 *
 * Prices are stored in paise as a long, never as a floating-point rupee
 * amount, so totals cannot drift through rounding. A SKU must be unique
 * inside its own shop, but two different shops may use the same SKU: that
 * per-shop scoping is the multi-tenancy rule, and it will become a composite
 * unique constraint on (shop, sku) when storage moves to PostgreSQL.
 */
@Service
public class ProductService {

    private final ShopService shopService;
    private final Map<String, Product> productsByShopAndSku = new ConcurrentHashMap<>();

    public ProductService(ShopService shopService) {
        this.shopService = shopService;
    }

    public Product createProduct(String shopSlug, CreateProductRequest request) {
        requireShop(shopSlug);
        String sku = normalizeSku(request.sku());
        Product product = new Product(
                UUID.randomUUID(),
                shopSlug,
                request.name().trim(),
                sku,
                request.pricePaise(),
                request.stockQuantity(),
                request.category() == null ? null : request.category().trim(),
                true,
                Instant.now());

        Product existing = productsByShopAndSku.putIfAbsent(key(shopSlug, sku), product);
        if (existing != null) {
            throw new DuplicateSkuException(shopSlug, sku);
        }
        return product;
    }

    /**
     * Applies a stock change atomically. ConcurrentHashMap.compute holds the
     * per-key lock while checking and updating, so two simultaneous sales of
     * the last unit cannot both succeed and drive stock negative. In
     * PostgreSQL this becomes a conditional UPDATE ... WHERE stock >= qty,
     * or a row lock with SELECT ... FOR UPDATE.
     */
    public Product adjustStock(String shopSlug, String sku, int delta) {
        requireShop(shopSlug);
        if (delta == 0) {
            throw new IllegalArgumentException("Stock delta must not be zero");
        }
        String normalizedSku = normalizeSku(sku);
        Product updated = productsByShopAndSku.compute(key(shopSlug, normalizedSku), (key, product) -> {
            if (product == null) {
                throw new ProductNotFoundException(shopSlug, normalizedSku);
            }
            int newQuantity = product.stockQuantity() + delta;
            if (newQuantity < 0) {
                throw new InsufficientStockException(normalizedSku, product.stockQuantity(), -delta);
            }
            return product.withStockQuantity(newQuantity);
        });
        return updated;
    }

    public List<Product> listLowStockProducts(String shopSlug, int threshold) {
        requireShop(shopSlug);
        if (threshold < 0) {
            throw new IllegalArgumentException("Low-stock threshold must not be negative");
        }
        return productsByShopAndSku.values().stream()
                .filter(product -> product.shopSlug().equals(shopSlug) && product.active())
                .filter(product -> product.stockQuantity() <= threshold)
                .sorted(Comparator.comparingInt(Product::stockQuantity)
                        .thenComparing(Product::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public Product getProduct(String shopSlug, String sku) {
        requireShop(shopSlug);
        String normalizedSku = normalizeSku(sku);
        Product product = productsByShopAndSku.get(key(shopSlug, normalizedSku));
        if (product == null) {
            throw new ProductNotFoundException(shopSlug, normalizedSku);
        }
        return product;
    }

    public List<Product> listProducts(String shopSlug) {
        requireShop(shopSlug);
        return productsByShopAndSku.values().stream()
                .filter(product -> product.shopSlug().equals(shopSlug))
                .sorted(Comparator.comparing(Product::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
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
