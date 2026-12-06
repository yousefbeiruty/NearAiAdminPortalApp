package com.nearai.admin.core.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Securely stores and retrieves session tokens using Android Keystore-backed
 * EncryptedSharedPreferences. Tokens are encrypted at rest and never stored
 * in plaintext.
 */
@Singleton
class TokenStorage private constructor(
    private val authenticationContext: AdminAuthenticationContext,
    private val preferencesFactory: () -> SharedPreferences
) {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        authenticationContext: AdminAuthenticationContext
    ) : this(authenticationContext, { createEncryptedSharedPreferences(context) })

    internal constructor(
        authenticationContext: AdminAuthenticationContext,
        preferences: SharedPreferences
    ) : this(authenticationContext, { preferences })

    private val prefs by lazy(preferencesFactory)

    private fun authenticatedPreferences(): SharedPreferences {
        val preferences = prefs
        if (!authenticationContext.matchesSessionMarker(preferences.getString(KEY_AUTH_CONTEXT, null))) {
            check(
                preferences.edit()
                    .clear()
                    .putString(KEY_AUTH_CONTEXT, authenticationContext.sessionMarker)
                    .commit()
            ) { "Unable to bind stored credentials to the configured Admin authentication context." }
        }

        return preferences
    }

    companion object {
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_USER_ROLE = "user_role"
        private const val KEY_USER_TENANT_ID = "user_tenant_id"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_AUTH_CONTEXT = "auth_context"
    }

    fun getAccessToken(): String? = authenticatedPreferences().getString(KEY_ACCESS_TOKEN, null)

    fun saveAccessToken(token: String) {
        // Use commit() for synchronous persistence during token refresh.
        // apply() is async and can cause race conditions where another request
        // reads a partially-written token during the refresh window.
        authenticatedPreferences().edit().putString(KEY_ACCESS_TOKEN, token).commit()
    }

    fun getRefreshToken(): String? = authenticatedPreferences().getString(KEY_REFRESH_TOKEN, null)

    fun saveRefreshToken(token: String) {
        // Use commit() for synchronous persistence during token refresh.
        // apply() is async and can cause race conditions where another request
        // reads a partially-written token during the refresh window.
        authenticatedPreferences().edit().putString(KEY_REFRESH_TOKEN, token).commit()
    }

    fun getUserRole(): String? = authenticatedPreferences().getString(KEY_USER_ROLE, null)

    fun saveUserRole(role: String) {
        authenticatedPreferences().edit()
            .putString(KEY_USER_ROLE, role)
            .putString(KEY_AUTH_CONTEXT, authenticationContext.sessionMarker)
            .apply()
    }

    fun getUserTenantId(): String? = authenticatedPreferences().getString(KEY_USER_TENANT_ID, null)

    fun saveUserTenantId(tenantId: String?) {
        authenticatedPreferences().edit().apply {
            if (tenantId == null) {
                remove(KEY_USER_TENANT_ID)
            } else {
                putString(KEY_USER_TENANT_ID, tenantId)
            }
        }.apply()
    }

    fun getUserEmail(): String? = authenticatedPreferences().getString(KEY_USER_EMAIL, null)

    fun saveUserEmail(email: String) {
        authenticatedPreferences().edit().putString(KEY_USER_EMAIL, email).apply()
    }

    fun clearAll() {
        authenticatedPreferences().edit()
            .clear()
            .putString(KEY_AUTH_CONTEXT, authenticationContext.sessionMarker)
            .apply()
    }

    fun hasValidSession(): Boolean = !getAccessToken().isNullOrBlank()

    /**
     * Returns true if the stored session has an authorized role and tenant scope.
     */
    fun hasValidAdminSession(): Boolean {
        val role = getUserRole() ?: return false
        val tenantId = getUserTenantId()
        return !getAccessToken().isNullOrBlank() &&
            authenticationContext.matchesSessionMarker(authenticatedPreferences().getString(KEY_AUTH_CONTEXT, null)) &&
            authenticationContext.allowsAdminProfile(role, tenantId)
    }
}

private fun createEncryptedSharedPreferences(context: Context): SharedPreferences {
    return try {
        buildEncryptedSharedPreferences(context)
    } catch (_: Exception) {
        context.deleteSharedPreferences("nearai_auth_prefs")
        buildEncryptedSharedPreferences(context)
    }
}

private fun buildEncryptedSharedPreferences(context: Context): SharedPreferences {
    val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()
    return EncryptedSharedPreferences.create(
        context,
        "nearai_auth_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )
}
