package com.dhandhawala.order;

import java.util.EnumSet;
import java.util.Set;

/**
 * Order lifecycle. The transition map is the single source of truth, so an
 * order can never jump from PENDING straight to DELIVERED or come back
 * after cancellation. Stock is deducted on CONFIRMED and restored if a
 * confirmed order is cancelled.
 */
public enum OrderStatus {
    PENDING,
    CONFIRMED,
    READY,
    DELIVERED,
    CANCELLED;

    public boolean canMoveTo(OrderStatus next) {
        Set<OrderStatus> allowed = switch (this) {
            case PENDING -> EnumSet.of(CONFIRMED, CANCELLED);
            case CONFIRMED -> EnumSet.of(READY, CANCELLED);
            case READY -> EnumSet.of(DELIVERED);
            case DELIVERED, CANCELLED -> EnumSet.noneOf(OrderStatus.class);
        };
        return allowed.contains(next);
    }
}
