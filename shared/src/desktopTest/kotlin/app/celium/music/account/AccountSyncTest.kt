package app.celium.music.account

import app.celium.music.data.LOCAL
import app.celium.music.data.LibraryRepository
import app.celium.music.data.SPOTIFY
import app.celium.music.data.SettingsStore
import app.celium.music.data.YTMUSIC
import app.celium.music.data.createDesktopDatabase
import app.celium.music.sources.spotify.SpotifyConfig
import app.celium.music.sources.ytmusic.AccountClient
import app.celium.music.sources.ytmusic.ArtistRef
import app.celium.music.sources.ytmusic.MusicItem
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Sign in, sync, send likes back and sign out, against recorded/mocked YouTube and Spotify replies. */
class AccountSyncTest {
    private val db = createDesktopDatabase(Files.createTempFile("celium-acct", ".db").toFile().apply { delete(); deleteOnExit() })
    private val settings = SettingsStore(db, Dispatchers.IO)
    private var clock = 1_000_000_000L
    private val library = LibraryRepository(db, Dispatchers.IO) { clock++ }
    private val secrets = MemorySecretStore()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private fun fixture(name: String) = javaClass.getResource("/fixtures/$name")!!.readText()
    private fun song(id: String) = MusicItem.Song(id, "Song $id", listOf(ArtistRef("Artist", null)), thumbnailUrl = null)

    private val ytCalls = mutableListOf<String>()
    private val youtube = AccountClient(MockEngine { req ->
        val body = String(req.body.toByteArray())
        val path = req.url.encodedPath
        synchronized(ytCalls) { ytCalls += path + " " + body }
        when {
            "account_menu" in path -> respond(fixture("account_menu.json"), HttpStatusCode.OK, json)
            "like/" in path -> respond("{}", HttpStatusCode.OK, json)
            "FEmusic_liked_playlists" in body -> respond(fixture("library_playlists.json"), HttpStatusCode.OK, json)
            else -> respond(fixture("playlist_chart.json"), HttpStatusCode.OK, json) // liked music and each playlist
        }
    }, cookie = { secrets.get("yt_cookie") }, sha1Hex = ::sha1Hex, nowSeconds = { 1 })

    private val spotifyCalls = mutableListOf<String>()
    private val spotifyHttp = HttpClient(MockEngine { req ->
        val url = req.url.toString()
        synchronized(spotifyCalls) { spotifyCalls += url }
        fun ok(s: String) = respond(s, HttpStatusCode.OK, json)
        when {
            "api/token" in url -> ok("""{"access_token":"a1","refresh_token":"r1","expires_in":3600}""")
            url.endsWith("/v1/me") -> ok("""{"id":"me","display_name":"Me On Spotify"}""")
            "/v1/me/playlists" in url -> ok("""{"items":[
                {"id":"p1","name":"Gym","owner":{"id":"me"},"snapshot_id":"s1","items":{"total":3}},
                {"id":"p2","name":"Someone else's","owner":{"id":"other"},"snapshot_id":"x"}],"next":null}""")
            "/v1/playlists/p1/items" in url -> ok("""{"items":[
                {"item":{"id":"t1","name":"Lift","artists":[{"name":"Band"}],"duration_ms":200000}},
                {"item":{"id":"t2","name":"Missing","artists":[{"name":"Nobody"}]}},
                {"item":{"id":"t3","name":"Run","artists":[{"name":"Band"}]}}],"next":null}""")
            "/v1/me/tracks" in url -> ok("""{"items":[{"track":{"id":"t3","name":"Run","artists":[{"name":"Band"}]}}],"next":null}""")
            "/v1/me/top/artists" in url -> ok("""{"items":[{"name":"Band"},{"name":"Second Band"}]}""")
            else -> respond("", HttpStatusCode.NotFound)
        }
    })

