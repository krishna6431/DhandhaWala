package com.dhandhawala.order;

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

class OrderServiceTest {

    private ProductService productService;
    private OrderService orderService;

    @BeforeEach
    void setUp() {
        ShopService shopService = new ShopService();
        productService = new ProductService(shopService);
        orderService = new OrderService(productService);
        shopService.createShop(new CreateShopRequest(
                "Sharma Kirana Store", "Ramesh Sharma", ShopType.KIRANA, "Gurugram", null));
        productService.createProduct("sharma-kirana-store",
                new CreateProductRequest("Atta 10kg", "ATTA-10", 54900, 25, "Grocery"));
        productService.createProduct("sharma-kirana-store",
                new CreateProductRequest("Sugar 1kg", "SUGAR-1", 4500, 10, "Grocery"));
    }

    private Order createOrder() {
        return orderService.createOrder("sharma-kirana-store", new CreateOrderRequest(
                "Priya Verma", "9810012345",
                List.of(new CreateOrderRequest.OrderItemRequest("ATTA-10", 1),
                        new CreateOrderRequest.OrderItemRequest("sugar-1", 2))));
    }

    @Test
    void createsPendingOrderWithSnapshotTotalAndNoStockChange() {
        Order order = createOrder();

        assertEquals(1, order.orderNumber());
        assertEquals(OrderStatus.PENDING, order.status());
        assertEquals(54900 + 2 * 4500, order.totalPaise());
        assertEquals(25, productService.getProduct("sharma-kirana-store", "ATTA-10")
                .stockQuantity());
    }

    @Test
    void confirmingDeductsStockAndFullLifecycleWorks() {
        Order order = createOrder();

        orderService.updateStatus("sharma-kirana-store", order.id(), OrderStatus.CONFIRMED);
        assertEquals(24, productService.getProduct("sharma-kirana-store", "ATTA-10")
                .stockQuantity());
        assertEquals(8, productService.getProduct("sharma-kirana-store", "SUGAR-1")
                .stockQuantity());

        orderService.updateStatus("sharma-kirana-store", order.id(), OrderStatus.READY);
        Order delivered = orderService.updateStatus(
                "sharma-kirana-store", order.id(), OrderStatus.DELIVERED);
        assertEquals(OrderStatus.DELIVERED, delivered.status());
    }

    @Test
    void cancellingConfirmedOrderRestoresStock() {
        Order order = createOrder();
        orderService.updateStatus("sharma-kirana-store", order.id(), OrderStatus.CONFIRMED);

        orderService.updateStatus("sharma-kirana-store", order.id(), OrderStatus.CANCELLED);

        assertEquals(25, productService.getProduct("sharma-kirana-store", "ATTA-10")
                .stockQuantity());
        assertEquals(10, productService.getProduct("sharma-kirana-store", "SUGAR-1")
                .stockQuantity());
    }

    @Test
    void invalidTransitionIsRejected() {
        Order order = createOrder();

        assertThrows(InvalidOrderTransitionException.class, () -> orderService.updateStatus(
                "sharma-kirana-store", order.id(), OrderStatus.DELIVERED));
    }

    @Test
    void confirmingBeyondStockFailsAndStaysPending() {
        Order order = orderService.createOrder("sharma-kirana-store", new CreateOrderRequest(
                "Priya Verma", null,
                List.of(new CreateOrderRequest.OrderItemRequest("SUGAR-1", 99))));

        assertThrows(InsufficientStockException.class, () -> orderService.updateStatus(
                "sharma-kirana-store", order.id(), OrderStatus.CONFIRMED));
        assertEquals(OrderStatus.PENDING,
                orderService.getOrder("sharma-kirana-store", order.id()).status());
        assertEquals(10, productService.getProduct("sharma-kirana-store", "SUGAR-1")
                .stockQuantity());
    }
}
