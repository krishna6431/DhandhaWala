package com.dhandhawala.auth;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The single place that maps a role to its permissions.
 *
 * Least privilege: staff bill customers and fulfil orders at the
 * counter, managers also run the catalogue, customers/udhaar and
 * reports, and only the owner can change the shop itself or who works
 * in it. Customer phone numbers and dues stay manager-and-above.
 * Login (authentication) proves who you are; this map answers the
 * separate question of what a logged-in person may do (authorisation),
 * and {@link AuthInterceptor} enforces it per endpoint.
 */
public final class RolePermissions {

    private static final Map<StaffRole, Set<Permission>> BY_ROLE = new EnumMap<>(StaffRole.class);

    static {
        BY_ROLE.put(StaffRole.OWNER, EnumSet.allOf(Permission.class));
        BY_ROLE.put(StaffRole.MANAGER, EnumSet.of(
                Permission.VIEW_PRODUCTS,
                Permission.MANAGE_PRODUCTS,
                Permission.CREATE_BILL,
                Permission.VIEW_ORDERS,
                Permission.MANAGE_ORDERS,
                Permission.VIEW_CUSTOMERS,
                Permission.MANAGE_CUSTOMERS,
                Permission.VIEW_REPORTS));
        BY_ROLE.put(StaffRole.STAFF, EnumSet.of(
                Permission.VIEW_PRODUCTS,
                Permission.CREATE_BILL,
                Permission.VIEW_ORDERS,
                Permission.MANAGE_ORDERS));
    }

    private RolePermissions() {
    }

    public static boolean can(StaffRole role, Permission permission) {
        return BY_ROLE.getOrDefault(role, Set.of()).contains(permission);
    }

    public static Set<Permission> permissionsFor(StaffRole role) {
        return Set.copyOf(BY_ROLE.getOrDefault(role, Set.of()));
    }
}
