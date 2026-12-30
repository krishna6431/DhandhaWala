package com.dhandhawala.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerDueEntryRepository
        extends JpaRepository<CustomerDueEntryEntity, UUID> {

    List<CustomerDueEntryEntity> findByShopSlugAndCustomerIdOrderByCreatedAtAsc(
            String shopSlug, UUID customerId);
}
