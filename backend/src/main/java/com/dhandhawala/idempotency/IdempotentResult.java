package com.dhandhawala.idempotency;

/**
 * Outcome of an idempotent operation. replayed is true when the value is
 * the stored result of the first request with this key, so controllers
 * can answer 200 with an Idempotency-Replayed header instead of claiming
 * a fresh 201 creation.
 */
public record IdempotentResult<T>(T value, boolean replayed) {
}
