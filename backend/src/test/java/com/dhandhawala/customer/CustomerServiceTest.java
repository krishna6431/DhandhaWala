package com.dhandhawala.customer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.dhandhawala.shop.CreateShopRequest;
import com.dhandhawala.shop.ShopNotFoundException;
import com.dhandhawala.shop.ShopService;
import com.dhandhawala.shop.ShopType;
import java.util.List;
import com.dhandhawala.idempotency.IdempotencyConflictException;
import com.dhandhawala.idempotency.IdempotentResult;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CustomerServiceTest {

    private CustomerService customerService;

    @BeforeEach
    void setUp() {
        ShopService shopService = new ShopService();
        customerService = new CustomerService(shopService);
        shopService.createShop(new CreateShopRequest(
                "Sharma Kirana Store", "Ramesh Sharma", ShopType.KIRANA, "Gurugram", null));
    }

    private Customer createPriya(long openingDuePaise) {
        return customerService.createCustomer("sharma-kirana-store",
                new CreateCustomerRequest("Priya Verma", "+91 98100-12345", openingDuePaise));
    }

    @Test
    void createsCustomerWithNormalizedPhoneAndOpeningDueLedgerEntry() {
        Customer customer = createPriya(50000);

        assertEquals("9810012345", customer.phone());
        assertEquals(50000, customer.outstandingDuePaise());
        List<CustomerDueEntry> entries = customerService.listDueEntries(
                "sharma-kirana-store", customer.id());
        assertEquals(1, entries.size());
        assertEquals(DueEntryType.DUE, entries.get(0).type());
        assertEquals(50000, entries.get(0).balanceAfterPaise());
    }

    @Test
    void duplicatePhoneInSameShopIsRejectedAcrossFormats() {
        createPriya(0);

        assertThrows(DuplicateCustomerPhoneException.class, () ->
                customerService.createCustomer("sharma-kirana-store",
                        new CreateCustomerRequest("Priya V", "919810012345", 0)));
    }

    @Test
    void addDueAndPaymentUpdateBalanceAndLedger() {
        Customer customer = createPriya(50000);

        CustomerDueEntry due = customerService.addDue("sharma-kirana-store", customer.id(),
                new AdjustDueRequest(12500, "Atta on udhaar"));
        assertEquals(62500, due.balanceAfterPaise());

        CustomerDueEntry payment = customerService.recordPayment(
                "sharma-kirana-store", customer.id(),
                new AdjustDueRequest(20000, "UPI payment"));
        assertEquals(42500, payment.balanceAfterPaise());
        assertEquals(42500, customerService.getCustomer(
                "sharma-kirana-store", customer.id()).outstandingDuePaise());
        assertEquals(3, customerService.listDueEntries(
                "sharma-kirana-store", customer.id()).size());
    }

    @Test
    void paymentBeyondOutstandingIsRejectedAndBalanceUnchanged() {
        Customer customer = createPriya(10000);

        assertThrows(ExcessPaymentException.class, () ->
                customerService.recordPayment("sharma-kirana-store", customer.id(),
                        new AdjustDueRequest(10001, null)));
        assertEquals(10000, customerService.getCustomer(
                "sharma-kirana-store", customer.id()).outstandingDuePaise());
    }

    @Test
    void onlyWithDuesListsBiggestDebtorsFirst() {
        createPriya(50000);
        customerService.createCustomer("sharma-kirana-store",
                new CreateCustomerRequest("Amit Kumar", "9810012346", 90000));
        customerService.createCustomer("sharma-kirana-store",
                new CreateCustomerRequest("Neha Singh", "9810012347", 0));

        List<Customer> debtors = customerService.listCustomers("sharma-kirana-store", true);

        assertEquals(2, debtors.size());
        assertEquals("Amit Kumar", debtors.get(0).name());
        assertEquals(3, customerService.listCustomers("sharma-kirana-store", false).size());
    }

    @Test
    void unknownShopIsRejected() {
        assertThrows(ShopNotFoundException.class, () ->
                customerService.createCustomer("no-such-shop",
                        new CreateCustomerRequest("Priya Verma", "9810012345", 0)));
    }

    @Test
    void sameKeyAndPayloadReplaysPaymentWithoutReducingBalanceTwice() {
        Customer customer = createPriya(50000);
        AdjustDueRequest request = new AdjustDueRequest(20000, "UPI payment");

        IdempotentResult<CustomerDueEntry> first = customerService.recordPayment(
                "sharma-kirana-store", customer.id(), request, "pay-key-1");
        IdempotentResult<CustomerDueEntry> retry = customerService.recordPayment(
                "sharma-kirana-store", customer.id(), request, "pay-key-1");

        assertFalse(first.replayed());
        assertTrue(retry.replayed());
        assertEquals(first.value().id(), retry.value().id());
        assertEquals(30000, customerService.getCustomer(
                "sharma-kirana-store", customer.id()).outstandingDuePaise());
        assertEquals(2, customerService.listDueEntries(
                "sharma-kirana-store", customer.id()).size());
    }

    @Test
    void sameKeyWithChangedAmountConflicts() {
        Customer customer = createPriya(50000);
        customerService.recordPayment("sharma-kirana-store", customer.id(),
                new AdjustDueRequest(20000, "UPI payment"), "pay-key-2");

        assertThrows(IdempotencyConflictException.class, () ->
                customerService.recordPayment("sharma-kirana-store", customer.id(),
                        new AdjustDueRequest(10000, "UPI payment"), "pay-key-2"));
        assertEquals(30000, customerService.getCustomer(
                "sharma-kirana-store", customer.id()).outstandingDuePaise());
    }

}
