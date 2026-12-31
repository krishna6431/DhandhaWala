package com.dhandhawala.order;

import com.dhandhawala.billing.PaymentMethod;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A customer order. Lines snapshot product name, unit price and MRP at
 * order time, like bills, so a later price change never rewrites an old
 * order. Amounts are paise as long: subtotalPaise is the items total,
 * savingsPaise what the customer saved against MRP, deliveryFeePaise
 * what the source charges for delivery, and totalPaise the amount to
 * pay (subtotal + delivery fee). paymentMethod is how the customer
 * chose to pay; UDHAAR orders carry the khata customerId and post their
 * due when the shop confirms. Status changes return a copy; the stored
 * order is replaced, never mutated in place.
 */
public record Order(
        UUID id,
        String shopSlug,
        long orderNumber,
        String customerName,
        String customerPhone,
        List<OrderLine> lines,
        long subtotalPaise,
        long savingsPaise,
        long deliveryFeePaise,
        long totalPaise,
        PaymentMethod paymentMethod,
        String deliveryAddress,
        String note,
        OrderSource source,
        UUID customerId,
        OrderStatus status,
        Instant createdAt,
        Instant updatedAt) {

    public Order withStatus(OrderStatus nextStatus, Instant now) {
        return new Order(id, shopSlug, orderNumber, customerName, customerPhone,
                lines, subtotalPaise, savingsPaise, deliveryFeePaise, totalPaise,
                paymentMethod, deliveryAddress, note, source, customerId,
                nextStatus, createdAt, now);
    }

    public record OrderLine(
            String sku,
            String productName,
            long unitPricePaise,
            Long mrpPaise,
            int quantity,
            long lineTotalPaise) {
    }
}
