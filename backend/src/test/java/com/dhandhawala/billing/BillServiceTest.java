package com.dhandhawala.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.dhandhawala.customer.CreateCustomerRequest;
import com.dhandhawala.customer.Customer;
import com.dhandhawala.customer.CustomerDueEntry;
import com.dhandhawala.customer.CustomerNotFoundException;
import com.dhandhawala.customer.CustomerService;
import com.dhandhawala.customer.DueEntryType;
import com.dhandhawala.product.CreateProductRequest;
import com.dhandhawala.product.InsufficientStockException;
import com.dhandhawala.product.ProductService;
import com.dhandhawala.shop.CreateShopRequest;
import com.dhandhawala.shop.ShopService;
import com.dhandhawala.shop.ShopType;
import java.util.List;
import java.util.UUID;
import com.dhandhawala.idempotency.IdempotencyConflictException;
import com.dhandhawala.idempotency.IdempotentResult;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BillServiceTest {

    private ProductService productService;
    private CustomerService customerService;
    private BillService billService;

    @BeforeEach
    void setUp() {
        ShopService shopService = new ShopService();
        productService = new ProductService(shopService);
        customerService = new CustomerService(shopService);
        billService = new BillService(productService, customerService);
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

    private Customer createPriya(long openingDuePaise) {
        return customerService.createCustomer("sharma-kirana-store",
                new CreateCustomerRequest("Priya Verma", "9810012345", openingDuePaise));
    }

    @Test
    void udhaarBillPostsDueEntryToCustomerKhata() {
        Customer priya = createPriya(50000);

        Bill bill = billService.createBill("sharma-kirana-store", new CreateBillRequest(
                List.of(new CreateBillRequest.BillItemRequest("ATTA-10", 1),
                        new CreateBillRequest.BillItemRequest("SUGAR-1", 2)),
                PaymentMethod.UDHAAR, priya.id()));

        assertEquals(priya.id(), bill.customerId());
        long expectedDue = 50000 + 54900 + 2 * 4500;
        assertEquals(expectedDue, customerService.getCustomer(
                "sharma-kirana-store", priya.id()).outstandingDuePaise());
        List<CustomerDueEntry> entries = customerService.listDueEntries(
                "sharma-kirana-store", priya.id());
        assertEquals(2, entries.size());
        CustomerDueEntry posted = entries.get(1);
        assertEquals(DueEntryType.DUE, posted.type());
        assertEquals(bill.totalPaise(), posted.amountPaise());
        assertEquals(expectedDue, posted.balanceAfterPaise());
        assertEquals("Bill #" + bill.billNumber(), posted.note());
        assertEquals(24, productService.getProduct(
                "sharma-kirana-store", "ATTA-10").stockQuantity());
    }

    @Test
    void udhaarBillWithoutCustomerIsRejectedBeforeStockMoves() {
        assertThrows(IllegalArgumentException.class, () -> billService.createBill(
                "sharma-kirana-store", new CreateBillRequest(
                        List.of(new CreateBillRequest.BillItemRequest("ATTA-10", 1)),
                        PaymentMethod.UDHAAR)));

        assertEquals(25, productService.getProduct(
                "sharma-kirana-store", "ATTA-10").stockQuantity());
        assertEquals(0, billService.listBills("sharma-kirana-store").size());
    }

    @Test
    void udhaarBillForUnknownCustomerIsRejectedBeforeStockMoves() {
        assertThrows(CustomerNotFoundException.class, () -> billService.createBill(
                "sharma-kirana-store", new CreateBillRequest(
                        List.of(new CreateBillRequest.BillItemRequest("ATTA-10", 1)),
                        PaymentMethod.UDHAAR, UUID.randomUUID())));

        assertEquals(25, productService.getProduct(
                "sharma-kirana-store", "ATTA-10").stockQuantity());
        assertEquals(0, billService.listBills("sharma-kirana-store").size());
    }

    @Test
    void cashBillLinkedToCustomerCreatesNoDue() {
        Customer priya = createPriya(0);

        Bill bill = billService.createBill("sharma-kirana-store", new CreateBillRequest(
                List.of(new CreateBillRequest.BillItemRequest("SUGAR-1", 1)),
                PaymentMethod.CASH, priya.id()));

        assertEquals(priya.id(), bill.customerId());
        assertEquals(0, customerService.getCustomer(
                "sharma-kirana-store", priya.id()).outstandingDuePaise());
        assertEquals(0, customerService.listDueEntries(
                "sharma-kirana-store", priya.id()).size());
    }

    @Test
    void sameKeyAndPayloadReplaysBillWithoutMovingStockTwice() {
        CreateBillRequest request = new CreateBillRequest(
                List.of(new CreateBillRequest.BillItemRequest("ATTA-10", 1)),
                PaymentMethod.CASH);

        IdempotentResult<Bill> first = billService.createBill(
                "sharma-kirana-store", request, "bill-key-1");
        IdempotentResult<Bill> retry = billService.createBill(
                "sharma-kirana-store", request, "bill-key-1");

        assertFalse(first.replayed());
        assertTrue(retry.replayed());
        assertEquals(first.value().id(), retry.value().id());
        assertEquals(1, billService.listBills("sharma-kirana-store").size());
        assertEquals(24, productService.getProduct(
                "sharma-kirana-store", "ATTA-10").stockQuantity());
    }

    @Test
    void udhaarBillRetryPostsKhataDueOnlyOnce() {
        Customer priya = createPriya(0);
        CreateBillRequest request = new CreateBillRequest(
                List.of(new CreateBillRequest.BillItemRequest("SUGAR-1", 2)),
                PaymentMethod.UDHAAR, priya.id());

        billService.createBill("sharma-kirana-store", request, "bill-key-2");
        IdempotentResult<Bill> retry = billService.createBill(
                "sharma-kirana-store", request, "bill-key-2");

        assertTrue(retry.replayed());
        assertEquals(9000, customerService.getCustomer(
                "sharma-kirana-store", priya.id()).outstandingDuePaise());
        assertEquals(1, customerService.listDueEntries(
                "sharma-kirana-store", priya.id()).size());
    }

    @Test
    void sameKeyWithChangedCartConflicts() {
        billService.createBill("sharma-kirana-store", new CreateBillRequest(
                List.of(new CreateBillRequest.BillItemRequest("ATTA-10", 1)),
                PaymentMethod.CASH), "bill-key-3");

        assertThrows(IdempotencyConflictException.class, () ->
                billService.createBill("sharma-kirana-store", new CreateBillRequest(
                        List.of(new CreateBillRequest.BillItemRequest("ATTA-10", 2)),
                        PaymentMethod.CASH), "bill-key-3"));
        assertEquals(24, productService.getProduct(
                "sharma-kirana-store", "ATTA-10").stockQuantity());
    }

}
