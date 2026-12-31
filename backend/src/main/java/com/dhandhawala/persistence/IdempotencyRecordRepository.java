package com.dhandhawala.persistence;

import com.dhandhawala.idempotency.IdempotencyOperation;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface IdempotencyRecordRepository
        extends JpaRepository<IdempotencyRecordEntity, UUID> {

    Optional<IdempotencyRecordEntity> findByShopSlugAndOperationAndIdempotencyKey(
            String shopSlug, IdempotencyOperation operation, String idempotencyKey);

    /** Mark a claimed key finished and point it at the created resource. */
    @Modifying
    @Transactional
    @Query("update IdempotencyRecordEntity r set r.resourceId = :resourceId "
            + "where r.shopSlug = :shopSlug and r.operation = :operation "
            + "and r.idempotencyKey = :idempotencyKey")
    int complete(@Param("shopSlug") String shopSlug,
                 @Param("operation") IdempotencyOperation operation,
                 @Param("idempotencyKey") String idempotencyKey,
                 @Param("resourceId") UUID resourceId);

    /**
     * Release a claim after a failed request so the client can retry.
     * The createdAt guard stops a stale-claim cleanup from deleting a
     * fresh claim another request inserted in the meantime.
     */
    @Modifying
    @Transactional
    @Query("delete from IdempotencyRecordEntity r "
            + "where r.shopSlug = :shopSlug and r.operation = :operation "
            + "and r.idempotencyKey = :idempotencyKey "
            + "and r.createdAt = :claimedAt")
    int release(@Param("shopSlug") String shopSlug,
                @Param("operation") IdempotencyOperation operation,
                @Param("idempotencyKey") String idempotencyKey,
                @Param("claimedAt") Instant claimedAt);
}
