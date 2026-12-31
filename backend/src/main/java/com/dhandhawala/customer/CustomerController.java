package com.dhandhawala.customer;

import com.dhandhawala.auth.Permission;
import com.dhandhawala.auth.RequirePermission;
import com.dhandhawala.idempotency.IdempotencyConflictException;
import com.dhandhawala.idempotency.IdempotencyInProgressException;
import com.dhandhawala.idempotency.IdempotentResult;
import com.dhandhawala.shop.ShopNotFoundException;
import jakarta.validation.Valid;
import java.util.List;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shops/{slug}/customers")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @RequirePermission(Permission.MANAGE_CUSTOMERS)
    @PostMapping
    public ResponseEntity<Customer> createCustomer(
            @PathVariable String slug, @Valid @RequestBody CreateCustomerRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(customerService.createCustomer(slug, request));
    }

    @RequirePermission(Permission.VIEW_CUSTOMERS)
    @GetMapping
    public List<Customer> listCustomers(
            @PathVariable String slug,
            @RequestParam(defaultValue = "false") boolean onlyWithDues) {
        return customerService.listCustomers(slug, onlyWithDues);
    }

    @RequirePermission(Permission.VIEW_CUSTOMERS)
    @GetMapping("/{customerId}")
    public Customer getCustomer(@PathVariable String slug, @PathVariable UUID customerId) {
        return customerService.getCustomer(slug, customerId);
    }

    @RequirePermission(Permission.VIEW_CUSTOMERS)
    @GetMapping("/{customerId}/dues")
    public List<CustomerDueEntry> listDueEntries(
            @PathVariable String slug, @PathVariable UUID customerId) {
        return customerService.listDueEntries(slug, customerId);
    }

    @RequirePermission(Permission.MANAGE_CUSTOMERS)
    @PostMapping("/{customerId}/dues")
    public ResponseEntity<CustomerDueEntry> addDue(
            @PathVariable String slug,
            @PathVariable UUID customerId,
            @Valid @RequestBody AdjustDueRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(customerService.addDue(slug, customerId, request));
    }

    /**
     * Clients may send an Idempotency-Key header, one per logical
     * payment, and resend it on retry. First success is 201; a
     * replay is 200 with Idempotency-Replayed: true and the
     * original ledger entry, so the balance moves once.
     */
    @RequirePermission(Permission.MANAGE_CUSTOMERS)
    @PostMapping("/{customerId}/payments")
    public ResponseEntity<CustomerDueEntry> recordPayment(
            @PathVariable String slug,
            @PathVariable UUID customerId,
            @RequestHeader(value = "Idempotency-Key", required = false)
            String idempotencyKey,
            @Valid @RequestBody AdjustDueRequest request) {
        IdempotentResult<CustomerDueEntry> result = customerService
                .recordPayment(slug, customerId, request, idempotencyKey);
        ResponseEntity.BodyBuilder response = ResponseEntity.status(
                result.replayed() ? HttpStatus.OK : HttpStatus.CREATED);
        if (result.replayed()) {
            response.header("Idempotency-Replayed", "true");
        }
        return response.body(result.value());
    }

    @ExceptionHandler({ShopNotFoundException.class, CustomerNotFoundException.class})
    public ResponseEntity<String> handleNotFound(RuntimeException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(exception.getMessage());
    }

    @ExceptionHandler({DuplicateCustomerPhoneException.class, ExcessPaymentException.class,
            IdempotencyConflictException.class, IdempotencyInProgressException.class})
    public ResponseEntity<String> handleConflict(RuntimeException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(exception.getMessage());
    }
}
