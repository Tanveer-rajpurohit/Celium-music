package app.celium.music.sources.spotify

import io.ktor.client.HttpClient
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.Parameters
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Spotify app settings. PKCE needs only a public client ID (no secret ships in the app, SPEC §8).
 * Put your ID from developer.spotify.com here, or enter it in Settings > Connections > Spotify.
 */
object SpotifyConfig {
    const val CLIENT_ID = ""
    /** Android: the app catches this link after you log in (registered in the manifest). */
    const val ANDROID_REDIRECT = "sona://spotify-callback"
    /** Desktop: a one-shot local page the browser returns to (Spotify allows loopback IPs). */
    const val DESKTOP_PORT = 43821
    const val DESKTOP_REDIRECT = "http://127.0.0.1:$DESKTOP_PORT/callback"
    /** Read-only: playlists, liked songs, top artists. Nothing is ever changed on Spotify. */
    const val SCOPES = "playlist-read-private playlist-read-collaborative user-library-read user-top-read"
}

data class SpotifyTokens(val access: String, val refresh: String, val expiresAtMs: Long)

data class SpotifyUser(val id: String, val name: String)

data class SpotifyPlaylistInfo(val id: String, val name: String, val ownerId: String, val snapshot: String?, val total: Int?)

/** A track with the fields used for matching on YouTube Music. */
data class SpotifyTrackFull(val id: String, val title: String, val artist: String, val durationMs: Long?, val isrc: String?)

/** Readable Spotify failures (F101). */
class SpotifyError(message: String, val reconnect: Boolean = false) : Exception(message)

@OptIn(ExperimentalEncodingApi::class)
object SpotifyAuth {
    /** 64-char code verifier from secure random bytes (RFC 7636). */
    fun verifier(randomBytes: ByteArray): String = Base64.UrlSafe.encode(randomBytes).trimEnd('=').take(96)

    fun challenge(verifier: String, sha256: (ByteArray) -> ByteArray): String =
        Base64.UrlSafe.encode(sha256(verifier.encodeToByteArray())).trimEnd('=')

    fun authorizeUrl(clientId: String, redirect: String, challenge: String, state: String): String =
        "https://accounts.spotify.com/authorize?response_type=code" +
            "&client_id=${clientId.encodeURLParameter()}" +
            "&redirect_uri=${redirect.encodeURLParameter()}" +
            "&scope=${SpotifyConfig.SCOPES.encodeURLParameter()}" +
            "&code_challenge_method=S256&code_challenge=$challenge&state=$state"

    /** The code from the redirect URL, after checking [state]. Throws a readable error otherwise. */
    fun codeFrom(redirectUrl: String, state: String): String {
        val query = redirectUrl.substringAfter('?', "").split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
        query["error"]?.let { e -> throw SpotifyError(if (e == "access_denied") "You cancelled the Spotify login." else "Spotify login failed ($e).") }
        if (query["state"] != state) throw SpotifyError("The Spotify login reply didn't match. Try again.")
        return query["code"]?.takeIf { it.isNotBlank() } ?: throw SpotifyError("Spotify didn't send a login code. Try again.")
    }

    suspend fun exchange(http: HttpClient, clientId: String, code: String, verifier: String, redirect: String, now: Long): SpotifyTokens =
        tokens(http.submitForm("https://accounts.spotify.com/api/token", Parameters.build {
            append("grant_type", "authorization_code"); append("code", code); append("redirect_uri", redirect)
            append("client_id", clientId); append("code_verifier", verifier)
        }), oldRefresh = null, now)

    suspend fun refresh(http: HttpClient, clientId: String, refresh: String, now: Long): SpotifyTokens =
        tokens(http.submitForm("https://accounts.spotify.com/api/token", Parameters.build {
            append("grant_type", "refresh_token"); append("refresh_token", refresh); append("client_id", clientId)
        }), oldRefresh = refresh, now)

    private suspend fun tokens(res: HttpResponse, oldRefresh: String?, now: Long): SpotifyTokens {
        val text = res.bodyAsText()
        if (!res.status.isSuccess()) {
            val err = runCatching { SpotifyParse.json.parseToJsonElement(text).obj("error_description") ?: SpotifyParse.json.parseToJsonElement(text).obj("error") }.getOrNull()
            throw SpotifyError(
                when {
                    err?.contains("redirect", true) == true -> "Spotify rejected the redirect address. Add ${SpotifyConfig.ANDROID_REDIRECT} and ${SpotifyConfig.DESKTOP_REDIRECT} to your Spotify app's Redirect URIs."
                    err?.contains("client", true) == true -> "Spotify doesn't recognise that client ID. Check it in Settings > Connections > Spotify."
                    else -> "Spotify sign-in failed (${err ?: "HTTP ${res.status.value}"}). Connect again."
                },
                reconnect = true,
            )
        }
        val o = SpotifyParse.json.parseToJsonElement(text) as JsonObject
        val access = o.obj("access_token") ?: throw SpotifyError("Spotify didn't return a token. Connect again.", reconnect = true)
        val expires = (o["expires_in"] as? JsonPrimitive)?.longOrNull ?: 3600
        // Spotify may or may not rotate the refresh token; keep the old one when it doesn't.
        val refresh = o.obj("refresh_token") ?: oldRefresh ?: throw SpotifyError("Spotify didn't return a refresh token. Connect again.", reconnect = true)
        return SpotifyTokens(access, refresh, now + expires * 1000 - 60_000)
    }

