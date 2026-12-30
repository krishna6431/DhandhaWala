package com.dhandhawala.auth;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * "Continue with Google" using the OAuth 2.0 authorization-code flow.
 *
 * The browser is redirected to Google, Google redirects back with a
 * one-time code, and this service exchanges that code for tokens
 * server-to-server (the client secret never reaches the browser), then
 * reads the verified email from Google's userinfo endpoint. Existing
 * users get a normal DhandhaWala session; brand-new Google users get a
 * short-lived pending token and finish by creating their shop, because
 * every account must belong to a shop.
 *
 * Disabled gracefully until Krishna adds GOOGLE_CLIENT_ID and
 * GOOGLE_CLIENT_SECRET in Render (from Google Cloud Console). The
 * redirect URI registered there must be
 * {APP_BASE_URL}/api/auth/oauth/google/callback
 */
@Service
public class GoogleOAuthService {

    static final Duration STATE_TTL = Duration.ofMinutes(10);

    public static class OAuthNotConfiguredException extends RuntimeException {
        public OAuthNotConfiguredException() {
            super("Google login is not configured yet. Add GOOGLE_CLIENT_ID and "
                    + "GOOGLE_CLIENT_SECRET on the server to enable it.");
        }
    }

    public static class OAuthFailedException extends RuntimeException {
        public OAuthFailedException(String message) {
            super(message);
        }
    }

    public record GoogleIdentity(String sub, String email, boolean emailVerified) {
    }

    private final AuthService authService;
    private final PendingSignupService pendingSignupService;
    private final String clientId;
    private final String clientSecret;
    private final String appBaseUrl;
    private final String frontendUrl;
    private final RestClient restClient;
    private final Map<String, Instant> states = new ConcurrentHashMap<>();
    private final SecureRandom secureRandom = new SecureRandom();
    private final Clock clock;

    @Autowired
    public GoogleOAuthService(AuthService authService,
                              PendingSignupService pendingSignupService,
                              @Value("${GOOGLE_CLIENT_ID:}") String clientId,
                              @Value("${GOOGLE_CLIENT_SECRET:}") String clientSecret,
                              @Value("${APP_BASE_URL:https://dhandhawala-backend.onrender.com}")
                              String appBaseUrl,
                              @Value("${FRONTEND_URL:https://dhandhawala.vercel.app}")
                              String frontendUrl) {
        this(authService, pendingSignupService, clientId, clientSecret, appBaseUrl,
                frontendUrl, RestClient.create(), Clock.systemUTC());
    }

    GoogleOAuthService(AuthService authService, String clientId, String clientSecret,
                       String appBaseUrl, String frontendUrl, RestClient restClient, Clock clock) {
        this(authService, new PendingSignupService(authService, clock), clientId,
                clientSecret, appBaseUrl, frontendUrl, restClient, clock);
    }

    GoogleOAuthService(AuthService authService, PendingSignupService pendingSignupService,
                       String clientId, String clientSecret,
                       String appBaseUrl, String frontendUrl, RestClient restClient, Clock clock) {
        this.authService = authService;
        this.pendingSignupService = pendingSignupService;
        this.clientId = clientId == null ? "" : clientId.trim();
        this.clientSecret = clientSecret == null ? "" : clientSecret.trim();
        this.appBaseUrl = stripTrailingSlash(appBaseUrl);
        this.frontendUrl = stripTrailingSlash(frontendUrl);
        this.restClient = restClient;
        this.clock = clock;
    }

    public boolean isEnabled() {
        return !clientId.isBlank() && !clientSecret.isBlank();
    }

    public String frontendUrl() {
        return frontendUrl;
    }

    public String redirectUri() {
        return appBaseUrl + "/api/auth/oauth/google/callback";
    }

    /** Builds the Google consent URL with a fresh anti-CSRF state value. */
    public String authorizationUrl() {
        if (!isEnabled()) {
            throw new OAuthNotConfiguredException();
        }
        String state = randomToken();
        states.put(state, clock.instant().plus(STATE_TTL));
        return "https://accounts.google.com/o/oauth2/v2/auth"
                + "?client_id=" + encode(clientId)
                + "&redirect_uri=" + encode(redirectUri())
                + "&response_type=code"
                + "&scope=" + encode("openid email profile")
                + "&state=" + encode(state)
                + "&prompt=select_account";
    }

    /**
     * Handles Google's redirect back. Returns either a session for an
     * existing/linked user, or a pending-signup token for a new user who
     * still has to create a shop.
     */
    public CallbackResult handleCallback(String code, String state) {
        if (!isEnabled()) {
            throw new OAuthNotConfiguredException();
        }
        Instant stateExpiry = state == null ? null : states.remove(state);
        if (stateExpiry == null || clock.instant().isAfter(stateExpiry)) {
            throw new OAuthFailedException("Google login expired. Please try again.");
        }
        GoogleIdentity identity = fetchIdentity(code);
        if (!identity.emailVerified()) {
            throw new OAuthFailedException("Your Google email is not verified.");
        }
        Optional<AuthService.UserAccount> existing = authService.findByGoogleSub(identity.sub())
                .or(() -> authService.findByEmail(identity.email()));
        if (existing.isPresent()) {
            AuthService.UserAccount user = existing.get();
            if (user.googleSub() == null) {
                // Same verified email as a password/OTP account: link them
                // so both login methods open the same shop.
                authService.linkGoogle(user.email(), identity.sub());
                user = authService.findByEmail(user.email()).orElse(user);
            }
            return new CallbackResult(authService.createSession(user), null);
        }
        // Same pending-signup hand-off email OTP uses: one flow for
        // every verified-email provider to finish creating the shop.
        String pendingToken = pendingSignupService.issue(
                identity.email(), "GOOGLE", identity.sub());
        return new CallbackResult(null, pendingToken);
    }

    public record CallbackResult(AuthService.Session session, String pendingToken) {
    }

    /** Finishes signup for a new Google user once their shop exists. */
    public AuthService.Session completeSignup(String pendingToken, String shopSlug) {
        try {
            return pendingSignupService.complete(pendingToken, shopSlug);
        } catch (PendingSignupService.PendingSignupExpiredException expired) {
            throw new OAuthFailedException(
                    "Google signup expired. Please sign in with Google again.");
        }
    }

    private GoogleIdentity fetchIdentity(String code) {
        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("code", code);
            form.add("client_id", clientId);
            form.add("client_secret", clientSecret);
            form.add("redirect_uri", redirectUri());
            form.add("grant_type", "authorization_code");
            @SuppressWarnings("unchecked")
            Map<String, Object> tokenResponse = restClient.post()
                    .uri("https://oauth2.googleapis.com/token")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(Map.class);
            Object accessToken = tokenResponse == null ? null : tokenResponse.get("access_token");
            if (accessToken == null) {
                throw new OAuthFailedException("Google login failed. Please try again.");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> userInfo = restClient.get()
                    .uri("https://openidconnect.googleapis.com/v1/userinfo")
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(Map.class);
            if (userInfo == null || userInfo.get("sub") == null || userInfo.get("email") == null) {
                throw new OAuthFailedException("Google login failed. Please try again.");
            }
            boolean verified = Boolean.TRUE.equals(userInfo.get("email_verified"));
            return new GoogleIdentity(String.valueOf(userInfo.get("sub")),
                    String.valueOf(userInfo.get("email")), verified);
        } catch (OAuthFailedException failure) {
            throw failure;
        } catch (RuntimeException failure) {
            throw new OAuthFailedException("Google login failed. Please try again.");
        }
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String stripTrailingSlash(String url) {
        String trimmed = url == null ? "" : url.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
