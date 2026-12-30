package com.dhandhawala.customer;

import com.dhandhawala.persistence.CustomerDueEntryEntity;
import com.dhandhawala.persistence.CustomerDueEntryRepository;
import com.dhandhawala.persistence.CustomerEntity;
import com.dhandhawala.persistence.CustomerRepository;
import com.dhandhawala.shop.ShopNotFoundException;
import com.dhandhawala.shop.ShopService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Customers and their udhaar ledger for one shop at a time. The balance
 * on the customer is the fast read; every change also appends a ledger
 * entry with the balance after it, so the khata stays auditable. A
 * payment can never exceed the outstanding due: PostgreSQL enforces it
 * with a conditional UPDATE, the in-memory fallback with a per-key
 * ConcurrentHashMap.compute. Persists when DATABASE_URL is configured.
 */
@Service
public class CustomerService {

    private final ShopService shopService;
    private final Map<String, Customer> customersByShopAndId = new ConcurrentHashMap<>();
    private final Map<UUID, List<CustomerDueEntry>> entriesByCustomer = new ConcurrentHashMap<>();
    private final CustomerRepository customerRepository;
    private final CustomerDueEntryRepository entryRepository;

    @Autowired
    public CustomerService(ShopService shopService,
                           ObjectProvider<CustomerRepository> customerRepository,
                           ObjectProvider<CustomerDueEntryRepository> entryRepository) {
        this.shopService = shopService;
        this.customerRepository = customerRepository.getIfAvailable();
        this.entryRepository = entryRepository.getIfAvailable();
    }

    /** In-memory constructor for unit tests. */
    public CustomerService(ShopService shopService) {
        this.shopService = shopService;
        this.customerRepository = null;
        this.entryRepository = null;
    }

    public Customer createCustomer(String shopSlug, CreateCustomerRequest request) {
        requireShop(shopSlug);
        String phone = normalizePhone(request.phone());
        Instant now = Instant.now();
        Customer customer = new Customer(UUID.randomUUID(), shopSlug, request.name().trim(),
                phone, request.openingDuePaise(), now, now);
        if (customerRepository != null) {
            if (customerRepository.existsByShopSlugAndPhone(shopSlug, phone)) {
                throw new DuplicateCustomerPhoneException(shopSlug, phone);
            }
            try {
                customerRepository.save(CustomerEntity.from(customer));
            } catch (DataIntegrityViolationException race) {
                throw new DuplicateCustomerPhoneException(shopSlug, phone);
            }
        } else {
            boolean duplicate = customersByShopAndId.values().stream()
                    .anyMatch(c -> c.shopSlug().equals(shopSlug) && c.phone().equals(phone));
            if (duplicate) {
                throw new DuplicateCustomerPhoneException(shopSlug, phone);
            }
            customersByShopAndId.put(key(shopSlug, customer.id()), customer);
        }
        if (request.openingDuePaise() > 0) {
            saveEntry(new CustomerDueEntry(UUID.randomUUID(), customer.id(), shopSlug,
                    DueEntryType.DUE, request.openingDuePaise(),
                    request.openingDuePaise(), "Opening balance", now));
        }
        return customer;
    }

