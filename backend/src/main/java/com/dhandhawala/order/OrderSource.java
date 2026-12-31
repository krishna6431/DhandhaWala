package com.dhandhawala.order;

/**
 * Where an order came from, and what delivery costs there. The source
 * owns its pricing rule (Strategy via enum polymorphism): a dashboard
 * order is handed over at the counter, so no delivery fee; a storefront
 * order is delivered, free above the threshold and a flat fee below
 * it. A future channel (WhatsApp, Instagram) is one new constant with
 * its own rule, not a branch in OrderService. The amounts are the
 * platform default until per-shop delivery settings exist.
 */
public enum OrderSource {
    DASHBOARD {
        @Override
        public long deliveryFeePaise(long subtotalPaise) {
            return 0;
        }
    },
    STOREFRONT {
        @Override
        public long deliveryFeePaise(long subtotalPaise) {
            return subtotalPaise >= FREE_DELIVERY_ABOVE_PAISE ? 0 : DELIVERY_FEE_PAISE;
        }
    };

    public static final long FREE_DELIVERY_ABOVE_PAISE = 49900;
    public static final long DELIVERY_FEE_PAISE = 2500;

    public abstract long deliveryFeePaise(long subtotalPaise);
}
