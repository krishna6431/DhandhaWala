package com.dhandhawala.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/**
 * The single enforcement point for {@link RequirePermission}.
 *
 * Chain of checks, in order, for every annotated endpoint:
 * 1. Authentication - a Bearer session token that {@link AuthService}
 *    still recognises (401 otherwise). Password, Google and email OTP
 *    all issue that same token, so this never cares how you logged in.
 * 2. Tenant isolation - if the path carries a shop {slug}, it must be
 *    the shop the token was issued for (403 otherwise). Knowing another
 *    shop's slug is worth nothing without its token.
 * 3. Authorisation - the user's role must hold the permission, per the
 *    one policy map in {@link RolePermissions} (403 otherwise).
 *
 * The authenticated user is left on the request so controllers that
 * need it (for example creating staff for your own shop) read it from
 * here instead of parsing the token again.
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    public static final String CURRENT_USER_ATTRIBUTE = "dhandhawala.currentUser";

    private final AuthService authService;

    public AuthInterceptor(AuthService authService) {
        this.authService = authService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                             Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        RequirePermission required = AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getMethod(), RequirePermission.class);
        if (required == null) {
            required = AnnotatedElementUtils.findMergedAnnotation(
                    handlerMethod.getBeanType(), RequirePermission.class);
        }
        if (required == null) {
            return true;
        }
        AuthService.UserAccount user = authService.authenticate(bearerToken(request))
                .orElseThrow(AuthenticationRequiredException::new);
        String slug = pathSlug(request);
        if (slug != null && !slug.equals(user.shopSlug())) {
            throw new AccessDeniedException("This login belongs to a different shop");
        }
        if (!RolePermissions.can(user.role(), required.value())) {
            throw new AccessDeniedException(
                    "Your role (" + user.role() + ") cannot do this. Ask the shop owner.");
        }
        request.setAttribute(CURRENT_USER_ATTRIBUTE, user);
        return true;
    }

    /** The user {@link #preHandle} authenticated, for annotated endpoints. */
    public static AuthService.UserAccount currentUser(HttpServletRequest request) {
        Object user = request.getAttribute(CURRENT_USER_ATTRIBUTE);
        if (user instanceof AuthService.UserAccount account) {
            return account;
        }
        throw new AuthenticationRequiredException();
    }

    public static String bearerToken(HttpServletRequest request) {
        return bearerToken(request.getHeader("Authorization"));
    }

    public static String bearerToken(String authorization) {
        if (authorization != null && authorization.startsWith("Bearer ")) {
            String token = authorization.substring("Bearer ".length()).trim();
            return token.isEmpty() ? null : token;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static String pathSlug(HttpServletRequest request) {
        Object variables = request.getAttribute(
                HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (variables instanceof Map<?, ?> map) {
            String slug = ((Map<String, String>) map).get("slug");
            return slug == null || slug.isBlank() ? null : slug;
        }
        return null;
    }
}
