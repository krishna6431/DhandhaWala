package com.dhandhawala.product;

public class InsufficientStockException extends RuntimeException {

    public InsufficientStockException(String sku, int available, int requested) {
        super("Insufficient stock for '" + sku + "': " + available + " available, " + requested + " requested");
    }
}
