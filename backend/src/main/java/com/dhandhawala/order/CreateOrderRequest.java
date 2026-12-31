package com.dhandhawala.order;

import com.dhandhawala.billing.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * One order shape for the dashboard and the public storefront checkout:
 * the source is set by the server from the route, never by the client,
 * so a customer cannot claim dashboard pricing. paymentMethod defaults
 * to CASH (pay at the counter / on delivery) when omitted.
 */
public record CreateOrderRequest(
        @NotBlank @Size(max = 120) String customerName,
        @Pattern(regexp = "^[+0-9][0-9 \\-]{6,17}$",
                message = "customerPhone must be a valid phone number")
        String customerPhone,
        @NotEmpty @Size(max = 100) List<@Valid OrderItemRequest> items,
        PaymentMethod paymentMethod,
        @Size(max = 400) String deliveryAddress,
        @Size(max = 300) String note) {

    public CreateOrderRequest(String customerName, String customerPhone,
                              List<OrderItemRequest> items) {
        this(customerName, customerPhone, items, null, null, null);
    }

    public PaymentMethod paymentMethodOrDefault() {
        return paymentMethod == null ? PaymentMethod.CASH : paymentMethod;
    }

    public record OrderItemRequest(
            @NotBlank @Size(max = 64) String sku,
            @Positive int quantity) {
    }
}
