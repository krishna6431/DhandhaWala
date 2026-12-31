package com.dhandhawala.shop;

import jakarta.validation.Valid;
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
 * the profile is the storefront card (name, city, slug). The customer
 * catalog and checkout live in the storefront module. Everything
 * inside a shop - products, bills, orders, customers - requires a
 * session token and permission.
 */
@RestController
@RequestMapping("/api/shops")
public class ShopController {

    private final ShopService shopService;

    public ShopController(ShopService shopService) {
        this.shopService = shopService;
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
