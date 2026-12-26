package com.dukaanos.shop;

public class ShopNotFoundException extends RuntimeException {

    public ShopNotFoundException(String slug) {
        super("No shop with slug '" + slug + "'");
    }
}
