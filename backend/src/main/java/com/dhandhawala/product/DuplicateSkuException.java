package com.dhandhawala.product;

public class DuplicateSkuException extends RuntimeException {

    public DuplicateSkuException(String shopSlug, String sku) {
        super("Shop '" + shopSlug + "' already has a product with SKU '" + sku + "'");
    }
}
