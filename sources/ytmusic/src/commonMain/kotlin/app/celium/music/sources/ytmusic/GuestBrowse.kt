package app.celium.music.sources.ytmusic

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable

class BrowseException(val httpStatus: Int?, message: String) : Exception(message)

@Serializable
private data class BrowseBody(val context: GuestContext, val browseId: String, val params: String? = null)

@Serializable
private data class NextBody(
    val context: GuestContext,
    val videoId: String,
    val playlistId: String,
    val params: String = "wAEB",
    val isAudioOnly: Boolean = true,
)

@Serializable
private data class ContinuationBody(val context: GuestContext, val continuation: String)

@Serializable
private data class SuggestBody(val context: GuestContext, val input: String)

@Serializable
private data class SearchBody(val context: GuestContext, val query: String, val params: String? = null)

/**
 * Guest browse and search on music.youtube.com (WEB_REMIX client, no cookie). Used for the
 * default feed, search and album/playlist/mood pages, so none of it needs an account.
 */
class GuestBrowse(
    private val http: HttpClient,
    private val sessions: GuestSessionManager,
    private val hl: () -> String = { "en" },
    private val gl: () -> String = { "US" },
) {
    suspend fun browse(ref: BrowseRef): BrowsePage {
        val visitor = sessions.current().visitorData
        val body = GuestJson.encodeToString(BrowseBody.serializer(), BrowseBody(ClientConfig.WEB_REMIX.guestContext(visitor, hl(), gl()), ref.browseId, ref.params))
        return BrowseParser.parsePage(post("browse", visitor, body))
    }

    /**
     * A playlist with all its pages (YouTube returns about 100 songs per page), up to [maxSongs].
     */
    suspend fun browseAll(ref: BrowseRef, maxSongs: Int = 5_000): BrowsePage {
        val first = browse(ref)
        var token = first.continuation ?: return first
        val more = mutableListOf<MusicItem>()
        val visitor = sessions.current().visitorData
        var pages = 0
        while (more.size + first.shelves.sumOf { it.items.size } < maxSongs && pages < 60) {
            val body = GuestJson.encodeToString(ContinuationBody.serializer(), ContinuationBody(ClientConfig.WEB_REMIX.guestContext(visitor, hl(), gl()), token))
            val (items, next) = BrowseParser.parseContinuation(post("browse", visitor, body, query = "&ctoken=$token&continuation=$token&type=next"))
            more += items
            pages++
            token = next ?: break
            if (items.isEmpty()) break
        }
        val shelves = first.shelves.toMutableList()
        val i = shelves.indexOfFirst { it.layout == ShelfLayout.List }
        if (i >= 0) shelves[i] = shelves[i].copy(items = shelves[i].items + more) else shelves += Shelf("", more, ShelfLayout.List)
        return first.copy(shelves = shelves, continuation = null)
    }

    suspend fun search(query: String): BrowsePage {
        val visitor = sessions.current().visitorData
        val body = GuestJson.encodeToString(SearchBody.serializer(), SearchBody(ClientConfig.WEB_REMIX.guestContext(visitor, hl(), gl()), query))
        return BrowseParser.parsePage(post("search", visitor, body))
    }

    /** Live search suggestions while typing (F036). */
    suspend fun suggestions(input: String): List<String> {
        val visitor = sessions.current().visitorData
        val body = GuestJson.encodeToString(SuggestBody.serializer(), SuggestBody(ClientConfig.WEB_REMIX.guestContext(visitor, hl(), gl()), input))
        return parseSuggestions(post("music/get_search_suggestions", visitor, body))
    }

    /**
     * YouTube Music's own lyrics for a song (plain text) and their credit line, or null when the
     * song has none. Two guest requests: `next` gives the lyrics page id, `browse` the text.
     */
    suspend fun lyrics(videoId: String): Pair<String, String?>? {
        val visitor = sessions.current().visitorData
        val next = post("next", visitor, GuestJson.encodeToString(NextBody.serializer(), NextBody(ClientConfig.WEB_REMIX.guestContext(visitor, hl(), gl()), videoId, "RDAMVM$videoId")))
        val id = lyricsBrowseId(next) ?: return null
        val body = GuestJson.encodeToString(BrowseBody.serializer(), BrowseBody(ClientConfig.WEB_REMIX.guestContext(visitor, hl(), gl()), id))
        return parseLyricsPage(post("browse", visitor, body))
    }

    /** "Up next" radio for a song (guest). Used for autoplay when the queue ends (F021). */
    suspend fun radio(videoId: String): List<MusicItem.Song> {
        val visitor = sessions.current().visitorData
        val body = GuestJson.encodeToString(NextBody.serializer(), NextBody(ClientConfig.WEB_REMIX.guestContext(visitor, hl(), gl()), videoId, "RDAMVM$videoId"))
        return RadioParser.parse(post("next", visitor, body))
    }

    private suspend fun post(endpoint: String, visitor: String, body: String, query: String = ""): String {
        val client = ClientConfig.WEB_REMIX
        val res = http.post(ClientConfig.API_BASE + "$endpoint?prettyPrint=false$query") {
            contentType(ContentType.Application.Json)
            header(HttpHeaders.UserAgent, client.userAgent)
            header("X-YouTube-Client-Name", client.clientId)
            header("X-YouTube-Client-Version", client.clientVersion)
            header("X-Goog-Visitor-Id", visitor)
            setBody(body)
        }
        if (!res.status.isSuccess()) throw BrowseException(res.status.value, "YouTube Music returned HTTP ${res.status.value} for $endpoint")
        return res.bodyAsText()
    }
}

/** Text suggestions from a get_search_suggestions response. */
fun parseSuggestions(json: String): List<String> =
    GuestJson.parseToJsonElement(json)["contents"].arr.flatMap { it["searchSuggestionsSectionRenderer"]["contents"].arr }
        .mapNotNull { it["searchSuggestionRenderer"]["suggestion"].runsText() }
        .distinct()

private val LYRICS_ID = Regex(""""browseId":"(MPLY[A-Za-z0-9_-]+)"""")

/** The lyrics page id (MPLY…) from a `next` response, if the song has lyrics. */
fun lyricsBrowseId(nextJson: String): String? = LYRICS_ID.find(nextJson)?.groupValues?.get(1)

/** Lyrics text and credit ("Source: …") from a lyrics browse page. */
fun parseLyricsPage(json: String): Pair<String, String?>? {
    val root = GuestJson.parseToJsonElement(json)
    val shelf = root["contents"]["sectionListRenderer"]["contents"].arr.firstNotNullOfOrNull { it["musicDescriptionShelfRenderer"].obj } ?: return null
    val text = shelf["description"].runsText()?.takeIf { it.isNotBlank() } ?: return null
    return text to shelf["footer"].runsText()
}
