package com.dhandhawala.auth;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Finishing signup for a verified email that has no shop yet.
 *
 * Google OAuth and email OTP both prove "this person owns this email"
 * before a shop exists. Instead of each provider inventing its own
 * half-finished-signup state, both hand the verified identity to this
 * one service, which issues a short-lived pending token; onboarding
 * creates the shop and exchanges the token for the owner account plus
 * a normal session. A new login provider is then: prove the email,
 * call {@link #issue}, done - no new signup flow.
 *
 * Pending tokens live in memory for 30 minutes. That fits the single
 * backend instance today; if the backend ever runs multiple instances,
 * move this map behind the same hashed-token table pattern sessions
 * already use, without changing any caller.
 */
@Service
public class PendingSignupService {

    static final Duration PENDING_TTL = Duration.ofMinutes(30);

    public record PendingSignup(String email, String provider, String googleSub,
                                Instant expiresAt) {
    }

    public static class PendingSignupExpiredException extends RuntimeException {
        public PendingSignupExpiredException() {
            super("Signup expired. Please sign in again to continue.");
        }
    }

    private final AuthService authService;
    private final Clock clock;
    private final Map<String, PendingSignup> pendingByToken = new ConcurrentHashMap<>();
    private final SecureRandom secureRandom = new SecureRandom();

    @Autowired
    public PendingSignupService(AuthService authService) {
        this(authService, Clock.systemUTC());
    }

    PendingSignupService(AuthService authService, Clock clock) {
        this.authService = authService;
        this.clock = clock;
    }

    /** Parks a verified identity until its shop exists. Returns the token. */
    public String issue(String email, String provider, String googleSub) {
        String token = randomToken();
        pendingByToken.put(token, new PendingSignup(
                email.trim().toLowerCase(Locale.ROOT), provider, googleSub,
                clock.instant().plus(PENDING_TTL)));
        return token;
    }

    /**
     * Exchanges a pending token plus the freshly created shop for the
     * owner account and a session. The token is single-use: it is
     * removed even when it has expired or the shop already has an
     * account, so it can never be replayed into a second shop.
     */
    public AuthService.Session complete(String pendingToken, String shopSlug) {
        PendingSignup pending = pendingToken == null
                ? null : pendingByToken.remove(pendingToken);
        if (pending == null || clock.instant().isAfter(pending.expiresAt())) {
            throw new PendingSignupExpiredException();
        }
        AuthService.UserAccount user = authService.registerExternal(
                pending.email(), shopSlug, StaffRole.OWNER,
                pending.provider(), pending.googleSub());
        return authService.createSession(user);
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
