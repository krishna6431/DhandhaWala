package com.dhandhawala.idempotency;

/**
 * Operations a client may safely retry with an Idempotency-Key header.
 *
 * The operation is part of the key scope, so the same client key used for
 * an order and later for a bill can never collide. Adding idempotency to
 * a new endpoint is one new constant here plus one execute(...) call in
 * that module's service - the claim, replay and conflict rules stay in
 * IdempotencyService instead of being copied per endpoint.
 */
public enum IdempotencyOperation {
    CREATE_ORDER,
    CREATE_BILL,
    RECORD_DUE_PAYMENT
}
