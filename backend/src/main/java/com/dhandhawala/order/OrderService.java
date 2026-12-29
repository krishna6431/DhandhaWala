package com.dhandhawala.order;

import com.dhandhawala.persistence.OrderEntity;
import com.dhandhawala.persistence.OrderRepository;
import com.dhandhawala.product.Product;
import com.dhandhawala.product.ProductService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
 */
@Service
public class OrderService {

    private final ProductService productService;
    private final Map<String, List<Order>> ordersByShop = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> nextOrderNumberByShop = new ConcurrentHashMap<>();
    private final OrderRepository orderRepository;

    @Autowired
    public OrderService(ProductService productService,
                        ObjectProvider<OrderRepository> orderRepository) {
        this.productService = productService;
        this.orderRepository = orderRepository.getIfAvailable();
    }

    /** In-memory constructor for unit tests. */
    public OrderService(ProductService productService) {
        this.productService = productService;
        this.orderRepository = null;
    }

    public Order createOrder(String shopSlug, CreateOrderRequest request) {
        Map<String, Integer> quantityBySku = new LinkedHashMap<>();
        for (CreateOrderRequest.OrderItemRequest item : request.items()) {
            quantityBySku.merge(item.sku().trim().toUpperCase(), item.quantity(), Integer::sum);
        }
        List<Order.OrderLine> lines = new ArrayList<>();
        long totalPaise = 0;
        for (Map.Entry<String, Integer> entry : quantityBySku.entrySet()) {
            Product product = productService.getProduct(shopSlug, entry.getKey());
            long lineTotalPaise = product.pricePaise() * entry.getValue();
            totalPaise += lineTotalPaise;
            lines.add(new Order.OrderLine(product.sku(), product.name(),
                    product.pricePaise(), entry.getValue(), lineTotalPaise));
        }
        long orderNumber = orderRepository != null
                ? orderRepository.maxOrderNumber(shopSlug) + 1
                : nextOrderNumberByShop.computeIfAbsent(shopSlug, slug -> new AtomicLong())
                        .incrementAndGet();
        Instant now = Instant.now();
        Order order = new Order(UUID.randomUUID(), shopSlug, orderNumber,
                request.customerName().trim(),
                request.customerPhone() == null ? null : request.customerPhone().trim(),
                List.copyOf(lines), totalPaise, OrderStatus.PENDING, now, now);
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
        if (next == OrderStatus.CANCELLED && current.status() == OrderStatus.CONFIRMED) {
            restoreStock(shopSlug, current);
        }
        return updated;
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
