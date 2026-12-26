package com.dukaanos.product;

public class ProductNotFoundException extends RuntimeException {

    public ProductNotFoundException(String shopSlug, String sku) {
        super("Product '" + sku + "' not found in shop '" + shopSlug + "'");
    }
}
