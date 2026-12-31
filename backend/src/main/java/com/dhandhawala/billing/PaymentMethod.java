package com.dhandhawala.billing;

/**
 * How a bill was settled. Each constant owns whether it needs a
 * customer: UDHAAR is credit, so it must name who owes the money and
 * BillService posts a DUE entry to that customer's khata. Cash and
 * UPI settle at the counter and need nobody. A future method that
 * creates a receivable (for example a cheque) flips this one flag
 * instead of adding a branch in the service.
 */
public enum PaymentMethod {
    CASH(false),
    UPI(false),
    UDHAAR(true);

    private final boolean requiresCustomer;

    PaymentMethod(boolean requiresCustomer) {
        this.requiresCustomer = requiresCustomer;
    }

    public boolean requiresCustomer() {
        return requiresCustomer;
    }
}
