package com.dhandhawala.order;

import com.dhandhawala.idempotency.IdempotencyKey;
import com.dhandhawala.idempotency.IdempotencyOperation;
import com.dhandhawala.idempotency.IdempotencyService;
import com.dhandhawala.idempotency.IdempotentResult;
import com.dhandhawala.idempotency.RequestFingerprint;
import com.dhandhawala.billing.PaymentMethod;
import com.dhandhawala.customer.AdjustDueRequest;
import com.dhandhawala.customer.CustomerService;
import com.dhandhawala.persistence.OrderEntity;
import com.dhandhawala.persistence.OrderRepository;
import com.dhandhawala.product.InsufficientStockException;
import com.dhandhawala.product.Product;
import com.dhandhawala.product.ProductService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Orders with status tracking. Creating an order only snapshots prices;
 * stock moves when the shop confirms, so a pending order that never gets
 * confirmed cannot block inventory. Cancelling a confirmed order restores
 * its stock. Orders persist to PostgreSQL when DATABASE_URL is configured
 * and the per-shop order number continues from the stored maximum.
 *
 * Creation accepts an Idempotency-Key: a double-tap or a retry after a
 * timeout with the same key and payload replays the first order instead
 * of creating a duplicate, while the same key with a changed payload is
 * a conflict. The rules live in IdempotencyService so bills and payments
 * adopt them the same way later.
 */
@Service
public class OrderService {

    private final ProductService productService;
    private final CustomerService customerService;
    private final IdempotencyService idempotencyService;
    private final Map<String, List<Order>> ordersByShop = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> nextOrderNumberByShop = new ConcurrentHashMap<>();
    private final OrderRepository orderRepository;

    @Autowired
    public OrderService(ProductService productService,
                        CustomerService customerService,
                        IdempotencyService idempotencyService,
                        ObjectProvider<OrderRepository> orderRepository) {
        this.productService = productService;
        this.customerService = customerService;
        this.idempotencyService = idempotencyService;
        this.orderRepository = orderRepository.getIfAvailable();
    }

    /** In-memory constructor for unit tests. */
    public OrderService(ProductService productService) {
        this(productService, null);
    }

    /** In-memory constructor with a khata, for UDHAAR order tests. */
    public OrderService(ProductService productService, CustomerService customerService) {
        this.productService = productService;
        this.customerService = customerService;
        this.idempotencyService = new IdempotencyService();
        this.orderRepository = null;
    }

    public Order createOrder(String shopSlug, CreateOrderRequest request) {
        return createOrder(shopSlug, request, null).value();
    }

    public IdempotentResult<Order> createOrder(String shopSlug,
                                               CreateOrderRequest request,
                                               String idempotencyKey) {
        return createOrder(shopSlug, request, idempotencyKey, OrderSource.DASHBOARD, null);
    }

    /**
     * Storefront checkout enters through here with source STOREFRONT and,
     * for UDHAAR, the khata customer the checkout resolved from the
     * customer's phone. Same idempotency rules as the dashboard: a
     * double-tap on Place order replays, never duplicates.
     */
    public IdempotentResult<Order> createOrder(String shopSlug,
                                               CreateOrderRequest request,
                                               String idempotencyKey,
                                               OrderSource source,
                                               UUID customerId) {
        Map<String, Integer> quantityBySku = mergedQuantities(request);
        // Fingerprint before any product lookup, so a replay returns the
        // original snapshot even if prices changed since the first try.
        String fingerprint = RequestFingerprint.sha256(
                canonicalRequest(request, quantityBySku, source, customerId));
        return idempotencyService.execute(shopSlug,
                IdempotencyOperation.CREATE_ORDER,
                IdempotencyKey.ofNullable(idempotencyKey),
                fingerprint,
                () -> createOrderInternal(shopSlug, request, quantityBySku, source, customerId),
                Order::id,
                orderId -> getOrder(shopSlug, orderId));
    }

