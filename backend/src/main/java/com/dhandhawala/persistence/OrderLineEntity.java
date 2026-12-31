package com.dhandhawala.persistence;

import com.dhandhawala.order.Order;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "order_lines")
public class OrderLineEntity {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String sku;

    @Column(nullable = false)
    private String productName;

    @Column(nullable = false)
    private long unitPricePaise;

    private Long mrpPaise;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private long lineTotalPaise;

    protected OrderLineEntity() {
    }

    public static OrderLineEntity from(Order.OrderLine line) {
        OrderLineEntity entity = new OrderLineEntity();
        entity.id = UUID.randomUUID();
        entity.sku = line.sku();
        entity.productName = line.productName();
        entity.unitPricePaise = line.unitPricePaise();
        entity.mrpPaise = line.mrpPaise();
        entity.quantity = line.quantity();
        entity.lineTotalPaise = line.lineTotalPaise();
        return entity;
    }

    public Order.OrderLine toOrderLine() {
        return new Order.OrderLine(sku, productName, unitPricePaise, mrpPaise, quantity, lineTotalPaise);
    }
}
