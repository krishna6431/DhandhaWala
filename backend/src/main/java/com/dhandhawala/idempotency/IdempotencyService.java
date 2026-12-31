package com.dhandhawala.idempotency;

import com.dhandhawala.persistence.IdempotencyRecordEntity;
import com.dhandhawala.persistence.IdempotencyRecordRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Claim-first idempotency, shared by every endpoint that adopts it.
 *
 * A double-tap or a retry after a network timeout resends the same
 * Idempotency-Key. The first request claims the key, scoped to
 * (shop, operation, key), runs, and records the id of what it created.
 * A retry with the same key and the same payload fingerprint replays
 * that stored result instead of creating a duplicate. The same key
 * with a different payload is a 409 conflict, and a retry that arrives
 * while the first request is still running is a 409 in-progress the
 * client retries with the same key.
 *
 * The database unique constraint is the race guard when PostgreSQL is
 * configured; the in-memory map mirrors the same rules when it is not.
 * A failed request releases its claim so a genuine retry can run. A
 * claim abandoned by a crashed process becomes reclaimable after
 * CLAIM_TTL instead of blocking the key forever.
 */
@Service
public class IdempotencyService {

    static final Duration CLAIM_TTL = Duration.ofMinutes(2);

    private final IdempotencyRecordRepository repository;
    private final Clock clock;
    private final Map<String, Claim> claims = new ConcurrentHashMap<>();

    private record Claim(String fingerprint, UUID resourceId, Instant claimedAt) {

        boolean completed() {
            return resourceId != null;
        }
    }

    @Autowired
    public IdempotencyService(
            ObjectProvider<IdempotencyRecordRepository> repository) {
        this(repository.getIfAvailable(), Clock.systemUTC());
    }

    /** In-memory constructor for unit tests. */
    public IdempotencyService() {
        this(null, Clock.systemUTC());
    }

    IdempotencyService(Clock clock) {
        this(null, clock);
    }

    private IdempotencyService(IdempotencyRecordRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * Run action at most once per key. A null key keeps the old
     * behaviour: the action simply runs. loader rebuilds the stored
     * result for a replay from the recorded resource id.
     */
    public <T> IdempotentResult<T> execute(String shopSlug,
                                           IdempotencyOperation operation,
                                           IdempotencyKey key,
                                           String fingerprint,
                                           Supplier<T> action,
                                           Function<T, UUID> resourceId,
                                           Function<UUID, T> loader) {
        if (key == null) {
            return new IdempotentResult<>(action.get(), false);
        }
        ClaimAttempt attempt = claim(shopSlug, operation, key, fingerprint);
        if (attempt.replayResourceId() != null) {
            return new IdempotentResult<>(
                    loader.apply(attempt.replayResourceId()), true);
        }
        T value;
        try {
            value = action.get();
        } catch (RuntimeException failure) {
            // Nothing was created, so the key is free for a real retry.
            release(shopSlug, operation, key, attempt.claimedAt());
            throw failure;
        }
        // If recording completion itself fails, the claim stays in
        // place: a retry sees in-progress instead of duplicating work
        // that already succeeded.
        complete(shopSlug, operation, key, resourceId.apply(value));
        return new IdempotentResult<>(value, false);
    }

    /** Exactly one field is set: this request claimed, or it replays. */
    private record ClaimAttempt(Instant claimedAt, UUID replayResourceId) {
    }

    /**
     * Claim the key, or decide the replay: a completed claim with the
     * same fingerprint replays, a different fingerprint conflicts, and
     * a live claim reports in-progress. The claim time is kept so a
     * later release only removes this request's own claim.
     */
    private ClaimAttempt claim(String shopSlug, IdempotencyOperation operation,
                               IdempotencyKey key, String fingerprint) {
        for (int attempt = 0; attempt < 2; attempt++) {
            Instant now = clock.instant();
            Claim existing = tryClaim(shopSlug, operation, key, fingerprint, now);
            if (existing == null) {
                return new ClaimAttempt(now, null);
            }
            if (!existing.fingerprint().equals(fingerprint)) {
                throw new IdempotencyConflictException(operation);
            }
            if (existing.completed()) {
                return new ClaimAttempt(null, existing.resourceId());
            }
            if (existing.claimedAt().plus(CLAIM_TTL).isAfter(now)) {
                throw new IdempotencyInProgressException(operation);
            }
            // Abandoned claim from a crashed request: release exactly
            // that claim and loop to claim the key afresh.
            release(shopSlug, operation, key, existing.claimedAt());
        }
        throw new IdempotencyInProgressException(operation);
    }

    /** Insert the claim; returns the existing claim when the key is taken. */
    private Claim tryClaim(String shopSlug, IdempotencyOperation operation,
                           IdempotencyKey key, String fingerprint, Instant now) {
        if (repository != null) {
            try {
                repository.saveAndFlush(IdempotencyRecordEntity.claim(
                        shopSlug, operation, key.value(), fingerprint, now));
                return null;
            } catch (DataIntegrityViolationException taken) {
                return repository
                        .findByShopSlugAndOperationAndIdempotencyKey(
                                shopSlug, operation, key.value())
                        .map(entity -> new Claim(entity.getRequestFingerprint(),
                                entity.getResourceId(), entity.getCreatedAt()))
                        .orElseThrow(() -> taken);
            }
        }
        synchronized (claims) {
            String scope = scope(shopSlug, operation, key);
            Claim existing = claims.get(scope);
            if (existing != null) {
                return existing;
            }
            claims.put(scope, new Claim(fingerprint, null, now));
            return null;
        }
    }

    private void complete(String shopSlug, IdempotencyOperation operation,
                          IdempotencyKey key, UUID resourceId) {
        if (repository != null) {
            repository.complete(shopSlug, operation, key.value(), resourceId);
            return;
        }
        synchronized (claims) {
            claims.computeIfPresent(scope(shopSlug, operation, key),
                    (scope, claim) -> new Claim(
                            claim.fingerprint(), resourceId, claim.claimedAt()));
        }
    }

    private void release(String shopSlug, IdempotencyOperation operation,
                         IdempotencyKey key, Instant claimedAt) {
        if (repository != null) {
            repository.release(shopSlug, operation, key.value(), claimedAt);
            return;
        }
        synchronized (claims) {
            String scope = scope(shopSlug, operation, key);
            Claim existing = claims.get(scope);
            if (existing != null && existing.claimedAt().equals(claimedAt)) {
                claims.remove(scope);
            }
        }
    }

    private String scope(String shopSlug, IdempotencyOperation operation,
                         IdempotencyKey key) {
        return shopSlug + "|" + operation + "|" + key.value();
    }

}
