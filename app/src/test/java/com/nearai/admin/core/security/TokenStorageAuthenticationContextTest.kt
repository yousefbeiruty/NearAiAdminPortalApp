package com.nearai.admin.core.security

import android.content.SharedPreferences
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TokenStorageAuthenticationContextTest {

    private val preferences = mockk<SharedPreferences>()
    private val editor = mockk<SharedPreferences.Editor>()
    private val values = mutableMapOf<String, String>()

    @Before
    fun setUp() {
        every { preferences.getString(any(), any()) } answers {
            values[firstArg<String>()] ?: secondArg<String?>()
        }
        every { preferences.edit() } returns editor
        every { editor.clear() } answers {
            values.clear()
            editor
        }
        every { editor.putString(any(), any()) } answers {
            val key = firstArg<String>()
            val value = secondArg<String?>()
            if (value == null) values.remove(key) else values[key] = value
            editor
        }
        every { editor.remove(any()) } answers {
            values.remove(firstArg<String>())
            editor
        }
        every { editor.commit() } returns true
        every { editor.apply() } just runs
    }

    @Test
    fun `changing auth context clears persisted credentials and tenant state`() {
        val merchantAStorage = TokenStorage(
            AdminAuthenticationContext("merchant-a.nearai.test", "http://10.0.2.2:8084"),
            preferences
        )
        merchantAStorage.saveAccessToken("merchant-a-access")
        merchantAStorage.saveRefreshToken("merchant-a-refresh")
        merchantAStorage.saveUserRole("merchant_admin")
        merchantAStorage.saveUserTenantId("tenant-a")
        merchantAStorage.saveUserEmail("merchant-a@example.test")

        assertTrue(merchantAStorage.hasValidAdminSession())

        val merchantBStorage = TokenStorage(
            AdminAuthenticationContext("merchant-b.nearai.test", "http://10.0.2.2:8084"),
            preferences
        )

        assertNull(merchantBStorage.getAccessToken())
        assertNull(merchantBStorage.getRefreshToken())
        assertNull(merchantBStorage.getUserRole())
        assertNull(merchantBStorage.getUserTenantId())
        assertNull(merchantBStorage.getUserEmail())
        assertFalse(merchantBStorage.hasValidAdminSession())

        merchantBStorage.saveAccessToken("merchant-b-access")
        merchantBStorage.saveRefreshToken("merchant-b-refresh")
        merchantBStorage.saveUserRole("merchant_admin")
        merchantBStorage.saveUserTenantId("tenant-b")
        assertTrue(merchantBStorage.hasValidAdminSession())

        val platformStorage = TokenStorage(
            AdminAuthenticationContext(null, "http://10.0.2.2:8084"),
            preferences
        )

        assertNull(platformStorage.getAccessToken())
        assertNull(platformStorage.getRefreshToken())
        assertNull(platformStorage.getUserRole())
        assertNull(platformStorage.getUserTenantId())
        assertNull(platformStorage.getUserEmail())
        assertFalse(platformStorage.hasValidAdminSession())

        platformStorage.saveAccessToken("platform-access")
        platformStorage.saveRefreshToken("platform-refresh")
        platformStorage.saveUserRole("platform_admin")
        assertTrue(platformStorage.hasValidAdminSession())

        val differentPlatformOriginStorage = TokenStorage(
            AdminAuthenticationContext(null, "https://api.nearai.example"),
            preferences
        )

        assertNull(differentPlatformOriginStorage.getAccessToken())
        assertNull(differentPlatformOriginStorage.getRefreshToken())
        assertNull(differentPlatformOriginStorage.getUserRole())
        assertFalse(differentPlatformOriginStorage.hasValidAdminSession())
    }
}