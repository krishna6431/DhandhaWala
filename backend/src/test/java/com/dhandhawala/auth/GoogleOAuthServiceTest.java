package com.dhandhawala.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dhandhawala.shop.ShopService;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class GoogleOAuthServiceTest {

    private GoogleOAuthService service(String clientId, String clientSecret) {
        AuthService authService = new AuthService(new PasswordHasher(), new ShopService());
        return new GoogleOAuthService(authService, clientId, clientSecret,
                "https://dhandhawala-backend.onrender.com/",
                "https://dhandhawala.vercel.app/",
                RestClient.create(), Clock.systemUTC());
    }

    @Test
    void disabledWithoutClientCredentials() {
        GoogleOAuthService disabled = service("", "");
        assertFalse(disabled.isEnabled());
        assertThrows(GoogleOAuthService.OAuthNotConfiguredException.class,
                disabled::authorizationUrl);
    }

    @Test
    void authorizationUrlCarriesClientRedirectScopeAndState() {
        GoogleOAuthService enabled = service("client-123", "secret-456");
        assertTrue(enabled.isEnabled());
        assertEquals(
                "https://dhandhawala-backend.onrender.com/api/auth/oauth/google/callback",
                enabled.redirectUri());
        String url = enabled.authorizationUrl();
        assertTrue(url.startsWith("https://accounts.google.com/o/oauth2/v2/auth?"));
        assertTrue(url.contains("client_id=client-123"));
        assertTrue(url.contains("response_type=code"));
        assertTrue(url.contains("state="));
        assertFalse(url.contains("secret-456"));
    }

    @Test
    void callbackRejectsUnknownState() {
        GoogleOAuthService enabled = service("client-123", "secret-456");
        assertThrows(GoogleOAuthService.OAuthFailedException.class,
                () -> enabled.handleCallback("any-code", "never-issued-state"));
    }
}
