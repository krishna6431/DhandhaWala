package com.dhandhawala.persistence;

import com.dhandhawala.billing.Bill;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "bill_lines")
public class BillLineEntity {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String sku;

    @Column(nullable = false)
    private String productName;

    @Column(nullable = false)
    private long unitPricePaise;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private long lineTotalPaise;

    protected BillLineEntity() {
    }

    public static BillLineEntity from(Bill.BillLine line) {
        BillLineEntity entity = new BillLineEntity();
        entity.id = UUID.randomUUID();
        entity.sku = line.sku();
        entity.productName = line.productName();
        entity.unitPricePaise = line.unitPricePaise();
        entity.quantity = line.quantity();
        entity.lineTotalPaise = line.lineTotalPaise();
        return entity;
    }

    public Bill.BillLine toBillLine() {
        return new Bill.BillLine(sku, productName, unitPricePaise, quantity, lineTotalPaise);
    }
}
