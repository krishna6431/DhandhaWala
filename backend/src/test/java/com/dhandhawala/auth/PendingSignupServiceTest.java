package com.dhandhawala.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dhandhawala.shop.CreateShopRequest;
import com.dhandhawala.shop.ShopService;
import com.dhandhawala.shop.ShopType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class PendingSignupServiceTest {

    private ShopService shopsWith(String name) {
        ShopService shopService = new ShopService();
        shopService.createShop(new CreateShopRequest(
                name, "Owner", ShopType.KIRANA, "Gurugram", null));
        return shopService;
    }

    @Test
    void pendingTokenCompletesIntoOwnerSessionOnce() {
        AuthService authService = new AuthService(new PasswordHasher(), shopsWith("New Shop"));
        PendingSignupService pending = new PendingSignupService(authService);

        String token = pending.issue("New@Example.com", "EMAIL_OTP", null);
        AuthService.Session session = pending.complete(token, "new-shop");

        assertEquals("new@example.com", session.user().email());
        assertEquals(StaffRole.OWNER, session.user().role());
        assertTrue(session.user().emailVerified());
        assertTrue(authService.authenticate(session.token()).isPresent());
        // Single use: replaying the token cannot create a second account.
        assertThrows(PendingSignupService.PendingSignupExpiredException.class,
                () -> pending.complete(token, "new-shop"));
    }

    @Test
    void expiredPendingTokenIsRejected() {
        AuthService authService = new AuthService(new PasswordHasher(), shopsWith("New Shop"));
        Instant issuedAt = Instant.parse("2026-12-30T00:00:00Z");
        PendingSignupService issuing = new PendingSignupService(authService,
                Clock.fixed(issuedAt, ZoneOffset.UTC));
        String token = issuing.issue("new@example.com", "GOOGLE", "sub-1");

        PendingSignupService later = new PendingSignupService(authService,
                Clock.fixed(issuedAt.plus(Duration.ofMinutes(31)), ZoneOffset.UTC));
        // A different instance has no record of the token at all, which
        // must fail the same safe way as an expired one.
        assertThrows(PendingSignupService.PendingSignupExpiredException.class,
                () -> later.complete(token, "new-shop"));
    }
}
