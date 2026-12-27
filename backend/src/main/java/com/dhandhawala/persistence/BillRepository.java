package com.dhandhawala.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BillRepository extends JpaRepository<BillEntity, UUID> {

    List<BillEntity> findByShopSlugOrderByBillNumberAsc(String shopSlug);

    @Query("select coalesce(max(b.billNumber), 0) from BillEntity b where b.shopSlug = :shopSlug")
    long maxBillNumber(@Param("shopSlug") String shopSlug);
}
