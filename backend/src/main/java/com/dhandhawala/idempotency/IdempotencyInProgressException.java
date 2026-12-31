package com.dhandhawala.idempotency;

/**
 * Another request with the same key is still running. The retry must
 * wait and send the same key again; it then replays the finished result
 * instead of creating a duplicate.
 */
public class IdempotencyInProgressException extends RuntimeException {

    public IdempotencyInProgressException(IdempotencyOperation operation) {
        super("A request with this Idempotency-Key is already in progress for "
                + operation + ", retry with the same key");
    }
}
