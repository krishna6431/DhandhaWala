package com.dhandhawala.billing;

import java.util.UUID;

/** The bill does not exist in this shop (also used for replay loads). */
public class BillNotFoundException extends RuntimeException {

    public BillNotFoundException(String shopSlug, UUID billId) {
        super("Bill " + billId + " was not found in shop " + shopSlug);
    }
}
