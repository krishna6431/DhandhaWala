package com.dhandhawala.storefront;

import com.dhandhawala.billing.PaymentMethod;
import com.dhandhawala.customer.Customer;
import com.dhandhawala.customer.CustomerService;
import com.dhandhawala.idempotency.IdempotencyConflictException;
import com.dhandhawala.idempotency.IdempotencyInProgressException;
import com.dhandhawala.order.CreateOrderRequest;
import com.dhandhawala.order.Order;
import com.dhandhawala.order.OrderService;
import com.dhandhawala.order.OrderSource;
import com.dhandhawala.product.InsufficientStockException;
import com.dhandhawala.product.ProductNotFoundException;
import com.dhandhawala.product.ProductService;
import com.dhandhawala.shop.Shop;
import com.dhandhawala.shop.ShopResponse;
import com.dhandhawala.shop.ShopService;
import jakarta.validation.Valid;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The public shop page a customer opens from WhatsApp or Instagram -
 * Blinkit-style catalog, cart and checkout with no login. It is a
 * separate read model from the authenticated product API: customers
 * see photo, details, pack size, price, MRP offer and in-stock, never
 * exact stock counts. The shop UPI id is shown on purpose here: it is
 * the payee address the customer pays to, like a QR code on the
 * counter, and checkout builds the upi://pay link from it. No payment
 * gateway is involved; the shop verifies the UPI credit and confirms
 * the order from the dashboard, which is also when stock moves and an
 * UDHAAR due posts to the khata.
 */
@RestController
@RequestMapping("/api/shops/{slug}/storefront")
public class StorefrontController {

    private final ShopService shopService;
    private final ProductService productService;
    private final OrderService orderService;
    private final CustomerService customerService;

    public StorefrontController(ShopService shopService, ProductService productService,
                                OrderService orderService, CustomerService customerService) {
        this.shopService = shopService;
        this.productService = productService;
        this.orderService = orderService;
        this.customerService = customerService;
    }

    /** One product as a customer sees it. */
    public record StorefrontProduct(
            String sku, String name, long pricePaise, Long mrpPaise,
            int discountPercent, String category, String description,
            String unitLabel, String imageUrl, boolean inStock) {
    }

    public record StorefrontResponse(
            ShopResponse shop, String upiId,
            long freeDeliveryAbovePaise, long deliveryFeePaise,
            List<StorefrontProduct> products) {
    }

    /**
     * What the customer gets after placing an order: the order itself,
     * the UPI pay link when they chose UPI and the shop has a UPI id,
     * and one plain instruction for the chosen payment method.
     */
    public record CheckoutResponse(Order order, String upiPayUrl, String paymentInstruction) {
    }

    @GetMapping
    public ResponseEntity<StorefrontResponse> getStorefront(@PathVariable String slug) {
        return shopService.findBySlug(slug)
                .map(shop -> ResponseEntity.ok(new StorefrontResponse(
                        ShopResponse.from(shop),
                        shop.upiId(),
                        OrderSource.FREE_DELIVERY_ABOVE_PAISE,
                        OrderSource.DELIVERY_FEE_PAISE,
                        productService.listProducts(slug).stream()
                                .filter(product -> product.active())
                                .map(product -> new StorefrontProduct(
                                        product.sku(), product.name(), product.pricePaise(),
                                        product.mrpPaise(), product.discountPercent(),
                                        product.category(), product.description(),
                                        product.unitLabel(), product.imageUrl(),
                                        product.stockQuantity() > 0))
                                .toList())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Places a pending order from the public cart. The Idempotency-Key
     * header makes a double-tap or retry replay the same order. UDHAAR
     * resolves the customer into the shop khata by phone; the due posts
     * when the shop confirms, together with the stock deduction.
     */
    @PostMapping("/checkout")
    public ResponseEntity<CheckoutResponse> checkout(
            @PathVariable String slug,
            @RequestHeader(value = "Idempotency-Key", required = false)
            String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request) {
        Shop shop = shopService.findBySlug(slug).orElse(null);
        if (shop == null) {
            return ResponseEntity.notFound().build();
        }
        PaymentMethod payment = request.paymentMethodOrDefault();
        UUID customerId = null;
        if (payment == PaymentMethod.UDHAAR) {
            if (request.customerPhone() == null || request.customerPhone().isBlank()) {
                throw new IllegalArgumentException(
                        "A phone number is required for udhaar, so the shop knows whose khata to add it to");
            }
            Customer customer = customerService.findOrCreateCustomer(
                    slug, request.customerName(), request.customerPhone());
            customerId = customer.id();
        }
        var result = orderService.createOrder(
                slug, request, idempotencyKey, OrderSource.STOREFRONT, customerId);
        Order order = result.value();
        ResponseEntity.BodyBuilder response = ResponseEntity.status(
                result.replayed() ? HttpStatus.OK : HttpStatus.CREATED);
        if (result.replayed()) {
            response.header("Idempotency-Replayed", "true");
        }
        return response.body(new CheckoutResponse(
                order, upiPayUrl(shop, order), paymentInstruction(shop, order)));
    }

    private String upiPayUrl(Shop shop, Order order) {
        if (order.paymentMethod() != PaymentMethod.UPI
                || shop.upiId() == null || shop.upiId().isBlank()) {
            return null;
        }
        String amount = String.format(Locale.ROOT, "%.2f", order.totalPaise() / 100.0);
        return "upi://pay?pa=" + encode(shop.upiId().trim())
                + "&pn=" + encode(shop.name())
                + "&am=" + amount
                + "&cu=INR&tn=" + encode("Order #" + order.orderNumber()
                        + " " + shop.name());
    }

    private String paymentInstruction(Shop shop, Order order) {
        return switch (order.paymentMethod()) {
            case UPI -> shop.upiId() == null || shop.upiId().isBlank()
                    ? "The shop will share its UPI details to complete payment."
                    : "Pay with any UPI app, then the shop confirms your order.";
            case UDHAAR -> "Added to your khata at " + shop.name()
                    + " once the shop confirms. Pay the shop later.";
            case CASH -> "Pay in cash when your order arrives.";
        };
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    @ExceptionHandler(ProductNotFoundException.class)
    public ResponseEntity<String> handleNotFound(RuntimeException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(exception.getMessage());
    }

    @ExceptionHandler({InsufficientStockException.class,
            IdempotencyConflictException.class,
            IdempotencyInProgressException.class})
    public ResponseEntity<String> handleConflict(RuntimeException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(exception.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> handleBadRequest(IllegalArgumentException exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(exception.getMessage());
    }
}
