package com.dhandhawala.shop;

import com.dhandhawala.product.ProductService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Shop creation and the public shop profile. These two stay public on
 * purpose: onboarding creates the shop before any account exists, and
 * the profile is the storefront card (name, city, slug - never the UPI
 * id or anything private). Everything inside a shop - products,
 * bills, orders, customers - requires a session token and permission.
 */
@RestController
@RequestMapping("/api/shops")
public class ShopController {

    private final ShopService shopService;
    private final ProductService productService;

    public ShopController(ShopService shopService, ProductService productService) {
        this.shopService = shopService;
        this.productService = productService;
    }

    /** One product as a customer sees it: price and availability, never exact stock. */
    public record StorefrontProduct(
            String sku, String name, long pricePaise, String category, boolean inStock) {
    }

    public record StorefrontResponse(ShopResponse shop, List<StorefrontProduct> products) {
    }

    /**
     * Public storefront catalog for sharing on WhatsApp/Instagram.
     * Deliberately a separate read model from the authenticated product
     * API: customers see name, price and in-stock only - no stock
     * counts, no UPI id, nothing private.
     */
    @GetMapping("/{slug}/storefront")
    public ResponseEntity<StorefrontResponse> getStorefront(@PathVariable String slug) {
        return shopService.findBySlug(slug)
                .map(shop -> ResponseEntity.ok(new StorefrontResponse(
                        ShopResponse.from(shop),
                        productService.listProducts(slug).stream()
                                .filter(product -> product.active())
                                .map(product -> new StorefrontProduct(
                                        product.sku(), product.name(), product.pricePaise(),
                                        product.category(), product.stockQuantity() > 0))
                                .toList())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<ShopResponse> createShop(@Valid @RequestBody CreateShopRequest request) {
        Shop shop = shopService.createShop(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ShopResponse.from(shop));
    }

    @GetMapping("/{slug}")
    public ResponseEntity<ShopResponse> getShop(@PathVariable String slug) {
        return shopService.findBySlug(slug)
                .map(shop -> ResponseEntity.ok(ShopResponse.from(shop)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @ExceptionHandler(DuplicateShopSlugException.class)
    public ResponseEntity<String> handleDuplicateSlug(DuplicateShopSlugException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(exception.getMessage());
    }
}
