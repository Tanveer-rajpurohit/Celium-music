package app.celium.music.sources.spotify

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SpotifyAccountTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    @Test fun pkceChallengeMatchesIndependentSha256() {
        // Expected value computed outside Kotlin (python hashlib + base64url, no padding).
        val sha256 = { b: ByteArray -> java.security.MessageDigest.getInstance("SHA-256").digest(b) }
        assertEquals("cWKULP9EhUlpzOuiFThj4HJQKksE5arkrimMJTsfDMI", SpotifyAuth.challenge("dBjftJeZ4CVP-mJ92K9IQOHnW1Ozb8iKzDsLd98uVYY", sha256))
        val v = SpotifyAuth.verifier(ByteArray(64) { it.toByte() })
        assertTrue(v.length in 43..128 && v.all { it.isLetterOrDigit() || it == '-' || it == '_' }, v)
    }

    @Test fun authorizeUrlHasPkceAndReadOnlyScopes() {
        val url = SpotifyAuth.authorizeUrl("cid", SpotifyConfig.ANDROID_REDIRECT, "chal", "st")
        assertTrue("code_challenge_method=S256" in url && "code_challenge=chal" in url && "state=st" in url)
        assertTrue("redirect_uri=sona%3A%2F%2Fspotify-callback" in url, url)
        assertTrue("modify" !in url, "never asks to change your Spotify library")
    }

    @Test fun redirectChecksStateAndErrors() {
        assertEquals("abc", SpotifyAuth.codeFrom("sona://spotify-callback?code=abc&state=s1", "s1"))
        assertFailsWith<SpotifyError> { SpotifyAuth.codeFrom("sona://spotify-callback?code=abc&state=other", "s1") }
        val denied = assertFailsWith<SpotifyError> { SpotifyAuth.codeFrom("sona://spotify-callback?error=access_denied&state=s1", "s1") }
        assertTrue("cancelled" in denied.message!!)
    }

    @Test fun playlistItemsReadNewAndOldShapes() {
        val body = """{"items":[
            {"item":{"type":"track","id":"t1","name":"Song One","duration_ms":200000,"artists":[{"name":"A"},{"name":"B"}],"external_ids":{"isrc":"US1"}}},
            {"track":{"type":"track","id":"t2","name":"Song Two","duration_ms":180000,"artists":[{"name":"C"}]}},
            {"item":{"type":"episode","id":"e1","name":"Podcast"}},
            {"item":{"type":"track","id":"t3","name":"Local","is_local":true,"artists":[]}},
            {"item":null}
        ],"next":null}"""
        val tracks = SpotifyParse.tracks(body)
        assertEquals(listOf("t1", "t2"), tracks.map { it.id })
        assertEquals("A, B", tracks[0].artist)
        assertEquals("US1", tracks[0].isrc)
    }

    @Test fun playlistsReadTotalsFromItemsOrTracks() {
        val body = """{"items":[
            {"id":"p1","name":"Mine","owner":{"id":"me"},"snapshot_id":"s1","items":{"total":12}},
            {"id":"p2","name":"Old shape","owner":{"id":"x"},"tracks":{"total":3}}
        ]}"""
        val lists = SpotifyParse.playlists(body)
        assertEquals(listOf(12, 3), lists.map { it.total })
        assertEquals("me", lists[0].ownerId)
    }

    @Test fun pagingFollowsNextAndUsesItemsEndpoint() = runTest {
        val urls = mutableListOf<String>()
        val api = SpotifyApi(HttpClient(MockEngine { req ->
            urls += req.url.toString()
            assertEquals("Bearer tok", req.headers[HttpHeaders.Authorization])
            val page = if ("offset=100" in req.url.toString()) """{"items":[{"item":{"id":"b","name":"B","artists":[]}}],"next":null}"""
            else """{"items":[{"item":{"id":"a","name":"A","artists":[]}}],"next":"https://api.spotify.com/v1/playlists/p1/items?offset=100&limit=100"}"""
            respond(page, HttpStatusCode.OK, json)
        })) { "tok" }
        assertEquals(listOf("a", "b"), api.playlistTracks("p1").map { it.id })
        assertTrue(urls.first().startsWith("https://api.spotify.com/v1/playlists/p1/items"), urls.first())
    }

    @Test fun devModeBlockExplainsUserManagement() = runTest {
        val api = SpotifyApi(HttpClient(MockEngine { respond("""{"error":{"status":403}}""", HttpStatusCode.Forbidden, json) })) { "tok" }
        val e = assertFailsWith<SpotifyError> { api.me() }
        assertTrue("User Management" in e.message!! && e.reconnect)
    }

    @Test fun tokenExchangeAndRefreshKeepRefreshToken() = runTest {
        val forms = mutableListOf<String>()
        val http = HttpClient(MockEngine { req ->
            val form = String(req.body.toByteArray()); forms += form
            if ("grant_type=authorization_code" in form) respond("""{"access_token":"a1","refresh_token":"r1","expires_in":3600}""", HttpStatusCode.OK, json)
            else respond("""{"access_token":"a2","expires_in":3600}""", HttpStatusCode.OK, json)
        })
        val t = SpotifyAuth.exchange(http, "cid", "code1", "ver1", SpotifyConfig.DESKTOP_REDIRECT, now = 0)
        assertEquals("a1" to "r1", t.access to t.refresh)
        assertTrue(t.expiresAtMs in 3_000_000..3_600_000)
        assertTrue("code_verifier=ver1" in forms[0] && "client_secret" !in forms[0], "PKCE, no client secret")
        val r = SpotifyAuth.refresh(http, "cid", "r1", now = 0)
        assertEquals("a2" to "r1", r.access to r.refresh, "Spotify didn't rotate it: keep the old refresh token")
    }
}
