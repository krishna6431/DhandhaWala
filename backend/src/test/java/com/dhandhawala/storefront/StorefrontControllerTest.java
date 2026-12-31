package com.dhandhawala.storefront;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dhandhawala.billing.PaymentMethod;
import com.dhandhawala.customer.CustomerService;
import com.dhandhawala.order.CreateOrderRequest;
import com.dhandhawala.order.OrderService;
import com.dhandhawala.order.OrderSource;
import com.dhandhawala.order.OrderStatus;
import com.dhandhawala.product.CreateProductRequest;
import com.dhandhawala.product.ProductService;
import com.dhandhawala.shop.CreateShopRequest;
import com.dhandhawala.shop.Shop;
import com.dhandhawala.shop.ShopService;
import com.dhandhawala.shop.ShopType;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class StorefrontControllerTest {

    private ShopService shopService;
    private ProductService productService;
    private CustomerService customerService;
    private OrderService orderService;
    private StorefrontController controller;
    private Shop shop;

    @BeforeEach
    void setUp() {
        shopService = new ShopService();
        productService = new ProductService(shopService);
        customerService = new CustomerService(shopService);
        orderService = new OrderService(productService, customerService);
        controller = new StorefrontController(
                shopService, productService, orderService, customerService);
        shop = shopService.createShop(new CreateShopRequest(
                "Sharma Kirana Store", "Ramesh Sharma", ShopType.KIRANA,
                "Gurugram", "sharma@okhdfc"));
        productService.createProduct(shop.slug(), new CreateProductRequest(
                "Atta 10kg", "ATTA10", 49900, 7, "Grocery",
                "Chakki fresh whole wheat atta", "10 kg",
                "https://example.com/atta.png", 54900L));
        productService.createProduct(shop.slug(), new CreateProductRequest(
                "Rice 5kg", "RICE5", 34900, 0, "Grocery"));
    }

    private CreateOrderRequest checkout(PaymentMethod payment, int attaQty) {
        return new CreateOrderRequest("Priya Verma", "9810012345",
                List.of(new CreateOrderRequest.OrderItemRequest("ATTA10", attaQty)),
                payment, "House 12, Sector 56, Gurugram", "Ring the bell");
    }

    @Test
    void storefrontShowsPhotoOfferAndAvailabilityWithoutStockCounts() {
        var response = controller.getStorefront(shop.slug());

        assertEquals(HttpStatus.OK, response.getStatusCode());
        var body = response.getBody();
        assertEquals(2, body.products().size());
        var atta = body.products().stream()
                .filter(p -> p.sku().equals("ATTA10")).findFirst().orElseThrow();
        assertTrue(atta.inStock());
        assertEquals(54900L, atta.mrpPaise());
        assertEquals(9, atta.discountPercent());
        assertEquals("https://example.com/atta.png", atta.imageUrl());
        assertFalse(body.products().stream()
                .filter(p -> p.sku().equals("RICE5")).findFirst().orElseThrow().inStock());
        assertEquals("sharma@okhdfc", body.upiId());
    }

    @Test
    void cashCheckoutCreatesPendingOrderWithDeliveryFeeAndSavings() {
        var response = controller.checkout(shop.slug(), "key-cash-1",
                checkout(PaymentMethod.CASH, 1));

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        var order = response.getBody().order();
        assertEquals(OrderStatus.PENDING, order.status());
        assertEquals(OrderSource.STOREFRONT, order.source());
        assertEquals(49900, order.subtotalPaise());
        assertEquals(5000, order.savingsPaise());
        assertEquals(0, order.deliveryFeePaise());
        assertEquals(49900, order.totalPaise());
        assertEquals(7, productService.getProduct(shop.slug(), "ATTA10").stockQuantity());
    }

    @Test
    void smallCartPaysDeliveryFeeAndReplayDoesNotDuplicate() {
        productService.createProduct(shop.slug(), new CreateProductRequest(
                "Sugar 1kg", "SUGAR1", 4500, 10, "Grocery"));
        var request = new CreateOrderRequest("Priya Verma", "9810012345",
                List.of(new CreateOrderRequest.OrderItemRequest("SUGAR1", 2)),
                PaymentMethod.CASH, "House 12", null);

        var first = controller.checkout(shop.slug(), "key-small-1", request);
        var replay = controller.checkout(shop.slug(), "key-small-1", request);

        assertEquals(HttpStatus.CREATED, first.getStatusCode());
        assertEquals(HttpStatus.OK, replay.getStatusCode());
        assertEquals(first.getBody().order().id(), replay.getBody().order().id());
        assertEquals(2500, first.getBody().order().deliveryFeePaise());
        assertEquals(9000 + 2500, first.getBody().order().totalPaise());
        assertEquals(1, orderService.listOrders(shop.slug()).size());
    }

    @Test
    void upiCheckoutReturnsPayLinkForTheOrderTotal() {
        var response = controller.checkout(shop.slug(), "key-upi-1",
                checkout(PaymentMethod.UPI, 1));

        String url = response.getBody().upiPayUrl();
        assertTrue(url.startsWith("upi://pay?pa=sharma%40okhdfc"));
        assertTrue(url.contains("am=499.00"));
        assertTrue(url.contains("cu=INR"));
    }

    @Test
    void udhaarCheckoutJoinsKhataAndDuePostsOnConfirmOnly() {
        var response = controller.checkout(shop.slug(), "key-udhaar-1",
                checkout(PaymentMethod.UDHAAR, 1));
        var order = response.getBody().order();

        var customers = customerService.listCustomers(shop.slug(), false);
        assertEquals(1, customers.size());
        assertEquals(0, customers.get(0).outstandingDuePaise());

        orderService.updateStatus(shop.slug(), order.id(), OrderStatus.CONFIRMED);
        assertEquals(order.totalPaise(),
                customerService.getCustomer(shop.slug(), customers.get(0).id())
                        .outstandingDuePaise());
        assertEquals(6, productService.getProduct(shop.slug(), "ATTA10").stockQuantity());

        orderService.updateStatus(shop.slug(), order.id(), OrderStatus.CANCELLED);
        assertEquals(0, customerService.getCustomer(shop.slug(), customers.get(0).id())
                .outstandingDuePaise());
        assertEquals(7, productService.getProduct(shop.slug(), "ATTA10").stockQuantity());
    }

    @Test
    void checkoutBeyondShelfStockIsRefused() {
        try {
            controller.checkout(shop.slug(), "key-stock-1", checkout(PaymentMethod.CASH, 99));
            throw new AssertionError("expected insufficient stock");
        } catch (RuntimeException expected) {
            assertTrue(expected.getMessage().contains("Insufficient stock"));
        }
        assertEquals(0, orderService.listOrders(shop.slug()).size());
    }

    @Test
    void unknownShopCheckoutIs404() {
        var response = controller.checkout("no-such-shop", "key-x",
                checkout(PaymentMethod.CASH, 1));
        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }
}
