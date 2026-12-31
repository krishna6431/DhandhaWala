package com.dhandhawala.billing;

import com.dhandhawala.auth.Permission;
import com.dhandhawala.auth.RequirePermission;
import com.dhandhawala.customer.CustomerNotFoundException;
import com.dhandhawala.idempotency.IdempotencyConflictException;
import com.dhandhawala.idempotency.IdempotencyInProgressException;
import com.dhandhawala.idempotency.IdempotentResult;
import com.dhandhawala.product.InsufficientStockException;
import com.dhandhawala.product.ProductNotFoundException;
import com.dhandhawala.shop.ShopNotFoundException;
import jakarta.validation.Valid;
import java.util.List;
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

@RestController
@RequestMapping("/api/shops/{slug}/bills")
public class BillController {

    private final BillService billService;

    public BillController(BillService billService) {
        this.billService = billService;
    }

    /**
     * Clients may send an Idempotency-Key header, one per logical
     * bill, and resend it on retry. First success is 201; a replay
     * of the same key and payload is 200 with Idempotency-Replayed:
     * true and the original bill, so stock and khata move once.
     */
    @RequirePermission(Permission.CREATE_BILL)
    @PostMapping
    public ResponseEntity<Bill> createBill(
            @PathVariable String slug,
            @RequestHeader(value = "Idempotency-Key", required = false)
            String idempotencyKey,
            @Valid @RequestBody CreateBillRequest request) {
        IdempotentResult<Bill> result =
                billService.createBill(slug, request, idempotencyKey);
        ResponseEntity.BodyBuilder response = ResponseEntity.status(
                result.replayed() ? HttpStatus.OK : HttpStatus.CREATED);
        if (result.replayed()) {
            response.header("Idempotency-Replayed", "true");
        }
        return response.body(result.value());
    }

    @RequirePermission(Permission.VIEW_REPORTS)
    @GetMapping
    public List<Bill> listBills(@PathVariable String slug) {
        return billService.listBills(slug);
    }

    @ExceptionHandler({ProductNotFoundException.class, ShopNotFoundException.class,
            CustomerNotFoundException.class, BillNotFoundException.class})
    public ResponseEntity<String> handleNotFound(RuntimeException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(exception.getMessage());
    }

    @ExceptionHandler({InsufficientStockException.class,
            IdempotencyConflictException.class,
            IdempotencyInProgressException.class})
    public ResponseEntity<String> handleInsufficientStock(RuntimeException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(exception.getMessage());
    }
}