    private Map<String, Integer> mergedQuantities(CreateOrderRequest request) {
        Map<String, Integer> quantityBySku = new LinkedHashMap<>();
        for (CreateOrderRequest.OrderItemRequest item : request.items()) {
            quantityBySku.merge(item.sku().trim().toUpperCase(), item.quantity(), Integer::sum);
        }
        return quantityBySku;
    }

    /**
     * Same logical request, same fingerprint: fields trimmed, duplicate
     * SKUs merged and items sorted, so item order in the JSON does not
     * turn a retry into a false conflict.
     */
    private String canonicalRequest(CreateOrderRequest request,
                                    Map<String, Integer> quantityBySku,
                                    OrderSource source, UUID customerId) {
        StringBuilder canonical = new StringBuilder()
                .append(request.customerName().trim()).append('\n')
                .append(request.customerPhone() == null
                        ? "" : request.customerPhone().trim()).append('\n')
                .append(source).append('\n')
                .append(request.paymentMethodOrDefault()).append('\n')
                .append(request.deliveryAddress() == null
                        ? "" : request.deliveryAddress().trim()).append('\n')
                .append(request.note() == null ? "" : request.note().trim()).append('\n')
                .append(customerId == null ? "" : customerId);
        for (Map.Entry<String, Integer> entry
                : new TreeMap<>(quantityBySku).entrySet()) {
            canonical.append('\n').append(entry.getKey())
                    .append('=').append(entry.getValue());
        }
        return canonical.toString();
    }

    private Order createOrderInternal(String shopSlug, CreateOrderRequest request,
                              Map<String, Integer> quantityBySku,
                              OrderSource source, UUID customerId) {
        List<Order.OrderLine> lines = new ArrayList<>();
        long subtotalPaise = 0;
        long savingsPaise = 0;
        for (Map.Entry<String, Integer> entry : quantityBySku.entrySet()) {
            Product product = productService.getProduct(shopSlug, entry.getKey());
            // A customer must not check out more than the shelf holds;
            // the dashboard may still take a pending order beyond stock
            // and settle it at confirmation time.
            if (source == OrderSource.STOREFRONT
                    && entry.getValue() > product.stockQuantity()) {
                throw new InsufficientStockException(
                        product.sku(), product.stockQuantity(), entry.getValue());
            }
            long lineTotalPaise = product.pricePaise() * entry.getValue();
            subtotalPaise += lineTotalPaise;
            if (product.mrpPaise() != null && product.mrpPaise() > product.pricePaise()) {
                savingsPaise += (product.mrpPaise() - product.pricePaise()) * entry.getValue();
            }
            lines.add(new Order.OrderLine(product.sku(), product.name(),
                    product.pricePaise(), product.mrpPaise(),
                    entry.getValue(), lineTotalPaise));
        }
        long deliveryFeePaise = source.deliveryFeePaise(subtotalPaise);
        long orderNumber = orderRepository != null
                ? orderRepository.maxOrderNumber(shopSlug) + 1
                : nextOrderNumberByShop.computeIfAbsent(shopSlug, slug -> new AtomicLong())
                        .incrementAndGet();
        Instant now = Instant.now();
        Order order = new Order(UUID.randomUUID(), shopSlug, orderNumber,
                request.customerName().trim(),
                request.customerPhone() == null ? null : request.customerPhone().trim(),
                List.copyOf(lines), subtotalPaise, savingsPaise, deliveryFeePaise,
                subtotalPaise + deliveryFeePaise,
                request.paymentMethodOrDefault(),
                trimOrNull(request.deliveryAddress()), trimOrNull(request.note()),
                source, customerId, OrderStatus.PENDING, now, now);
        save(order);
        return order;
    }

    public List<Order> listOrders(String shopSlug) {
        productService.listProducts(shopSlug);
        if (orderRepository != null) {
            return orderRepository.findByShopSlugOrderByOrderNumberAsc(shopSlug)
                    .stream().map(OrderEntity::toOrder).toList();
        }
        return List.copyOf(ordersByShop.getOrDefault(shopSlug, List.of()));
    }

