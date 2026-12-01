package app.celium.music.sources.lyrics

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException

/** One timed line. */
data class LyricLine(val timeMs: Long, val text: String)

sealed interface Lyrics {
    data class Synced(val lines: List<LyricLine>, val source: String) : Lyrics
    data class Plain(val text: String, val source: String) : Lyrics
    data object Instrumental : Lyrics
    data object NotFound : Lyrics

    /** Index of the line playing at [positionMs], or -1 before the first line. */
    fun lineAt(positionMs: Long): Int = (this as? Synced)?.lines?.indexOfLast { it.timeMs <= positionMs } ?: -1
}

/** Parses LRC text ("[01:23.45] line"). Lines with several time tags are repeated; metadata tags are skipped. */
object LrcParser {
    private val TAG = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun parse(lrc: String): List<LyricLine> = lrc.lines().flatMap { raw ->
        val tags = TAG.findAll(raw).toList()
        if (tags.isEmpty()) return@flatMap emptyList()
        val text = raw.substring(tags.last().range.last + 1).trim()
        tags.map { m ->
            val (mm, ss, frac) = m.destructured
            val ms = when (frac.length) { 0 -> 0; 1 -> frac.toInt() * 100; 2 -> frac.toInt() * 10; else -> frac.take(3).toInt() }
            LyricLine(mm.toLong() * 60_000 + ss.toLong() * 1000 + ms, text)
        }
    }.sortedBy { it.timeMs }
}

@Serializable
internal data class LrcLibTrack(
    val trackName: String? = null,
    val artistName: String? = null,
    val duration: Double? = null,
    val instrumental: Boolean = false,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
)

/**
 * LRCLIB (lrclib.net): free synced lyrics, no account (F096). Tries an exact match by title,
 * artist and duration, then a search. Sends a generic client name only.
 */
class LrcLib(private val http: HttpClient, private val baseUrl: String = "https://lrclib.net") {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun find(title: String, artist: String, durationSec: Int?): Lyrics {
        val t = cleanTitle(title)
        exact(t, artist, durationSec)?.let { return it }
        return search(t, artist, durationSec) ?: Lyrics.NotFound
    }

    private suspend fun exact(title: String, artist: String, durationSec: Int?): Lyrics? {
        val res = http.get("$baseUrl/api/get") {
            header(HttpHeaders.UserAgent, USER_AGENT)
            parameter("track_name", title); parameter("artist_name", artist)
            durationSec?.let { parameter("duration", it) }
        }
        if (res.status == HttpStatusCode.NotFound || !res.status.isSuccess()) return null
        return toLyrics(json.decodeFromString(LrcLibTrack.serializer(), res.bodyAsText()))
    }

    private suspend fun search(title: String, artist: String, durationSec: Int?): Lyrics? {
        val res = http.get("$baseUrl/api/search") {
            header(HttpHeaders.UserAgent, USER_AGENT)
            parameter("track_name", title); parameter("artist_name", artist)
        }
        if (!res.status.isSuccess()) return null
        val list = json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(LrcLibTrack.serializer()), res.bodyAsText())
        // Prefer synced, then the closest duration.
        val best = list.sortedWith(compareBy<LrcLibTrack> { if (it.syncedLyrics.isNullOrBlank()) 1 else 0 }
            .thenBy { if (durationSec != null && it.duration != null) kotlin.math.abs(it.duration - durationSec) else 999.0 })
            .firstOrNull { durationSec == null || it.duration == null || kotlin.math.abs(it.duration - durationSec) <= 8 }
        return best?.let(::toLyrics)
    }

    private fun toLyrics(t: LrcLibTrack): Lyrics? = when {
        t.instrumental -> Lyrics.Instrumental
        !t.syncedLyrics.isNullOrBlank() -> LrcParser.parse(t.syncedLyrics).takeIf { it.isNotEmpty() }?.let { Lyrics.Synced(it, "LRCLIB") }
        !t.plainLyrics.isNullOrBlank() -> Lyrics.Plain(t.plainLyrics, "LRCLIB")
        else -> null
    }

    companion object {
        const val USER_AGENT = "CeliumMusic (open-source music player)"
        private val NOISE = Regex("""\s*[(\[](feat\.?|ft\.?|from|official|lyric|audio|video)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
        /** "Kesariya (From "Brahmastra") [Official Video]" -> "Kesariya". */
        fun cleanTitle(title: String): String = NOISE.replace(title, "").substringBefore(" | ").substringBefore(" - ").trim().ifBlank { title }
    }
}

/** Loads lyrics and keeps recent results in memory (a DB cache comes later). */
/**
 * Lyrics with fallbacks: LRCLIB first (synced when it has them), then [fallback] (YouTube Music's
 * own plain lyrics for the song) when LRCLIB has nothing or can't be reached.
 */
class LyricsRepository(private val lrclib: LrcLib, private val fallback: (suspend (key: String) -> Lyrics?)? = null) {
    private val cache = LinkedHashMap<String, Lyrics>()

    suspend fun lyrics(key: String, title: String, artist: String, durationSec: Int?): Lyrics {
        cache[key]?.let { return it }
        val primary = try { lrclib.find(title, artist, durationSec) } catch (e: CancellationException) { throw e } catch (e: Exception) { Lyrics.NotFound }
        val result = if (primary == Lyrics.NotFound && fallback != null) {
            try { fallback.invoke(key) ?: Lyrics.NotFound } catch (e: CancellationException) { throw e } catch (e: Exception) { Lyrics.NotFound }
        } else primary
        cache[key] = result
        while (cache.size > 100) cache.remove(cache.keys.first())
        return result
    }
}
