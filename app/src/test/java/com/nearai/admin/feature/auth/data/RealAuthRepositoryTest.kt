package com.nearai.admin.feature.auth.data

import com.nearai.admin.core.common.AppError
import com.nearai.admin.core.common.Result
import com.nearai.admin.core.security.AdminAuthenticationContext
import com.nearai.admin.core.security.TokenStorage
import com.nearai.admin.feature.auth.domain.SignInResponse
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RealAuthRepositoryTest {

    private val authApiService = mockk<AuthApiService>()
    private val tokenStorage = mockk<TokenStorage>(relaxed = true)
    private val repository = RealAuthRepository(
        authApiService,
        tokenStorage,
        AdminAuthenticationContext("merchant-a.nearai.test")
    )

    @Test
    fun `user profile decodes authenticated tenant id`() {
        val userInfo = Json.decodeFromString<UserInfoDto>(
            """{"id":"user-1","email":"merchant@nearai.dev","role":"merchant_admin","tenant_id":"tenant-from-profile"}"""
        )

        assertEquals("tenant-from-profile", userInfo.tenantId)
    }

    @Test
    fun `signIn validates merchant role using authenticated profile tenant`() = runTest {
        coEvery { authApiService.login(any()) } returns LoginResponseDto(
            accessToken = "access",
            refreshToken = "refresh"
        )
        coEvery { authApiService.getCurrentUser() } returns UserInfoDto(
            id = "user-1",
            email = "merchant@nearai.dev",
            role = "merchant_admin",
            tenantId = "tenant-from-profile"
        )

        val result = repository.signIn("merchant@nearai.dev", "password")
        assertTrue(result is Result.Success)
        val response = (result as Result.Success).data as SignInResponse.Session

        assertEquals("tenant-from-profile", response.session.tenantId)
        assertTrue(response.session.isAdmin)
        verify { tokenStorage.saveUserTenantId("tenant-from-profile") }
        verify(exactly = 0) { tokenStorage.clearAll() }
    }

    @Test
    fun `signIn rejects platform credentials in merchant context`() = runTest {
        coEvery { authApiService.login(any()) } returns LoginResponseDto(
            accessToken = "access",
            refreshToken = "refresh"
        )
        coEvery { authApiService.getCurrentUser() } returns UserInfoDto(
            id = "user-1",
            email = "platform@nearai.dev",
            role = "platform_admin"
        )

        val result = repository.signIn("platform@nearai.dev", "password")

        assertTrue(result is Result.Error)
        assertEquals(
            AppError.AUTH_CONTEXT_MISMATCH_ERROR_CODE,
            (result as Result.Error).exception.errorCode
        )
        verify { tokenStorage.clearAll() }
        verify(exactly = 0) { tokenStorage.saveUserRole(any()) }
    }

    @Test
    fun `signIn accepts platform credentials only in platform context`() = runTest {
        coEvery { authApiService.login(any()) } returns LoginResponseDto(
            accessToken = "access",
            refreshToken = "refresh"
        )
        coEvery { authApiService.getCurrentUser() } returns UserInfoDto(
            id = "user-1",
            email = "platform@nearai.dev",
            role = "platform_admin"
        )
        val platformRepository = RealAuthRepository(
            authApiService,
            tokenStorage,
            AdminAuthenticationContext(null)
        )

        val result = platformRepository.signIn("platform@nearai.dev", "password")

        assertTrue(result is Result.Success)
        verify { tokenStorage.saveUserRole("platform_admin") }
    }

    @Test
    fun `signIn rejects merchant credentials without configured tenant context`() = runTest {
        coEvery { authApiService.login(any()) } returns LoginResponseDto(
            accessToken = "access",
            refreshToken = "refresh"
        )
        coEvery { authApiService.getCurrentUser() } returns UserInfoDto(
            id = "user-1",
            email = "merchant@nearai.dev",
            role = "merchant_admin",
            tenantId = "tenant-from-profile"
        )
        val platformRepository = RealAuthRepository(
            authApiService,
            tokenStorage,
            AdminAuthenticationContext(null)
        )

        val result = platformRepository.signIn("merchant@nearai.dev", "password")

        assertTrue(result is Result.Error)
        verify { tokenStorage.clearAll() }
        verify(exactly = 0) { tokenStorage.saveUserRole(any()) }
    }

    @Test
    fun `signIn clears credentials for legacy generic admin role`() = runTest {
        coEvery { authApiService.login(any()) } returns LoginResponseDto(
            accessToken = "access",
            refreshToken = "refresh"
        )
        coEvery { authApiService.getCurrentUser() } returns UserInfoDto(
            id = "user-1",
            email = "admin@nearai.dev",
            role = "admin"
        )

        val result = repository.signIn("admin@nearai.dev", "password")
        assertFalse(result is Result.Success)
        verify { tokenStorage.clearAll() }
        verify(exactly = 0) { tokenStorage.saveUserRole(any()) }
    }

    @Test
    fun `refresh rejects platform admin with authenticated tenant scope`() = runTest {
        every { tokenStorage.getRefreshToken() } returns "old-refresh"
        coEvery { authApiService.refreshToken(any()) } returns TokenResponseDto(
            accessToken = "new-access",
            refreshToken = "new-refresh"
        )
        coEvery { authApiService.getCurrentUser() } returns UserInfoDto(
            id = "user-1",
            email = "admin@nearai.dev",
            role = "platform_admin",
            tenantId = "tenant-from-profile"
        )

        val result = repository.refreshToken()

        assertTrue(result is Result.Error)
        verify { tokenStorage.clearAll() }
    }
}
