package app.celium.music.sources.ytmusic

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondOk
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GuestHttpClientTest {
    private val seenHeaders = mutableListOf<Set<String>>()
    private val engine = MockEngine { request ->
        seenHeaders += request.headers.names().map { it.lowercase() }.toSet()
        respondOk("ok")
    }

    @Test
    fun guestRequestsCarryNoCredentials() = runTest {
        val client = createGuestHttpClient(engine)
        client.get(ClientConfig.SW_JS_DATA_URL)
        client.get(ClientConfig.API_BASE + "player")
        assertTrue(seenHeaders.isNotEmpty())
        seenHeaders.forEach { names ->
            CREDENTIAL_HEADERS.forEach { assertTrue(it.lowercase() !in names, "guest request sent $it") }
        }
    }

    @Test
    fun addingACookieFails() = runTest {
        val client = createGuestHttpClient(engine)
        assertFailsWith<GuestCredentialLeak> {
            client.get(ClientConfig.API_BASE + "player") { header(HttpHeaders.Cookie, "SAPISID=abc") }
        }
    }

    @Test
    fun addingAuthorizationFails() = runTest {
        val client = createGuestHttpClient(engine)
        assertFailsWith<GuestCredentialLeak> {
            client.get(ClientConfig.API_BASE + "player") { header(HttpHeaders.Authorization, "SAPISIDHASH 1_abc") }
        }
    }

    @Test
    fun networkLogKeepsHeaderNamesOnly() = runTest {
        val log = NetworkLog()
        createGuestHttpClient(engine, log).get(ClientConfig.SW_JS_DATA_URL)
        val entry = log.snapshot().single()
        assertTrue(entry.lane == "guest")
        assertTrue(entry.headerNames.none { it.equals(HttpHeaders.Cookie, ignoreCase = true) })
    }
}
