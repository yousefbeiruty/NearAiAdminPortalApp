package com.nearai.admin.core.security

class AdminAuthenticationContext(
    merchantAuthority: String?,
    platformBaseUrl: String? = null
) {

    private val configuredMerchantAuthority = merchantAuthority
        ?.takeIf { it.isNotBlank() }
        ?.trim()

    private val authenticationScope = configuredMerchantAuthority
        ?.let { "merchant:$it" }
        ?: "platform"

    val sessionMarker: String = platformBaseUrl
        ?.takeIf { it.isNotBlank() }
        ?.let { "$authenticationScope|${it.trimEnd('/')}" }
        ?: authenticationScope

    private val isMerchantContext = configuredMerchantAuthority != null

    fun allowsAdminProfile(role: String, tenantId: String?): Boolean {
        return AdminRoleValidator.isAdminRole(role, tenantId) &&
            if (isMerchantContext) {
                role == "merchant_admin"
            } else {
                role == "platform_admin"
            }
    }

    fun matchesSessionMarker(savedMarker: String?): Boolean {
        return savedMarker == sessionMarker
    }
}