    private fun JsonElement.obj(k: String) = ((this as? JsonObject)?.get(k) as? JsonPrimitive)?.contentOrNull
}

/** Read-only Spotify Web API calls (Feb 2026 API: playlist contents live under /items). */
class SpotifyApi(private val http: HttpClient, private val accessToken: suspend () -> String) {
    suspend fun me(): SpotifyUser = SpotifyParse.user(get("https://api.spotify.com/v1/me"))

    suspend fun myPlaylists(): List<SpotifyPlaylistInfo> =
        pages("https://api.spotify.com/v1/me/playlists?limit=50", 40).flatMap(SpotifyParse::playlists)

    suspend fun playlistTracks(id: String, max: Int = 2_000): List<SpotifyTrackFull> =
        pages("https://api.spotify.com/v1/playlists/$id/items?limit=100", max / 100 + 1).flatMap(SpotifyParse::tracks).take(max)

    suspend fun likedTracks(max: Int = 1_000): List<SpotifyTrackFull> =
        pages("https://api.spotify.com/v1/me/tracks?limit=50", max / 50 + 1).flatMap(SpotifyParse::tracks).take(max)

    suspend fun topArtists(): List<String> = SpotifyParse.artistNames(get("https://api.spotify.com/v1/me/top/artists?limit=15&time_range=medium_term"))

    /** Follows `next` links up to [maxPages]. */
    private suspend fun pages(first: String, maxPages: Int): List<String> {
        val out = mutableListOf<String>()
        var url: String? = first
        while (url != null && out.size < maxPages) {
            val body = get(url)
            out += body
            url = SpotifyParse.next(body)
        }
        return out
    }

    private suspend fun get(url: String): String {
        val res = http.get(url) { header(HttpHeaders.Authorization, "Bearer ${accessToken()}") }
        val text = res.bodyAsText()
        return when (res.status.value) {
            in 200..299 -> text
            401 -> throw SpotifyError("Your Spotify login expired. Connect again in Settings.", reconnect = true)
            403 -> throw SpotifyError(
                "Spotify blocked this account. In Development Mode only users added under User Management in your Spotify app (up to 5, and the app owner needs Premium) can connect.",
                reconnect = true,
            )
            429 -> throw SpotifyError("Spotify is rate limiting. Sync again in a few minutes.")
            else -> throw SpotifyError("Spotify returned HTTP ${res.status.value}. Try syncing again later.")
        }
    }
}

/** Pure parsers for Spotify Web API JSON (tested with recorded shapes). */
object SpotifyParse {
    internal val json = Json { ignoreUnknownKeys = true }

    fun user(body: String): SpotifyUser {
        val o = json.parseToJsonElement(body) as JsonObject
        val id = o.s("id") ?: throw SpotifyError("Spotify didn't return your profile.")
        return SpotifyUser(id, o.s("display_name") ?: id)
    }

    fun next(body: String): String? = (json.parseToJsonElement(body) as? JsonObject)?.s("next")

    fun playlists(body: String): List<SpotifyPlaylistInfo> = items(body).mapNotNull { p ->
        val o = p as? JsonObject ?: return@mapNotNull null
        val id = o.s("id") ?: return@mapNotNull null
        // Feb 2026: "tracks" became "items" on playlist objects; accept both.
        val count = ((o["items"] ?: o["tracks"]) as? JsonObject)?.get("total")?.let { (it as? JsonPrimitive)?.longOrNull?.toInt() }
        SpotifyPlaylistInfo(id, o.s("name") ?: "Spotify playlist", (o["owner"] as? JsonObject)?.s("id").orEmpty(), o.s("snapshot_id"), count)
    }

    /** Tracks from a playlist-items or saved-tracks page. Episodes and local files are skipped. */
    fun tracks(body: String): List<SpotifyTrackFull> = items(body).mapNotNull { e ->
        val entry = e as? JsonObject ?: return@mapNotNull null
        // Feb 2026: playlist entries hold "item"; saved tracks and older responses hold "track".
        val t = (entry["item"] ?: entry["track"]) as? JsonObject ?: return@mapNotNull null
        if (t.s("type") == "episode" || (t["is_local"] as? JsonPrimitive)?.contentOrNull == "true") return@mapNotNull null
        val id = t.s("id") ?: return@mapNotNull null
        val title = t.s("name") ?: return@mapNotNull null
        val artists = (t["artists"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.s("name") }
        SpotifyTrackFull(id, title, artists.joinToString(", "), (t["duration_ms"] as? JsonPrimitive)?.longOrNull, (t["external_ids"] as? JsonObject)?.s("isrc"))
    }

    fun artistNames(body: String): List<String> = items(body).mapNotNull { (it as? JsonObject)?.s("name") }

    private fun items(body: String): List<JsonElement> = ((json.parseToJsonElement(body) as? JsonObject)?.get("items") as? JsonArray).orEmpty()

    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
}
