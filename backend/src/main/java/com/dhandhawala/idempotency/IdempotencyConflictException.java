package com.dhandhawala.idempotency;

/**
 * The key was already used with a different request payload. Returning
 * the first result would lie to the client, and running the new payload
 * would break the key's promise, so this is a 409 the client must fix
 * by generating a fresh key for the new request.
 */
public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException(IdempotencyOperation operation) {
        super("Idempotency-Key was already used for " + operation
                + " with a different request");
    }
}
