package com.dhandhawala.auth;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declarative authorisation for one endpoint (or a whole controller).
 *
 * The rule lives on the endpoint itself, next to the code it protects,
 * and {@link AuthInterceptor} enforces it in exactly one place: a valid
 * session token, the token's shop matching the {slug} in the path
 * (tenant isolation), and the role holding this permission. Endpoints
 * without this annotation are public on purpose - health, login,
 * shop creation and the public shop profile - so adding a protected
 * endpoint is one annotation, never a copied token check.
 */
@Documented
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePermission {

    Permission value();
}
