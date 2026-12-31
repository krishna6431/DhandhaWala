package com.dhandhawala.idempotency;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Fingerprint of the request payload a key was first used with.
 *
 * Reusing a key is only a replay when the payload is the same. Each
 * module builds a canonical string from its request (trimmed fields,
 * merged and sorted line items) and hashes it here, so the same logical
 * request fingerprints identically while a changed payload is detected
 * as a conflict instead of silently returning the first result.
 */
public final class RequestFingerprint {

    private RequestFingerprint() {
    }

    public static String sha256(String canonicalRequest) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(
                    digest.digest(canonicalRequest.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is not available", impossible);
        }
    }
}
