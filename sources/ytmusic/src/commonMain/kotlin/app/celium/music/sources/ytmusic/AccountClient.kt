package app.celium.music.sources.ytmusic

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The signed-in YouTube Music account as shown in Settings. */
data class YtAccountInfo(val name: String, val avatarUrl: String?)

/** Thrown when the saved sign-in no longer works (signed out elsewhere, cookie expired). */
class AccountSignedOut(message: String) : Exception(message)

@Serializable
internal data class AccountContext(val client: Client) {
    @Serializable
    data class Client(val clientName: String, val clientVersion: String, val hl: String, val gl: String)
}

/**
 * Account lane (SPEC §5): reads the user's own library, playlists, likes and personal home, and
 * sends likes back. It never makes `player` requests: playback always stays on the guest lane.
 *
 * The cookie is read from encrypted storage for each request ([cookie]) and is never kept in a
 * cookie store, a log or the database.
 */
class AccountClient(
    engine: HttpClientEngine,
    private val cookie: suspend () -> String?,
    /** Lower-case hex SHA-1 of a string (platform crypto). */
    private val sha1Hex: (String) -> String,
    private val nowSeconds: () -> Long,
    networkLog: NetworkLog? = null,
    private val hl: () -> String = { "en" },
    private val gl: () -> String = { "US" },
    /** First backoff after HTTP 429; doubles per retry (tests pass a tiny value). */
    private val backoffMs: Long = 2_000,
) {
    private val http = HttpClient(engine) {
        expectSuccess = false
        networkLog?.let { install(networkLogPlugin(it, lane = "account")) }
    }

    suspend fun accountInfo(): YtAccountInfo {
        val root = GuestJson.parseToJsonElement(post("account/account_menu", body()))
        val header = root["actions"].arr.firstOrNull()["openPopupAction"]["popup"]["multiPageMenuRenderer"]["header"]["activeAccountHeaderRenderer"]
        val name = header["accountName"].runsText() ?: throw AccountSignedOut("YouTube Music didn't return your account. Sign in again.")
        val photo = header["accountPhoto"]["thumbnails"].arr.lastOrNull()["url"].str
        return YtAccountInfo(name, photo)
    }

    /** Your liked songs on YouTube Music (the "Liked music" playlist), newest first. */
    suspend fun likedSongs(max: Int = 2_000): List<MusicItem.Song> =
        browseAll("VLLM", max).shelves.flatMap { it.items }.filterIsInstance<MusicItem.Song>().distinctBy { it.videoId }

    /** Playlists in your library (yours and saved ones), without "Liked music" and "Episodes". */
    suspend fun libraryPlaylists(): List<MusicItem.Playlist> =
        browseAll("FEmusic_liked_playlists", 500).shelves.flatMap { it.items }.filterIsInstance<MusicItem.Playlist>()
            .filter { it.ref.browseId.startsWith("VL") && it.ref.browseId !in SPECIAL_PLAYLISTS }
            .distinctBy { it.ref.browseId }

    suspend fun playlistSongs(browseId: String, max: Int = 5_000): List<MusicItem.Song> =
        browseAll(browseId, max).shelves.flatMap { it.items }.filterIsInstance<MusicItem.Song>().distinctBy { it.videoId }

    /** Your personal YouTube Music home (Listen again, Mixed for you, ...). */
    suspend fun home(): BrowsePage = BrowseParser.parsePage(post("browse", body { put("browseId", "FEmusic_home") }))

    suspend fun like(videoId: String) { post("like/like", body { put("target", buildJsonObject { put("videoId", videoId) }) }) }

    suspend fun removeLike(videoId: String) { post("like/removelike", body { put("target", buildJsonObject { put("videoId", videoId) }) }) }

    private suspend fun browseAll(browseId: String, max: Int): BrowsePage {
        val first = BrowseParser.parsePage(post("browse", body { put("browseId", browseId) }))
        var token = first.continuation ?: return first
        val more = mutableListOf<MusicItem>()
        var pages = 0
        while (more.size + first.shelves.sumOf { it.items.size } < max && pages < 60) {
            val (items, next) = BrowseParser.parseContinuation(
                post("browse", body { put("continuation", token) }, query = "&ctoken=$token&continuation=$token&type=next"),
            )
            more += items
            pages++
            token = next ?: break
            if (items.isEmpty()) break
        }
        val shelves = first.shelves.toMutableList()
        val i = shelves.indexOfFirst { it.layout == ShelfLayout.List || it.layout == ShelfLayout.Grid }
        if (i >= 0) shelves[i] = shelves[i].copy(items = shelves[i].items + more) else shelves += Shelf("", more, ShelfLayout.List)
        return first.copy(shelves = shelves, continuation = null)
    }

    private fun body(extra: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit = {}): String {
        val c = ClientConfig.WEB_REMIX
        val context = GuestJson.encodeToJsonElement(AccountContext.serializer(), AccountContext(AccountContext.Client(c.clientName, c.clientVersion, hl(), gl())))
        return buildJsonObject { put("context", context); extra() }.toString()
    }

    private suspend fun post(endpoint: String, body: String, query: String = ""): String {
        require(!endpoint.startsWith("player")) { "Playback never uses the account lane (SPEC §5)." }
        val cookieHeader = cookie() ?: throw AccountSignedOut("Not signed in to YouTube Music.")
        val sapisid = sapisidOf(cookieHeader) ?: throw AccountSignedOut("Your YouTube Music sign-in is incomplete. Sign in again.")
        val client = ClientConfig.WEB_REMIX
        var attempt = 0
        while (true) {
            val res = http.post(ClientConfig.API_BASE + "$endpoint?prettyPrint=false$query") {
                contentType(ContentType.Application.Json)
                header(HttpHeaders.UserAgent, client.userAgent)
                header("X-YouTube-Client-Name", client.clientId)
                header("X-YouTube-Client-Version", client.clientVersion)
                header(HttpHeaders.Origin, ClientConfig.ORIGIN)
                header(HttpHeaders.Referrer, ClientConfig.ORIGIN + "/")
                header("X-Goog-AuthUser", "0")
                header(HttpHeaders.Cookie, cookieHeader)
                header(HttpHeaders.Authorization, sapisidHash(sapisid, nowSeconds(), sha1Hex))
                setBody(body)
            }
            when {
                res.status.isSuccess() -> return res.bodyAsText()
                res.status.value == 401 || res.status.value == 403 ->
                    throw AccountSignedOut("YouTube Music signed you out (HTTP ${res.status.value}). Sign in again in Settings.")
                // Human-paced lane: back off on rate limits instead of hammering (F071).
                res.status.value == 429 && attempt < 3 -> { delay(backoffMs shl attempt); attempt++ }
                else -> throw BrowseException(res.status.value, "YouTube Music returned HTTP ${res.status.value} for $endpoint")
            }
        }
    }

    companion object {
        private val SPECIAL_PLAYLISTS = setOf("VLLM", "VLSE")

        /** The SAPISID value from a Cookie header (falls back to __Secure-3PAPISID, which matches it). */
        fun sapisidOf(cookie: String): String? {
            val pairs = cookie.split(';').map { it.trim() }.associate { it.substringBefore('=') to it.substringAfter('=', "") }
            return (pairs["SAPISID"] ?: pairs["__Secure-3PAPISID"])?.takeIf { it.isNotBlank() }
        }

        /** Authorization header YouTube expects with a cookie: SAPISIDHASH ts_sha1("ts SAPISID origin"). */
        fun sapisidHash(sapisid: String, ts: Long, sha1Hex: (String) -> String) =
            "SAPISIDHASH ${ts}_${sha1Hex("$ts $sapisid ${ClientConfig.ORIGIN}")}"
    }
}

