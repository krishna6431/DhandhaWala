package com.dhandhawala.auth;

/** No session token, or a token that is unknown or expired. Maps to 401. */
public class AuthenticationRequiredException extends RuntimeException {

    public AuthenticationRequiredException() {
        super("Please log in to continue");
    }
}
