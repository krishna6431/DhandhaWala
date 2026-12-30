package com.dhandhawala.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface CustomerRepository extends JpaRepository<CustomerEntity, UUID> {

    Optional<CustomerEntity> findByShopSlugAndId(String shopSlug, UUID id);

    boolean existsByShopSlugAndPhone(String shopSlug, String phone);

    List<CustomerEntity> findByShopSlugOrderByOutstandingDuePaiseDescNameAsc(String shopSlug);

    List<CustomerEntity> findByShopSlugAndOutstandingDuePaiseGreaterThanOrderByOutstandingDuePaiseDescNameAsc(
            String shopSlug, long thresholdPaise);

    @Modifying
    @Transactional
    @Query("update CustomerEntity c set c.outstandingDuePaise = c.outstandingDuePaise + :amountPaise, "
            + "c.updatedAt = :now where c.shopSlug = :shopSlug and c.id = :id")
    int addDue(@Param("shopSlug") String shopSlug, @Param("id") UUID id,
               @Param("amountPaise") long amountPaise, @Param("now") Instant now);

    /**
     * Atomic payment: the WHERE clause refuses to drive the balance below
     * zero, so two simultaneous payments cannot both settle the same due.
     * Returns 1 when applied, 0 when the payment exceeds the outstanding.
     */
    @Modifying
    @Transactional
    @Query("update CustomerEntity c set c.outstandingDuePaise = c.outstandingDuePaise - :amountPaise, "
            + "c.updatedAt = :now where c.shopSlug = :shopSlug and c.id = :id "
            + "and c.outstandingDuePaise >= :amountPaise")
    int recordPayment(@Param("shopSlug") String shopSlug, @Param("id") UUID id,
                      @Param("amountPaise") long amountPaise, @Param("now") Instant now);
}
