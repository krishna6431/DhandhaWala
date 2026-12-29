package com.dhandhawala.order;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A customer order. Lines snapshot product name and unit price at order
 * time, like bills, so a later price change never rewrites an old order.
 * Amounts are paise as long. Status changes return a copy; the stored
 * order is replaced, never mutated in place.
 */
public record Order(
        UUID id,
        String shopSlug,
        long orderNumber,
        String customerName,
        String customerPhone,
        List<OrderLine> lines,
        long totalPaise,
        OrderStatus status,
        Instant createdAt,
        Instant updatedAt) {

    public Order withStatus(OrderStatus nextStatus, Instant now) {
        return new Order(id, shopSlug, orderNumber, customerName, customerPhone,
                lines, totalPaise, nextStatus, createdAt, now);
    }

    public record OrderLine(
            String sku,
            String productName,
            long unitPricePaise,
            int quantity,
            long lineTotalPaise) {
    }
}
