package com.dhandhawala.idempotency;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class IdempotencyServiceTest {

    private static final String SHOP = "sharma-kirana-store";
    private static final IdempotencyKey KEY = new IdempotencyKey("order-123");

    private IdempotentResult<UUID> execute(IdempotencyService service,
                                           String fingerprint,
                                           AtomicInteger executions,
                                           UUID resourceId) {
        return service.execute(SHOP, IdempotencyOperation.CREATE_ORDER, KEY,
                fingerprint,
                () -> {
                    executions.incrementAndGet();
                    return resourceId;
                },
                id -> id,
                id -> id);
    }

    @Test
    void retryWithSameKeyAndPayloadReplaysWithoutRunningAgain() {
        IdempotencyService service = new IdempotencyService();
        AtomicInteger executions = new AtomicInteger();
        UUID orderId = UUID.randomUUID();

        IdempotentResult<UUID> first = execute(service, "fp-1", executions, orderId);
        IdempotentResult<UUID> retry = execute(service, "fp-1", executions, orderId);

        assertFalse(first.replayed());
        assertTrue(retry.replayed());
        assertEquals(orderId, retry.value());
        assertEquals(1, executions.get());
    }

    @Test
    void sameKeyWithDifferentPayloadConflicts() {
        IdempotencyService service = new IdempotencyService();
        AtomicInteger executions = new AtomicInteger();
        execute(service, "fp-1", executions, UUID.randomUUID());

        assertThrows(IdempotencyConflictException.class,
                () -> execute(service, "fp-2", executions, UUID.randomUUID()));
        assertEquals(1, executions.get());
    }

    @Test
    void failedRequestReleasesClaimSoRetryCanRun() {
        IdempotencyService service = new IdempotencyService();
        AtomicInteger executions = new AtomicInteger();
        UUID orderId = UUID.randomUUID();

        assertThrows(IllegalStateException.class, () -> service.execute(
                SHOP, IdempotencyOperation.CREATE_ORDER, KEY, "fp-1",
                () -> {
                    executions.incrementAndGet();
                    throw new IllegalStateException("product lookup failed");
                },
                id -> id, id -> id));

        IdempotentResult<UUID> retry = execute(service, "fp-1", executions, orderId);
        assertFalse(retry.replayed());
        assertEquals(2, executions.get());
    }

    @Test
    void concurrentRetryWhileFirstRunsReportsInProgress() {
        IdempotencyService service = new IdempotencyService();
        AtomicInteger executions = new AtomicInteger();

        IdempotentResult<UUID> outer = service.execute(
                SHOP, IdempotencyOperation.CREATE_ORDER, KEY, "fp-1",
                () -> {
                    assertThrows(IdempotencyInProgressException.class,
                            () -> execute(service, "fp-1", executions,
                                    UUID.randomUUID()));
                    return UUID.randomUUID();
                },
                id -> id, id -> id);

        assertFalse(outer.replayed());
        assertEquals(0, executions.get());
    }

    @Test
    void abandonedClaimBecomesReclaimableAfterTtl() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-31T00:00:00Z"));
        IdempotencyService service = new IdempotencyService(clock);
        AtomicInteger executions = new AtomicInteger();
        UUID reclaimedId = UUID.randomUUID();

        service.execute(SHOP, IdempotencyOperation.CREATE_ORDER, KEY, "fp-1",
                () -> {
                    // Simulate a crashed first request: its claim ages
                    // past the TTL, so the retry may claim the key.
                    clock.advance(IdempotencyService.CLAIM_TTL.plusSeconds(1));
                    IdempotentResult<UUID> retry =
                            execute(service, "fp-1", executions, reclaimedId);
                    assertFalse(retry.replayed());
                    assertEquals(reclaimedId, retry.value());
                    return UUID.randomUUID();
                },
                id -> id, id -> id);

        assertEquals(1, executions.get());
    }

    @Test
    void missingKeyRunsEveryTimeAndInvalidKeyIsRejected() {
        IdempotencyService service = new IdempotencyService();
        AtomicInteger executions = new AtomicInteger();

        service.execute(SHOP, IdempotencyOperation.CREATE_ORDER, null, "fp-1",
                () -> {
                    executions.incrementAndGet();
                    return UUID.randomUUID();
                },
                id -> id, id -> id);
        service.execute(SHOP, IdempotencyOperation.CREATE_ORDER, null, "fp-1",
                () -> {
                    executions.incrementAndGet();
                    return UUID.randomUUID();
                },
                id -> id, id -> id);

        assertEquals(2, executions.get());
        assertThrows(IllegalArgumentException.class,
                () -> new IdempotencyKey("has spaces and/slash"));
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        private void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