    public List<Customer> listCustomers(String shopSlug, boolean onlyWithDues) {
        requireShop(shopSlug);
        if (customerRepository != null) {
            List<CustomerEntity> entities = onlyWithDues
                    ? customerRepository
                            .findByShopSlugAndOutstandingDuePaiseGreaterThanOrderByOutstandingDuePaiseDescNameAsc(
                                    shopSlug, 0)
                    : customerRepository
                            .findByShopSlugOrderByOutstandingDuePaiseDescNameAsc(shopSlug);
            return entities.stream().map(CustomerEntity::toCustomer).toList();
        }
        return customersByShopAndId.values().stream()
                .filter(c -> c.shopSlug().equals(shopSlug))
                .filter(c -> !onlyWithDues || c.outstandingDuePaise() > 0)
                .sorted(Comparator.comparingLong(Customer::outstandingDuePaise).reversed()
                        .thenComparing(Customer::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public Customer getCustomer(String shopSlug, UUID customerId) {
        requireShop(shopSlug);
        if (customerRepository != null) {
            return customerRepository.findByShopSlugAndId(shopSlug, customerId)
                    .map(CustomerEntity::toCustomer)
                    .orElseThrow(() -> new CustomerNotFoundException(shopSlug, customerId));
        }
        Customer customer = customersByShopAndId.get(key(shopSlug, customerId));
        if (customer == null) {
            throw new CustomerNotFoundException(shopSlug, customerId);
        }
        return customer;
    }

    public CustomerDueEntry addDue(String shopSlug, UUID customerId, AdjustDueRequest request) {
        Customer current = getCustomer(shopSlug, customerId);
        Instant now = Instant.now();
        long balanceAfter;
        if (customerRepository != null) {
            customerRepository.addDue(shopSlug, customerId, request.amountPaise(), now);
            balanceAfter = getCustomer(shopSlug, customerId).outstandingDuePaise();
        } else {
            Customer updated = customersByShopAndId.compute(key(shopSlug, customerId),
                    (key, customer) -> customer.withOutstandingDue(
                            customer.outstandingDuePaise() + request.amountPaise(), now));
            balanceAfter = updated.outstandingDuePaise();
        }
        CustomerDueEntry entry = new CustomerDueEntry(UUID.randomUUID(), customerId, shopSlug,
                DueEntryType.DUE, request.amountPaise(), balanceAfter,
                trimOrNull(request.note()), now);
        saveEntry(entry);
        return entry;
    }

    public CustomerDueEntry recordPayment(String shopSlug, UUID customerId,
                                          AdjustDueRequest request) {
        Customer current = getCustomer(shopSlug, customerId);
        Instant now = Instant.now();
        long balanceAfter;
        if (customerRepository != null) {
            if (customerRepository.recordPayment(
                    shopSlug, customerId, request.amountPaise(), now) == 0) {
                throw new ExcessPaymentException(
                        getCustomer(shopSlug, customerId).outstandingDuePaise(),
                        request.amountPaise());
            }
            balanceAfter = getCustomer(shopSlug, customerId).outstandingDuePaise();
        } else {
            Customer updated = customersByShopAndId.compute(key(shopSlug, customerId),
                    (key, customer) -> {
                        if (request.amountPaise() > customer.outstandingDuePaise()) {
                            throw new ExcessPaymentException(
                                    customer.outstandingDuePaise(), request.amountPaise());
                        }
                        return customer.withOutstandingDue(
                                customer.outstandingDuePaise() - request.amountPaise(), now);
                    });
            balanceAfter = updated.outstandingDuePaise();
        }
        CustomerDueEntry entry = new CustomerDueEntry(UUID.randomUUID(), customerId, shopSlug,
                DueEntryType.PAYMENT, request.amountPaise(), balanceAfter,
                trimOrNull(request.note()), now);
        saveEntry(entry);
        return entry;
    }

    public List<CustomerDueEntry> listDueEntries(String shopSlug, UUID customerId) {
        getCustomer(shopSlug, customerId);
        if (entryRepository != null) {
            return entryRepository
                    .findByShopSlugAndCustomerIdOrderByCreatedAtAsc(shopSlug, customerId)
                    .stream().map(CustomerDueEntryEntity::toEntry).toList();
        }
        return List.copyOf(entriesByCustomer.getOrDefault(customerId, List.of()));
    }

    private void saveEntry(CustomerDueEntry entry) {
        if (entryRepository != null) {
            entryRepository.save(CustomerDueEntryEntity.from(entry));
            return;
        }
        List<CustomerDueEntry> entries = entriesByCustomer.computeIfAbsent(
                entry.customerId(), id -> new ArrayList<>());
        synchronized (entries) {
            entries.add(entry);
        }
    }

    private void requireShop(String shopSlug) {
        if (shopService.findBySlug(shopSlug).isEmpty()) {
            throw new ShopNotFoundException(shopSlug);
        }
    }

    private static String key(String shopSlug, UUID customerId) {
        return shopSlug + ":" + customerId;
    }

    private static String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** "+91 98100-12345", "919810012345" and "9810012345" are one customer. */
    static String normalizePhone(String phone) {
        String digits = phone.replaceAll("[^0-9]", "");
        if (digits.length() == 12 && digits.startsWith("91")) {
            digits = digits.substring(2);
        }
        if (digits.length() != 10) {
            throw new IllegalArgumentException("phone must be a 10 digit mobile number");
        }
        return digits;
    }
}
