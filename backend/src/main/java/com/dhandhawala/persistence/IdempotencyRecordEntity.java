package com.dhandhawala.persistence;

import com.dhandhawala.idempotency.IdempotencyOperation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

/**
 * One claimed idempotency key. The composite unique constraint
 * (shop_slug, operation, idempotency_key) is the real race guard: two
 * concurrent retries both try to claim, exactly one insert wins, and
 * the loser replays or conflicts from the winner's row. resource_id is
 * null while the first request is still running and is filled in when
 * it finishes, which is how a replay knows what to return.
 */
@Entity
@Table(name = "idempotency_records",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_idempotency_shop_operation_key",
                columnNames = {"shop_slug", "operation", "idempotency_key"}))
public class IdempotencyRecordEntity {

    @Id
    private UUID id;

    @Column(name = "shop_slug", nullable = false)
    private String shopSlug;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private IdempotencyOperation operation;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "request_fingerprint", nullable = false, length = 64)
    private String requestFingerprint;

    @Column(name = "resource_id")
    private UUID resourceId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected IdempotencyRecordEntity() {
    }

    public static IdempotencyRecordEntity claim(String shopSlug,
                                                IdempotencyOperation operation,
                                                String idempotencyKey,
                                                String requestFingerprint,
                                                Instant now) {
        IdempotencyRecordEntity entity = new IdempotencyRecordEntity();
        entity.id = UUID.randomUUID();
        entity.shopSlug = shopSlug;
        entity.operation = operation;
        entity.idempotencyKey = idempotencyKey;
        entity.requestFingerprint = requestFingerprint;
        entity.resourceId = null;
        entity.createdAt = now;
        return entity;
    }

    public String getRequestFingerprint() {
        return requestFingerprint;
    }

    public UUID getResourceId() {
        return resourceId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
