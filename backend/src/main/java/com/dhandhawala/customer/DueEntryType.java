package com.dhandhawala.customer;

/**
 * DUE increases what the customer owes; PAYMENT settles part of it.
 *
 * Each constant owns its balance rule (enum polymorphism, a lightweight
 * Strategy), so CustomerService has one adjust flow and a new entry kind
 * such as a discount or write-off is added here, not as another branch
 * spread through the service.
 */
public enum DueEntryType {
    DUE {
        @Override
        public long applyTo(long outstandingDuePaise, long amountPaise) {
            return outstandingDuePaise + amountPaise;
        }
    },
    PAYMENT {
        @Override
        public long applyTo(long outstandingDuePaise, long amountPaise) {
            if (amountPaise > outstandingDuePaise) {
                throw new ExcessPaymentException(outstandingDuePaise, amountPaise);
            }
            return outstandingDuePaise - amountPaise;
        }
    };

    public abstract long applyTo(long outstandingDuePaise, long amountPaise);
}
