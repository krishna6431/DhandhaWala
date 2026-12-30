package com.dhandhawala.auth;

/**
 * Logged in, but not allowed here: either the token belongs to a
 * different shop than the {slug} in the path, or the role does not
 * hold the permission the endpoint requires. Maps to 403.
 */
public class AccessDeniedException extends RuntimeException {

    public AccessDeniedException(String message) {
        super(message);
    }
}
