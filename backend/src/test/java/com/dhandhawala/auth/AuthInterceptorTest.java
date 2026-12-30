package com.dhandhawala.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dhandhawala.shop.CreateShopRequest;
import com.dhandhawala.shop.ShopService;
import com.dhandhawala.shop.ShopType;
import java.lang.reflect.Method;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;

class AuthInterceptorTest {

    /** Stand-in endpoints carrying the real annotations. */
    static class Endpoints {
        @RequirePermission(Permission.MANAGE_PRODUCTS)
        public void manageProducts() {
        }

        @RequirePermission(Permission.CREATE_BILL)
        public void createBill() {
        }

        public void publicRoute() {
        }
    }

    private AuthService authService;
    private AuthInterceptor interceptor;
    private String ownerToken;
    private String staffToken;

    @BeforeEach
    void setUp() {
        ShopService shopService = new ShopService();
        shopService.createShop(new CreateShopRequest(
                "Sharma Kirana", "Sharma", ShopType.KIRANA, "Gurugram", null));
        authService = new AuthService(new PasswordHasher(), shopService);
        authService.register("owner@shop.in", "correct horse", "sharma-kirana", StaffRole.OWNER);
        authService.createStaff("staff@shop.in", "correct horse", "sharma-kirana", StaffRole.STAFF);
        ownerToken = authService.login("owner@shop.in", "correct horse").token();
        staffToken = authService.login("staff@shop.in", "correct horse").token();
        interceptor = new AuthInterceptor(authService);
    }

    private HandlerMethod handler(String method) throws Exception {
        Method endpoint = Endpoints.class.getMethod(method);
        return new HandlerMethod(new Endpoints(), endpoint);
    }

    private MockHttpServletRequest request(String token, String slug) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (token != null) {
            request.addHeader("Authorization", "Bearer " + token);
        }
        if (slug != null) {
            request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE,
                    Map.of("slug", slug));
        }
        return request;
    }

    @Test
    void publicRouteNeedsNoToken() throws Exception {
        assertTrue(interceptor.preHandle(request(null, null),
                new MockHttpServletResponse(), handler("publicRoute")));
    }

    @Test
    void missingOrUnknownTokenIs401() throws Exception {
        assertThrows(AuthenticationRequiredException.class, () -> interceptor.preHandle(
                request(null, "sharma-kirana"), new MockHttpServletResponse(),
                handler("manageProducts")));
        assertThrows(AuthenticationRequiredException.class, () -> interceptor.preHandle(
                request("not-a-token", "sharma-kirana"), new MockHttpServletResponse(),
                handler("manageProducts")));
    }

    @Test
    void tokenForAnotherShopIs403() throws Exception {
        assertThrows(AccessDeniedException.class, () -> interceptor.preHandle(
                request(ownerToken, "someone-elses-shop"), new MockHttpServletResponse(),
                handler("manageProducts")));
    }

    @Test
    void roleWithoutPermissionIs403ButAllowedRolePasses() throws Exception {
        assertThrows(AccessDeniedException.class, () -> interceptor.preHandle(
                request(staffToken, "sharma-kirana"), new MockHttpServletResponse(),
                handler("manageProducts")));

        MockHttpServletRequest staffBilling = request(staffToken, "sharma-kirana");
        assertTrue(interceptor.preHandle(staffBilling,
                new MockHttpServletResponse(), handler("createBill")));
        assertEquals("staff@shop.in",
                AuthInterceptor.currentUser(staffBilling).email());

        assertTrue(interceptor.preHandle(request(ownerToken, "sharma-kirana"),
                new MockHttpServletResponse(), handler("manageProducts")));
    }
}
