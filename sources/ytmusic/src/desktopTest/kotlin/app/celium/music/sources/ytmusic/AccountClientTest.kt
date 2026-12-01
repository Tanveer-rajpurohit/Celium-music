package app.celium.music.sources.ytmusic

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AccountClientTest {
    private fun fixture(name: String) = javaClass.getResource("/fixtures/$name")!!.readText()
    private val sha1: (String) -> String = { s -> MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val cookie = "SID=abc; HSID=def; SAPISID=abcSAPISID; __Secure-3PAPISID=abcSAPISID"

    @Test fun sapisidHashMatchesIndependentSha1() {
        // Expected value computed outside Kotlin: sha1("1700000000 abcSAPISID https://music.youtube.com").
        assertEquals("SAPISIDHASH 1700000000_958be2d45afc2262a8777d73de623e5ba13eed75", AccountClient.sapisidHash("abcSAPISID", 1_700_000_000, sha1))
    }

    @Test fun sapisidFromEitherCookieName() {
        assertEquals("x1", AccountClient.sapisidOf("A=1; SAPISID=x1"))
        assertEquals("x2", AccountClient.sapisidOf("__Secure-3PAPISID=x2; B=2"))
        assertEquals(null, AccountClient.sapisidOf("SID=only"))
    }

    @Test fun accountRequestsCarryCookieAndHashButNoVisitorData() = runTest {
        val seen = mutableListOf<Pair<io.ktor.client.request.HttpRequestData, String>>()
        val engine = MockEngine { req ->
            val body = String(req.body.toByteArray())
            seen += req to body
            respond(if ("account_menu" in req.url.toString()) fixture("account_menu.json") else fixture("playlist_chart.json"), HttpStatusCode.OK, json)
        }
        val client = AccountClient(engine, { cookie }, sha1, { 1_700_000_000 })
        assertEquals("Test Listener", client.accountInfo().name)
        val liked = client.likedSongs()
        assertTrue(liked.isNotEmpty(), "liked songs parsed from the playlist page")
        seen.forEach { (req, body) ->
            assertEquals(cookie, req.headers[HttpHeaders.Cookie])
            assertTrue(req.headers[HttpHeaders.Authorization]!!.startsWith("SAPISIDHASH 1700000000_"))
            assertEquals("0", req.headers["X-Goog-AuthUser"])
            assertTrue("visitorData" !in body, "account lane sends no guest visitorData")
            assertTrue("/player" !in req.url.encodedPath, "account lane never calls player")
        }
        assertTrue(seen.any { (_, b) -> "\"browseId\":\"VLLM\"" in b })
    }

    @Test fun libraryPlaylistsSkipLikedMusicAndEpisodes() = runTest {
        val client = AccountClient(MockEngine { respond(fixture("library_playlists.json"), HttpStatusCode.OK, json) }, { cookie }, sha1, { 1 })
        assertEquals(listOf("Road trip", "Late night"), client.libraryPlaylists().map { it.title })
    }

    @Test fun rateLimitBacksOffThenSucceeds() = runTest {
        var calls = 0
        val client = AccountClient(MockEngine {
            calls++
            if (calls < 3) respond("", HttpStatusCode.TooManyRequests) else respond(fixture("account_menu.json"), HttpStatusCode.OK, json)
        }, { cookie }, sha1, { 1 }, backoffMs = 1)
        assertEquals("Test Listener", client.accountInfo().name)
        assertEquals(3, calls)
    }

    @Test fun expiredSignInIsReported() = runTest {
        val client = AccountClient(MockEngine { respond("", HttpStatusCode.Unauthorized) }, { cookie }, sha1, { 1 })
        assertFailsWith<AccountSignedOut> { client.accountInfo() }
        val signedOut = AccountClient(MockEngine { respond("", HttpStatusCode.OK) }, { null }, sha1, { 1 })
        assertFailsWith<AccountSignedOut> { signedOut.likedSongs() }
    }
}
