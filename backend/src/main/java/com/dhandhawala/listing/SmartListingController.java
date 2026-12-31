package com.dhandhawala.listing;

import com.dhandhawala.auth.Permission;
import com.dhandhawala.auth.RequirePermission;
import com.dhandhawala.shop.ShopNotFoundException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Smart listing suggestions for the inventory form. Suggesting copy
 * needs the same permission as managing products, and saving still
 * goes through the product create/details endpoints, so this route
 * can never write a product by itself.
 */
@RestController
@RequestMapping("/api/shops/{slug}/products")
public class SmartListingController {

    private final SmartListingService smartListingService;

    public SmartListingController(SmartListingService smartListingService) {
        this.smartListingService = smartListingService;
    }

    @RequirePermission(Permission.MANAGE_PRODUCTS)
    @PostMapping("/smart-listing")
    public SmartListingSuggestion suggest(
            @PathVariable String slug,
            @Valid @RequestBody SmartListingRequest request) {
        return smartListingService.suggest(slug, request);
    }

    @ExceptionHandler(ShopNotFoundException.class)
    public ResponseEntity<String> handleShopNotFound(
            ShopNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(exception.getMessage());
    }
}
