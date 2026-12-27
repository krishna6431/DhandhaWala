package com.dhandhawala.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShopRepository extends JpaRepository<ShopEntity, UUID> {

    Optional<ShopEntity> findBySlug(String slug);

    boolean existsBySlug(String slug);
}
