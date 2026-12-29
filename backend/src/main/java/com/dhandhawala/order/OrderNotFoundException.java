package com.dhandhawala.order;

import java.util.UUID;

public class OrderNotFoundException extends RuntimeException {

    public OrderNotFoundException(String shopSlug, UUID orderId) {
        super("Order " + orderId + " not found in shop " + shopSlug);
    }
}
