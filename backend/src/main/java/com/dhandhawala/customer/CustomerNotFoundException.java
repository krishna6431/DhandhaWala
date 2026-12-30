package com.dhandhawala.customer;

import java.util.UUID;

public class CustomerNotFoundException extends RuntimeException {

    public CustomerNotFoundException(String shopSlug, UUID customerId) {
        super("Customer " + customerId + " not found in shop " + shopSlug);
    }
}
