package com.dhandhawala.customer;

/** A payment must never drive the udhaar balance below zero. */
public class ExcessPaymentException extends RuntimeException {

    public ExcessPaymentException(long outstandingDuePaise, long paymentPaise) {
        super("Payment of " + paymentPaise + " paise exceeds outstanding due of "
                + outstandingDuePaise + " paise");
    }
}
