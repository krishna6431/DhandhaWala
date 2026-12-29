package com.dhandhawala.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<OrderEntity, UUID> {

    List<OrderEntity> findByShopSlugOrderByOrderNumberAsc(String shopSlug);

    Optional<OrderEntity> findByShopSlugAndId(String shopSlug, UUID id);

    @Query("select coalesce(max(o.orderNumber), 0) from OrderEntity o "
            + "where o.shopSlug = :shopSlug")
    long maxOrderNumber(@Param("shopSlug") String shopSlug);
}
