package com.dhandhawala.idempotency;

import java.util.regex.Pattern;

/**
 * A client-supplied idempotency key, validated once at the edge.
 *
 * Clients generate one key per logical request (a UUID works well) and
 * resend the same key when retrying after a timeout or double-tap. A
 * missing or blank header means the client did not ask for idempotency,
 * so ofNullable returns null and the request runs exactly as before.
 */
public record IdempotencyKey(String value) {

    private static final Pattern ALLOWED =
            Pattern.compile("^[A-Za-z0-9._:\\-]{1,128}$");

    public IdempotencyKey {
        if (value == null || !ALLOWED.matcher(value).matches()) {
            throw new IllegalArgumentException(
                    "Idempotency-Key must be 1-128 characters using letters, "
                            + "digits, dot, underscore, colon or hyphen");
        }
    }

    public static IdempotencyKey ofNullable(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        return new IdempotencyKey(header.trim());
    }
}
