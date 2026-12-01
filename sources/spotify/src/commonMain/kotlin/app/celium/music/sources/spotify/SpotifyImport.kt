package app.celium.music.sources.spotify

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** A track as Spotify lists it (metadata only, never audio). */
data class SpotifyTrack(val title: String, val artist: String, val durationMs: Long?)

data class SpotifyList(val name: String, val tracks: List<SpotifyTrack>)

/**
 * Spotify import from a public playlist or album link (SPEC §3, metadata only, never audio). It
 * reads Spotify's public embed page, so no Spotify account or developer key is needed. The embed
 * lists up to about 100 tracks.
 */
object SpotifyImport {
    const val ID = "spotify"

    private val LINK = Regex("""(?:open\.spotify\.com/(?:intl-[a-z]+/)?|spotify:)(playlist|album)[/:]([A-Za-z0-9]{10,})""")
    private val NEXT_DATA = Regex("""<script[^>]*id="__NEXT_DATA__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
    private val json = Json { ignoreUnknownKeys = true }

    /** (kind, id) from a Spotify link, e.g. ("playlist", "37i9dQZF1DXcBWIGoYBM5M"), or null. */
    fun parseLink(link: String): Pair<String, String>? = LINK.find(link.trim())?.let { it.groupValues[1] to it.groupValues[2] }

    /** Fetches and parses the embed page for a playlist or album. */
    suspend fun fetch(http: HttpClient, kind: String, id: String): SpotifyList {
        val res = http.get("https://open.spotify.com/embed/$kind/$id") {
            header(HttpHeaders.UserAgent, "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36")
            header(HttpHeaders.AcceptLanguage, "en")
        }
        if (!res.status.isSuccess()) throw IllegalStateException("Spotify returned HTTP ${res.status.value}. Check the link is a public playlist or album.")
        return parseEmbed(res.bodyAsText()) ?: throw IllegalStateException("Couldn't read that Spotify page. The playlist may be private.")
    }

    /** Name and tracks from an embed page's __NEXT_DATA__ JSON, or null if the page has none. */
    fun parseEmbed(html: String): SpotifyList? {
        val data = NEXT_DATA.find(html)?.groupValues?.get(1) ?: return null
        val root = runCatching { json.parseToJsonElement(data) }.getOrNull() ?: return null
        val entity = findWith(root, "trackList") ?: return null
        val name = entity.str("name") ?: entity.str("title") ?: "Spotify playlist"
        val tracks = (entity["trackList"] as? JsonArray).orEmpty().mapNotNull { t ->
            val o = t as? JsonObject ?: return@mapNotNull null
            val title = o.str("title") ?: return@mapNotNull null
            SpotifyTrack(title, o.str("subtitle").orEmpty().replace(' ', ' '), (o["duration"] as? JsonPrimitive)?.longOrNull)
        }
        return SpotifyList(name, tracks).takeIf { tracks.isNotEmpty() }
    }

    /** First object anywhere in the tree that has [key]. */
    private fun findWith(e: JsonElement, key: String): JsonObject? = when (e) {
        is JsonObject -> if (key in e) e else e.values.firstNotNullOfOrNull { findWith(it, key) }
        is JsonArray -> e.firstNotNullOfOrNull { findWith(it, key) }
        else -> null
    }

    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
}