    public Order getOrder(String shopSlug, UUID orderId) {
        productService.listProducts(shopSlug);
        if (orderRepository != null) {
            return orderRepository.findByShopSlugAndId(shopSlug, orderId)
                    .map(OrderEntity::toOrder)
                    .orElseThrow(() -> new OrderNotFoundException(shopSlug, orderId));
        }
        return ordersByShop.getOrDefault(shopSlug, List.of()).stream()
                .filter(order -> order.id().equals(orderId))
                .findFirst()
                .orElseThrow(() -> new OrderNotFoundException(shopSlug, orderId));
    }

    public Order updateStatus(String shopSlug, UUID orderId, OrderStatus next) {
        Order current = getOrder(shopSlug, orderId);
        if (!current.status().canMoveTo(next)) {
            throw new InvalidOrderTransitionException(current.status(), next);
        }
        if (next == OrderStatus.CONFIRMED) {
            deductStock(shopSlug, current);
        }
        Order updated = current.withStatus(next, Instant.now());
        try {
            save(updated);
        } catch (RuntimeException failure) {
            if (next == OrderStatus.CONFIRMED) {
                restoreStock(shopSlug, current);
            }
            throw failure;
        }
        // UDHAAR money moves with stock, on confirmation: the due posts
        // to the khata only once the shop accepts the order, and
        // cancelling a confirmed order reverses it with a PAYMENT entry
        // so the ledger stays append-only and auditable.
        if (next == OrderStatus.CONFIRMED) {
            postUdhaarDue(shopSlug, current);
        }
        if (next == OrderStatus.CANCELLED && current.status() == OrderStatus.CONFIRMED) {
            restoreStock(shopSlug, current);
            reverseUdhaarDue(shopSlug, current);
        }
        return updated;
    }

    private boolean isUdhaar(Order order) {
        return order.paymentMethod() == PaymentMethod.UDHAAR
                && order.customerId() != null && customerService != null;
    }

    private void postUdhaarDue(String shopSlug, Order order) {
        if (isUdhaar(order)) {
            customerService.addDue(shopSlug, order.customerId(), new AdjustDueRequest(
                    order.totalPaise(), "Order #" + order.orderNumber()));
        }
    }

    private void reverseUdhaarDue(String shopSlug, Order order) {
        if (!isUdhaar(order)) {
            return;
        }
        try {
            customerService.recordPayment(shopSlug, order.customerId(),
                    new AdjustDueRequest(order.totalPaise(),
                            "Order #" + order.orderNumber() + " cancelled"));
        } catch (RuntimeException alreadySettled) {
            // The customer may have paid part of the due already; the
            // cancellation still stands and the shopkeeper settles the
            // remainder from the khata page.
        }
    }

    private static String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void deductStock(String shopSlug, Order order) {
        List<Order.OrderLine> deducted = new ArrayList<>();
        try {
            for (Order.OrderLine line : order.lines()) {
                productService.adjustStock(shopSlug, line.sku(), -line.quantity());
                deducted.add(line);
            }
        } catch (RuntimeException failure) {
            for (Order.OrderLine line : deducted) {
                productService.adjustStock(shopSlug, line.sku(), line.quantity());
            }
            throw failure;
        }
    }

    private void restoreStock(String shopSlug, Order order) {
        for (Order.OrderLine line : order.lines()) {
            productService.adjustStock(shopSlug, line.sku(), line.quantity());
        }
    }

    private void save(Order order) {
        if (orderRepository != null) {
            orderRepository.save(OrderEntity.from(order));
            return;
        }
        List<Order> orders = ordersByShop.computeIfAbsent(
                order.shopSlug(), slug -> new ArrayList<>());
        synchronized (orders) {
            orders.removeIf(existing -> existing.id().equals(order.id()));
            orders.add(order);
            orders.sort((a, b) -> Long.compare(a.orderNumber(), b.orderNumber()));
        }
    }
}
