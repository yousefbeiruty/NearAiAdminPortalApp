package com.nearai.admin.core.network

import java.net.InetAddress
import java.net.ServerSocket
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertSame
import org.junit.Test
import kotlin.concurrent.thread

class ApiEndpointConfigurationTest {

    private val platformBaseUrl = "http://10.0.2.2:8081/"
    private val merchantAuthority = "merchant-a.nearai.test"

    @Test
    fun `resolve API base URL without merchant authority keeps platform authority`() {
        val url = ApiEndpointConfiguration.resolveApiBaseUrl(platformBaseUrl, null)

        assertEquals("http", url.scheme)
        assertEquals("10.0.2.2", url.host)
        assertEquals(8081, url.port)
        assertEquals("/", url.encodedPath)
    }

    @Test
    fun `resolve API base URL preserves flavor scheme port and path for merchant authority`() {
        val url = ApiEndpointConfiguration.resolveApiBaseUrl(
            platformBaseUrl = "http://10.0.2.2:8084/proxy/api/",
            merchantAuthority = merchantAuthority
        )

        assertEquals(merchantAuthority, url.host)
        assertEquals("http", url.scheme)
        assertEquals(8084, url.port)
        assertEquals("/proxy/api/", url.encodedPath)
    }

    @Test
    fun `resolve API base URL rejects unapproved merchant authorities`() {
        listOf(
            "nearai.test",
            "merchant.example.org",
            "merchant.nearai.test:8084",
            "https://merchant.nearai.test",
            "merchant.nearai.test@attacker.test",
            "merchant..nearai.test"
        ).forEach { authority ->
            assertThrows(IllegalArgumentException::class.java) {
                ApiEndpointConfiguration.resolveApiBaseUrl(platformBaseUrl, authority)
            }
        }
    }

    @Test
    fun `create DNS routes only the selected authority to the emulator`() {
        val routeAddress = InetAddress.getByAddress(byteArrayOf(10, 0, 2, 2))
        val dns = ApiEndpointConfiguration.createDns(
            platformBaseUrl = "http://10.0.2.2:8084/",
            merchantAuthority = merchantAuthority,
            enableMerchantRouting = true
        )
        assertEquals(routeAddress, dns.lookup(merchantAuthority).single())

        val delegatedAddress = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        var delegatedHostname: String? = null
        val delegate = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                delegatedHostname = hostname
                return listOf(delegatedAddress)
            }
        }
        val selectiveDns = MerchantAuthorityDns(merchantAuthority, routeAddress, delegate)

        assertEquals(routeAddress, selectiveDns.lookup(merchantAuthority.uppercase()).single())
        assertThrows(UnknownHostException::class.java) {
            selectiveDns.lookup("other.nearai.test")
        }
        assertEquals(delegatedAddress, selectiveDns.lookup("example.com").single())
        assertEquals("example.com", delegatedHostname)
    }

    @Test
    fun `release DNS uses system resolution even when merchant authority is configured`() {
        val dns = ApiEndpointConfiguration.createDns(
            platformBaseUrl = "http://10.0.2.2:8084/",
            merchantAuthority = merchantAuthority,
            enableMerchantRouting = false
        )

        assertSame(Dns.SYSTEM, dns)
    }

    @Test
    fun `merchant request retains authority without tenant spoofing headers`() {
        val request = Request.Builder()
            .url(ApiEndpointConfiguration.resolveApiBaseUrl(platformBaseUrl, merchantAuthority))
            .build()

        assertEquals(merchantAuthority, request.url.host)
        assertNull(request.header("Host"))
        assertNull(request.header("X-Forwarded-Host"))
        assertNull(request.header("X-Tenant-ID"))
        assertNull(request.url.queryParameter("tenant_id"))
    }

    @Test
    fun `okhttp sends merchant Host while DNS connects to the configured route`() {
        val routeAddress = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        val server = ServerSocket(0, 1, routeAddress)
        server.soTimeout = 5_000
        var recordedHostHeader: String? = null
        val serverThread = thread {
            server.accept().use { socket ->
                val reader = socket.getInputStream().bufferedReader()
                reader.readLine()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Host:", ignoreCase = true)) {
                        recordedHostHeader = line.substringAfter(':').trim()
                    }
                }
                socket.getOutputStream().write(
                    "HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok".toByteArray()
                )
            }
        }

        try {
            val merchantUrl = "http://$merchantAuthority:${server.localPort}/api/v1/".toHttpUrl()
            val dns = MerchantAuthorityDns(merchantAuthority, routeAddress)
            val response = OkHttpClient.Builder()
                .dns(dns)
                .connectTimeout(2, TimeUnit.SECONDS)
                .readTimeout(2, TimeUnit.SECONDS)
                .build()
                .newCall(Request.Builder().url(merchantUrl).build())
                .execute()

            response.use { assertEquals(200, it.code) }
            serverThread.join(TimeUnit.SECONDS.toMillis(5))

            assertEquals("$merchantAuthority:${server.localPort}", recordedHostHeader)
        } finally {
            server.close()
            serverThread.join(TimeUnit.SECONDS.toMillis(5))
        }
    }
}
