package com.dhandhawala.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ProductRepository extends JpaRepository<ProductEntity, UUID> {

    Optional<ProductEntity> findByShopSlugAndSku(String shopSlug, String sku);

    boolean existsByShopSlugAndSku(String shopSlug, String sku);

    List<ProductEntity> findByShopSlugOrderByNameAsc(String shopSlug);

    List<ProductEntity> findByShopSlugAndActiveTrueAndStockQuantityLessThanEqualOrderByStockQuantityAscNameAsc(
            String shopSlug, int threshold);

    /**
     * Atomic stock change: the WHERE clause refuses to drive stock below
     * zero, so two simultaneous sales of the last unit cannot both pass.
     * Returns 1 when applied, 0 when stock was insufficient.
     */
    @Modifying
    @Transactional
    @Query("update ProductEntity p set p.stockQuantity = p.stockQuantity + :delta "
            + "where p.shopSlug = :shopSlug and p.sku = :sku "
            + "and p.stockQuantity + :delta >= 0")
    int adjustStock(@Param("shopSlug") String shopSlug, @Param("sku") String sku,
                    @Param("delta") int delta);
}
