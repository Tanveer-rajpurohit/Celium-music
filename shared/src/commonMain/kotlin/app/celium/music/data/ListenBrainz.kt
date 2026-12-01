package app.celium.music.data

import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.sources.ytmusic.TitleCleaner
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Scrobbling to ListenBrainz (F111) with the user's own token (listenbrainz.org > Settings > User
 * token). Plain client, no YouTube credentials; the token is never logged.
 */
class ListenBrainz(private val http: HttpClient, private val token: suspend () -> String?) {
    /** Whether a play counts as a listen: finished, or at least half (capped at 4 minutes). */
    fun counts(msPlayed: Long, durationSec: Int?, completed: Boolean): Boolean =
        completed || msPlayed >= minOf(240_000L, ((durationSec ?: 0) * 1000L) / 2).coerceAtLeast(30_000L)

    /** Sends one listen; returns an error message, or null when it was accepted (or no token is set). */
    suspend fun submit(song: MusicItem.Song, startedAtMs: Long): String? {
        val t = token()?.takeIf { it.isNotBlank() } ?: return null
        val res = http.post("$API/submit-listens") {
            header(HttpHeaders.Authorization, "Token $t")
            contentType(ContentType.Application.Json)
            setBody(listenJson(song, startedAtMs / 1000))
        }
        return if (res.status.isSuccess()) null else "ListenBrainz refused the listen (HTTP ${res.status.value}). Check your token in Settings."
    }

    /** Checks a token; returns the ListenBrainz user name, or null if the token is not valid. */
    suspend fun validate(candidate: String): String? {
        val res = http.get("$API/validate-token") { header(HttpHeaders.Authorization, "Token ${candidate.trim()}") }
        if (!res.status.isSuccess()) return null
        val obj = kotlinx.serialization.json.Json.parseToJsonElement(res.bodyAsText()).jsonObject
        return if (obj["valid"]?.jsonPrimitive?.content == "true") obj["user_name"]?.jsonPrimitive?.content else null
    }

    companion object {
        private const val API = "https://api.listenbrainz.org/1"

        internal fun listenJson(song: MusicItem.Song, listenedAtSec: Long): String = buildJsonObject {
            put("listen_type", "single")
            put("payload", buildJsonArray {
                add(buildJsonObject {
                    put("listened_at", listenedAtSec)
                    putJsonObject("track_metadata") {
                        put("artist_name", song.artistLine.ifBlank { "Unknown artist" })
                        put("track_name", TitleCleaner.clean(song.title))
                        song.albumTitle?.let { put("release_name", it) }
                        putJsonObject("additional_info") {
                            put("media_player", "Sona")
                            put("music_service", "music.youtube.com")
                            put("origin_url", "https://music.youtube.com/watch?v=${song.videoId}")
                            song.durationSec?.let { put("duration_ms", it * 1000L) }
                        }
                    }
                })
            })
        }.toString()
    }
}
