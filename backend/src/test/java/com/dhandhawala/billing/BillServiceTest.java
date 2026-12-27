package com.dhandhawala.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.dhandhawala.product.CreateProductRequest;
import com.dhandhawala.product.InsufficientStockException;
import com.dhandhawala.product.ProductService;
import com.dhandhawala.shop.CreateShopRequest;
import com.dhandhawala.shop.ShopService;
import com.dhandhawala.shop.ShopType;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BillServiceTest {

    private ProductService productService;
    private BillService billService;

    @BeforeEach
    void setUp() {
        ShopService shopService = new ShopService();
        productService = new ProductService(shopService);
        billService = new BillService(productService);
        shopService.createShop(new CreateShopRequest(
                "Sharma Kirana Store", "Ramesh Sharma", ShopType.KIRANA, "Gurugram", null));
        productService.createProduct("sharma-kirana-store",
                new CreateProductRequest("Atta 10kg", "ATTA-10", 54900, 25, "Grocery"));
        productService.createProduct("sharma-kirana-store",
                new CreateProductRequest("Sugar 1kg", "SUGAR-1", 4500, 10, "Grocery"));
    }

    @Test
    void createsBillWithTotalInPaiseAndDeductsStock() {
        Bill bill = billService.createBill("sharma-kirana-store", new CreateBillRequest(
                List.of(new CreateBillRequest.BillItemRequest("ATTA-10", 1),
                        new CreateBillRequest.BillItemRequest("SUGAR-1", 2)),
                PaymentMethod.UPI));

        assertEquals(1, bill.billNumber());
        assertEquals(54900 + 2 * 4500, bill.totalPaise());
        assertEquals(24, productService.getProduct("sharma-kirana-store", "ATTA-10").stockQuantity());
        assertEquals(8, productService.getProduct("sharma-kirana-store", "SUGAR-1").stockQuantity());
    }

    @Test
    void mergesDuplicateSkusIntoOneLine() {
        Bill bill = billService.createBill("sharma-kirana-store", new CreateBillRequest(
                List.of(new CreateBillRequest.BillItemRequest("sugar-1", 1),
                        new CreateBillRequest.BillItemRequest("SUGAR-1", 2)),
                PaymentMethod.CASH));

        assertEquals(1, bill.lines().size());
        assertEquals(3, bill.lines().get(0).quantity());
    }

    @Test
    void failedBillLeavesStockUnchanged() {
        assertThrows(InsufficientStockException.class, () -> billService.createBill(
                "sharma-kirana-store", new CreateBillRequest(
                        List.of(new CreateBillRequest.BillItemRequest("ATTA-10", 1),
                                new CreateBillRequest.BillItemRequest("SUGAR-1", 99)),
                        PaymentMethod.CASH)));

        assertEquals(25, productService.getProduct("sharma-kirana-store", "ATTA-10").stockQuantity());
        assertEquals(0, billService.listBills("sharma-kirana-store").size());
    }
}
