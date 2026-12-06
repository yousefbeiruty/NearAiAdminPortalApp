package com.nearai.admin.core.security

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for [AdminRoleValidator].
 *
 * Verifies that role authorization matches the authenticated user's tenant scope.
 */
class AdminRoleValidatorTest {

    @Test
    fun `platform_admin is accepted without a tenant`() {
        assertEquals(true, AdminRoleValidator.isAdminRole("platform_admin", null))
    }

    @Test
    fun `platform_admin is rejected when a tenant is present`() {
        assertEquals(false, AdminRoleValidator.isAdminRole("platform_admin", "tenant-123"))
    }

    @Test
    fun `merchant_admin is accepted with a tenant`() {
        assertEquals(true, AdminRoleValidator.isAdminRole("merchant_admin", "tenant-123"))
    }

    @Test
    fun `merchant_admin is rejected when tenant is missing`() {
        assertEquals(false, AdminRoleValidator.isAdminRole("merchant_admin", null))
    }

    @Test
    fun `merchant_admin is rejected when tenant is blank`() {
        assertEquals(false, AdminRoleValidator.isAdminRole("merchant_admin", "   "))
    }

    @Test
    fun `legacy generic admin role is rejected`() {
        assertEquals(false, AdminRoleValidator.isAdminRole("admin", null))
        assertEquals(false, AdminRoleValidator.isAdminRole("admin", "tenant-123"))
    }

    @Test
    fun `customer role is rejected`() {
        assertEquals(false, AdminRoleValidator.isAdminRole("customer", "tenant-123"))
    }

    @Test
    fun `unknown roles are rejected`() {
        assertEquals(false, AdminRoleValidator.isAdminRole("super_admin", null))
        assertEquals(false, AdminRoleValidator.isAdminRole("administrator", null))
    }

    @Test
    fun `null and blank roles are rejected`() {
        assertEquals(false, AdminRoleValidator.isAdminRole(null, null))
        assertEquals(false, AdminRoleValidator.isAdminRole("", null))
        assertEquals(false, AdminRoleValidator.isAdminRole("   ", null))
    }

    @Test
    fun `role matching is case sensitive`() {
        assertEquals(false, AdminRoleValidator.isAdminRole("Platform_Admin", null))
        assertEquals(false, AdminRoleValidator.isAdminRole("ADMIN", null))
    }

    @Test
    fun `malformed role values are rejected`() {
        assertEquals(false, AdminRoleValidator.isAdminRole("not_an_admin", null))
        assertEquals(false, AdminRoleValidator.isAdminRole("admin_user", "tenant-123"))
    }
}
