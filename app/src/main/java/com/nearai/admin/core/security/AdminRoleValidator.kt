package com.nearai.admin.core.security

/**
 * Canonical role validation for the Admin application.
 *
 * The backend UserRole enum defines four roles:
 * - `customer` — storefront user
 * - `admin` — legacy generic administrator (rejected)
 * - `merchant_admin` — tenant-level merchant admin
 * - `platform_admin` — global platform operator
 *
 * This Admin application accepts platform and tenant administrators only when
 * the role matches the authenticated user's tenant scope.
 *
 * The backend remains the security authority. These client-side checks
 * are a convenience layer that prevents non-admin users from proceeding
 * past the login screen. They do not substitute for server authorization.
 */
object AdminRoleValidator {

    /**
     * Returns true when the role and tenant scope identify an authorized admin user.
     *
     * Accepted roles:
     * - `"platform_admin"` — global platform operator with no tenant
     * - `"merchant_admin"` — tenant administrator with a tenant ID
     *
     * Rejected roles:
     * - `"admin"` — legacy generic admin role
     * - `"customer"` — storefront user
     * - Any unknown, null, blank, or malformed role string
     */
    fun isAdminRole(role: String?, tenantId: String?): Boolean {
        if (role.isNullOrBlank()) return false
        return when (role) {
            "platform_admin" -> tenantId == null
            "merchant_admin" -> !tenantId.isNullOrBlank()
            else -> false
        }
    }
}
