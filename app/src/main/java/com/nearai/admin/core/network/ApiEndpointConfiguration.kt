package com.nearai.admin.core.network

import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.Locale

private const val MERCHANT_DOMAIN_SUFFIX = "nearai.test"

internal object ApiEndpointConfiguration {

    private val validDnsLabel = Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")

    fun resolveApiBaseUrl(platformBaseUrl: String, merchantAuthority: String?): HttpUrl {
        val platformUrl = platformBaseUrl.toHttpUrl()
        val authority = merchantAuthority?.takeIf { it.isNotBlank() } ?: return platformUrl

        requireApprovedMerchantAuthority(authority)
        requireApprovedPlatformUrl(platformUrl)
        return platformUrl.newBuilder().host(authority).build()
    }

    fun createDns(
        platformBaseUrl: String,
        merchantAuthority: String?,
        enableMerchantRouting: Boolean
    ): Dns {
        if (!enableMerchantRouting) return Dns.SYSTEM

        val authority = merchantAuthority?.takeIf { it.isNotBlank() } ?: return Dns.SYSTEM
        requireApprovedMerchantAuthority(authority)

        val platformUrl = platformBaseUrl.toHttpUrl()
        requireApprovedPlatformUrl(platformUrl)

        return MerchantAuthorityDns(
            selectedAuthority = authority,
            emulatorRoute = parseIpv4Address(platformUrl.host)
        )
    }

    private fun requireApprovedMerchantAuthority(authority: String) {
        val labels = authority.split('.')
        require(
            authority.length <= 253 &&
                labels.size >= 3 &&
                labels.takeLast(2) == listOf("nearai", "test") &&
                labels.dropLast(2).all { validDnsLabel.matches(it) }
        ) {
            "Merchant storefront authority must be a DNS hostname under *.nearai.test"
        }
    }

    private fun requireApprovedPlatformUrl(platformUrl: HttpUrl) {
        require(
            platformUrl.scheme == "http" &&
                platformUrl.host == "10.0.2.2" &&
                platformUrl.port in setOf(8081, 8084)
        ) {
            "Merchant context is only supported for the dev and e2e emulator API URLs"
        }
    }

    private fun parseIpv4Address(address: String): InetAddress {
        val octets = address.split('.')
        require(octets.size == 4) { "Expected an IPv4 emulator route" }

        val bytes = ByteArray(4)
        octets.forEachIndexed { index, text ->
            val octet = text.toIntOrNull()
            require(octet != null && octet in 0..255) { "Expected an IPv4 emulator route" }
            bytes[index] = octet.toByte()
        }
        return InetAddress.getByAddress(bytes)
    }
}

internal class MerchantAuthorityDns(
    private val selectedAuthority: String,
    private val emulatorRoute: InetAddress,
    private val delegate: Dns = Dns.SYSTEM
) : Dns {

    private val normalizedAuthority = selectedAuthority.lowercase(Locale.ROOT)

    override fun lookup(hostname: String): List<InetAddress> {
        val normalizedHostname = hostname.trimEnd('.').lowercase(Locale.ROOT)
        if (normalizedHostname == normalizedAuthority) {
            return listOf(emulatorRoute)
        }

        if (normalizedHostname == MERCHANT_DOMAIN_SUFFIX ||
            normalizedHostname.endsWith(".$MERCHANT_DOMAIN_SUFFIX")
        ) {
            throw UnknownHostException("Merchant hostname '$hostname' is not configured for this build.")
        }

        return delegate.lookup(hostname)
    }
}
