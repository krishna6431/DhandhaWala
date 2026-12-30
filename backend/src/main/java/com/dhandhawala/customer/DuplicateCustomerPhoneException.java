package com.dhandhawala.customer;

public class DuplicateCustomerPhoneException extends RuntimeException {

    public DuplicateCustomerPhoneException(String shopSlug, String phone) {
        super("Customer with phone " + phone + " already exists in shop " + shopSlug);
    }
}
