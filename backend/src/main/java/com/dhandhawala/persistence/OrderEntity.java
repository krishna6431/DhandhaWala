package com.dhandhawala.persistence;

import com.dhandhawala.order.Order;
import com.dhandhawala.billing.PaymentMethod;
import com.dhandhawala.order.OrderSource;
import com.dhandhawala.order.OrderStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A customer order. Order numbers restart per shop, so uniqueness is
 * (shop_slug, order_number). Lines snapshot name and price at order time.
 * Table name is shop_orders because ORDERS is a reserved-ish name in SQL.
 */
@Entity
@Table(name = "shop_orders",
        uniqueConstraints = @UniqueConstraint(name = "uq_order_shop_number",
                columnNames = {"shop_slug", "order_number"}))
public class OrderEntity {

    @Id
    private UUID id;

    @Column(name = "shop_slug", nullable = false)
    private String shopSlug;

    @Column(name = "order_number", nullable = false)
    private long orderNumber;

    @Column(nullable = false)
    private String customerName;

    private String customerPhone;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "order_id", nullable = false)
    private List<OrderLineEntity> lines = new ArrayList<>();

    @Column(nullable = false)
    private long totalPaise;

    // Boxed: rows written before checkout existed have NULL here, and
    // Hibernate cannot put NULL into a primitive long when reading them.
    private Long subtotalPaise;

    private Long savingsPaise;

    private Long deliveryFeePaise;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private PaymentMethod paymentMethod;

    @Column(length = 400)
    private String deliveryAddress;

    @Column(length = 300)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private OrderSource source;

    private UUID customerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private OrderStatus status;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected OrderEntity() {
    }

    public static OrderEntity from(Order order) {
        OrderEntity entity = new OrderEntity();
        entity.id = order.id();
        entity.shopSlug = order.shopSlug();
        entity.orderNumber = order.orderNumber();
        entity.customerName = order.customerName();
        entity.customerPhone = order.customerPhone();
        entity.lines = order.lines().stream().map(OrderLineEntity::from).toList();
        entity.totalPaise = order.totalPaise();
        entity.subtotalPaise = order.subtotalPaise();
        entity.savingsPaise = order.savingsPaise();
        entity.deliveryFeePaise = order.deliveryFeePaise();
        entity.paymentMethod = order.paymentMethod();
        entity.deliveryAddress = order.deliveryAddress();
        entity.note = order.note();
        entity.source = order.source();
        entity.customerId = order.customerId();
        entity.status = order.status();
        entity.createdAt = order.createdAt();
        entity.updatedAt = order.updatedAt();
        return entity;
    }

    public Order toOrder() {
        // Rows written before checkout existed have no subtotal split;
        // their total was the items total, so read it back that way.
        long fee = deliveryFeePaise == null ? 0 : deliveryFeePaise;
        long subtotal = subtotalPaise == null ? totalPaise - fee : subtotalPaise;
        long savings = savingsPaise == null ? 0 : savingsPaise;
        return new Order(id, shopSlug, orderNumber, customerName, customerPhone,
                lines.stream().map(OrderLineEntity::toOrderLine).toList(),
                subtotal, savings, fee, totalPaise,
                paymentMethod == null ? PaymentMethod.CASH : paymentMethod,
                deliveryAddress, note,
                source == null ? OrderSource.DASHBOARD : source,
                customerId, status, createdAt, updatedAt);
    }
}
