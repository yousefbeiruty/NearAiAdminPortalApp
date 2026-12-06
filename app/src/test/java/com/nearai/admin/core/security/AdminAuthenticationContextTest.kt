package com.nearai.admin.core.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminAuthenticationContextTest {

    @Test
    fun `platform context accepts only persisted platform administrator scope`() {
        val context = AdminAuthenticationContext(null)

        assertTrue(context.allowsAdminProfile("platform_admin", null))
        assertFalse(context.allowsAdminProfile("platform_admin", "tenant-a"))
        assertFalse(context.allowsAdminProfile("merchant_admin", "tenant-a"))
    }

    @Test
    fun `merchant context accepts only persisted merchant administrator scope`() {
        val context = AdminAuthenticationContext("merchant-a.nearai.test")

        assertTrue(context.allowsAdminProfile("merchant_admin", "tenant-a"))
        assertFalse(context.allowsAdminProfile("merchant_admin", null))
        assertFalse(context.allowsAdminProfile("platform_admin", null))
    }

    @Test
    fun `session marker prevents credentials being restored across auth contexts`() {
        val merchantA = AdminAuthenticationContext("merchant-a.nearai.test")
        val merchantB = AdminAuthenticationContext("merchant-b.nearai.test")
        val platform = AdminAuthenticationContext(null)

        assertTrue(merchantA.matchesSessionMarker(merchantA.sessionMarker))
        assertFalse(merchantB.matchesSessionMarker(merchantA.sessionMarker))
        assertFalse(platform.matchesSessionMarker(merchantA.sessionMarker))
    }

    @Test
    fun `session marker changes when backend environment changes`() {
        val platformDev = AdminAuthenticationContext(null, "http://10.0.2.2:8081/")
        val platformE2e = AdminAuthenticationContext(null, "http://10.0.2.2:8084/")
        val merchantDev = AdminAuthenticationContext(
            "merchant-a.nearai.test",
            "http://10.0.2.2:8081/"
        )
        val merchantE2e = AdminAuthenticationContext(
            "merchant-a.nearai.test",
            "http://10.0.2.2:8084/"
        )

        assertFalse(platformE2e.matchesSessionMarker(platformDev.sessionMarker))
        assertFalse(merchantE2e.matchesSessionMarker(merchantDev.sessionMarker))
    }
}