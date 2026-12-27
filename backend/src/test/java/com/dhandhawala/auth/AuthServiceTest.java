package com.dhandhawala.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dhandhawala.shop.CreateShopRequest;
import com.dhandhawala.shop.ShopNotFoundException;
import com.dhandhawala.shop.ShopService;
import com.dhandhawala.shop.ShopType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthServiceTest {

    private final ShopService shopService = new ShopService();
    private final AuthService authService = new AuthService(new PasswordHasher(), shopService);

    @BeforeEach
    void createShops() {
        shopService.createShop(new CreateShopRequest(
                "Sharma Kirana", "Sharma", ShopType.KIRANA, "Gurugram", null));
        shopService.createShop(new CreateShopRequest(
                "Other Shop", "Other", ShopType.GENERAL, "Delhi", null));
    }

    @Test
    void registerThenLoginReturnsWorkingSession() {
        authService.register("Owner@Shop.in", "correct horse", "sharma-kirana", StaffRole.OWNER);

        AuthService.Session session = authService.login("owner@shop.in", "correct horse");

        assertTrue(authService.authenticate(session.token()).isPresent());
        assertEquals(StaffRole.OWNER, session.user().role());
        // The stored value is a hash, never the plain password.
        assertNotEquals("correct horse", session.user().passwordHash().value());
    }

    @Test
    void wrongPasswordAndUnknownEmailFailTheSameWay() {
        authService.register("owner@shop.in", "correct horse", "sharma-kirana", StaffRole.OWNER);

        assertThrows(AuthService.InvalidCredentialsException.class,
                () -> authService.login("owner@shop.in", "wrong password"));
        assertThrows(AuthService.InvalidCredentialsException.class,
                () -> authService.login("nobody@shop.in", "correct horse"));
    }

    @Test
    void duplicateEmailIsRejectedCaseInsensitively() {
        authService.register("owner@shop.in", "correct horse", "sharma-kirana", StaffRole.OWNER);

        assertThrows(AuthService.DuplicateEmailException.class,
                () -> authService.register("OWNER@shop.in", "another password", "other-shop", StaffRole.STAFF));
    }

    @Test
    void registerForUnknownShopIsRejected() {
        assertThrows(ShopNotFoundException.class,
                () -> authService.register("owner@shop.in", "correct horse", "no-such-shop", StaffRole.OWNER));
    }

    @Test
    void unknownTokenDoesNotAuthenticate() {
        assertTrue(authService.authenticate("not-a-real-token").isEmpty());
        assertTrue(authService.authenticate(null).isEmpty());
    }
}
