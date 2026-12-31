package com.dhandhawala.order;

import com.dhandhawala.auth.Permission;
import com.dhandhawala.auth.RequirePermission;
import com.dhandhawala.idempotency.IdempotencyConflictException;
import com.dhandhawala.idempotency.IdempotencyInProgressException;
import com.dhandhawala.idempotency.IdempotentResult;
import com.dhandhawala.product.InsufficientStockException;
import com.dhandhawala.product.ProductNotFoundException;
import com.dhandhawala.shop.ShopNotFoundException;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shops/{slug}/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    /**
     * Clients may send an Idempotency-Key header, one per logical order,
     * and resend it on retry. First success is 201; a replay of the same
     * key and payload is 200 with Idempotency-Replayed: true and the
     * original order, never a duplicate.
     */
    @RequirePermission(Permission.MANAGE_ORDERS)
    @PostMapping
    public ResponseEntity<Order> createOrder(
            @PathVariable String slug,
            @RequestHeader(value = "Idempotency-Key", required = false)
            String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request) {
        IdempotentResult<Order> result =
                orderService.createOrder(slug, request, idempotencyKey);
        ResponseEntity.BodyBuilder response = ResponseEntity.status(
                result.replayed() ? HttpStatus.OK : HttpStatus.CREATED);
        if (result.replayed()) {
            response.header("Idempotency-Replayed", "true");
        }
        return response.body(result.value());
    }

    @RequirePermission(Permission.VIEW_ORDERS)
    @GetMapping
    public List<Order> listOrders(@PathVariable String slug) {
        return orderService.listOrders(slug);
    }

    @RequirePermission(Permission.VIEW_ORDERS)
    @GetMapping("/{orderId}")
    public Order getOrder(@PathVariable String slug, @PathVariable UUID orderId) {
        return orderService.getOrder(slug, orderId);
    }

    @RequirePermission(Permission.MANAGE_ORDERS)
    @PatchMapping("/{orderId}/status")
    public Order updateStatus(
            @PathVariable String slug,
            @PathVariable UUID orderId,
            @Valid @RequestBody UpdateOrderStatusRequest request) {
        return orderService.updateStatus(slug, orderId, request.status());
    }

    @ExceptionHandler({ProductNotFoundException.class, ShopNotFoundException.class,
            OrderNotFoundException.class})
    public ResponseEntity<String> handleNotFound(RuntimeException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(exception.getMessage());
    }

    @ExceptionHandler({InsufficientStockException.class,
            InvalidOrderTransitionException.class,
            IdempotencyConflictException.class,
            IdempotencyInProgressException.class})
    public ResponseEntity<String> handleConflict(RuntimeException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(exception.getMessage());
    }
}