    private var matchCalls = 0
    private val sync = AccountSync(
        settings, library, secrets, youtube, spotifyHttp,
        match = { title, _, _ -> matchCalls++; if (title == "Missing") null else song("yt_$title") },
        scope = scope, now = { clock },
    ).apply {
        auth = object : AuthBridge {
            override val canSignInYouTube = true
            override suspend fun signInYouTube() = "SID=1; SAPISID=abc"
            override suspend fun clearYouTubeLogin() = Unit
            override val spotifyRedirect = SpotifyConfig.DESKTOP_REDIRECT
            override suspend fun authorize(url: String): String {
                val state = url.substringAfter("state=")
                return "$spotifyRedirect?code=c1&state=$state"
            }
        }
    }

    private suspend fun awaitIdle(pick: (AccountsState) -> AccountStatus) = withTimeout(10_000) {
        while (pick(sync.state.value).let { it.progress != null || it.lastSyncAt == 0L && it.error == null }) delay(10)
    }

    @Test fun youtubeSignInSyncsLikesAndPlaylistsThenSignOutRemovesOnlyThem() = runBlocking {
        sync.load()
        library.setLiked(song("mine"), true) // a local like, before signing in
        assertTrue(sync.signInYouTube())
        awaitIdle { it.youtube }
        val yt = sync.state.value.youtube
        assertNull(yt.error, yt.error)
        assertEquals("Test Listener", yt.name)

        val playlists = library.playlists.first()
        assertEquals(setOf("Road trip", "Late night"), playlists.filter { it.source == YTMUSIC }.map { it.title }.toSet())
        assertTrue(playlists.filter { it.source == YTMUSIC }.all { it.trackCount > 0 })
        val liked = library.liked.first()
        assertTrue(liked.size > 1 && liked.any { it.videoId == "mine" })

        // A like made in Sona goes back to YouTube Music.
        library.setLiked(song("new1"), true)
        withTimeout(5_000) { while (synchronized(ytCalls) { ytCalls.none { "like/like" in it && "new1" in it } }) delay(10) }

        sync.signOutYouTube()
        assertNull(secrets.get("yt_cookie"), "cookie wiped")
        assertTrue(library.playlists.first().none { it.source == YTMUSIC })
        val after = library.liked.first().map { it.videoId }.toSet()
        assertEquals(setOf("mine", "new1"), after, "only your own likes remain")
        assertTrue(!sync.state.value.youtube.connected)
    }

    @Test fun spotifyConnectImportsOwnedPlaylistsLikesAndTasteThenResyncReusesWork() = runBlocking {
        sync.setSpotifyClientId("client123")
        sync.load()
        settings.setFavouriteArtists(listOf("My Pick"))
        assertTrue(sync.connectSpotify())
        awaitIdle { it.spotify }
        val sp = sync.state.value.spotify
        assertNull(sp.error, sp.error)
        assertEquals("Me On Spotify", sp.name)
        assertTrue("1 songs not on YouTube Music" in sp.summary.orEmpty(), sp.summary)

        val lists = library.playlists.first().filter { it.source == SPOTIFY }
        assertEquals(listOf("Gym"), lists.map { it.title }, "only playlists you own (Spotify Feb 2026 rule)")
        assertEquals(2L, lists.single().trackCount, "the unmatched song is left out")
        assertTrue(library.liked.first().any { it.videoId == "yt_Run" })
        assertEquals(listOf("My Pick", "Band", "Second Band"), settings.favouriteArtists(), "top artists join your picks")
        assertTrue(secrets.get("spotify_tokens") != null)

        // Second sync: unchanged snapshot -> no items request; matches come from the cache.
        val itemsBefore = spotifyCalls.count { "/items" in it }
        val matchesBefore = matchCalls
        val firstSync = sync.state.value.spotify.lastSyncAt
        sync.syncSpotify()
        withTimeout(10_000) { while (sync.state.value.spotify.lastSyncAt == firstSync) delay(10) }
        assertNull(sync.state.value.spotify.error)
        assertEquals(itemsBefore, spotifyCalls.count { "/items" in it })
        assertEquals(matchesBefore, matchCalls)

        sync.disconnectSpotify()
        assertTrue(library.playlists.first().none { it.source == SPOTIFY })
        assertTrue(library.liked.first().none { it.videoId == "yt_Run" })
        assertNull(secrets.get("spotify_tokens"))
        assertTrue(library.playlists.first().all { it.source == LOCAL })
    }
}
