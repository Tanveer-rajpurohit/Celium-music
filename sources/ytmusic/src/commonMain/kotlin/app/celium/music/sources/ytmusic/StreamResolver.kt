package app.celium.music.sources.ytmusic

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
import kotlin.coroutines.cancellation.CancellationException

/** A stream the player can open. [headers] must be sent with every media request. */
data class ResolvedStream(
    val videoId: String,
    val url: String,
    val itag: Int,
    val mimeType: String,
    val bitrate: Int,
    val client: String,
    val headers: Map<String, String>,
    val expiresAtMs: Long,
    val loudnessDb: Double?,
    val title: String?,
    val artist: String?,
)

/** What happened when one client was tried. Shown on the Diagnostics screen. */
data class ResolveAttempt(
    val client: String,
    val playability: String?,
    val reason: String?,
    val itag: Int? = null,
    val probeStatus: Int? = null,
    val lateProbeStatus: Int? = null,
    val error: String? = null,
) {
    val ok get() = error == null && playability == "OK" && probeStatus in 200..299
}

sealed interface ResolveResult {
    val attempts: List<ResolveAttempt>
    data class Success(val stream: ResolvedStream, override val attempts: List<ResolveAttempt>) : ResolveResult
    /** No client could give a playable stream. [needsSignIn] = YouTube wants a signed-in user for this song. */
    data class Failure(val needsSignIn: Boolean, override val attempts: List<ResolveAttempt>) : ResolveResult
}

/**
 * Finds a playable audio stream as a guest (SPEC §5). Tries [clients] in order; for each OK
 * response picks the best original audio format, then probes the first chunk before trusting it.
 * If YouTube flags the guest session as a bot, rotates to a new session once and tries again.
 */
class StreamResolver(
    private val http: HttpClient,
    private val sessions: GuestSessionManager,
    private val now: () -> Long,
    private val clients: List<YouTubeClient> = ClientConfig.GUEST_STREAM_CLIENTS,
    private val hl: String = "en",
    private val gl: () -> String = { "US" },
    /** Highest audio bitrate to pick, in kbps (quality setting, F102). */
    private val maxKbps: suspend () -> Int = { Int.MAX_VALUE },
) {
    suspend fun resolve(videoId: String): ResolveResult {
        val attempts = mutableListOf<ResolveAttempt>()
        var session = sessions.current()
        var rotated = false
        var i = 0
        while (i < clients.size) {
            val client = clients[i]
            val (attempt, stream) = tryClient(client, videoId, session.visitorData)
            attempts += attempt
            if (stream != null) return ResolveResult.Success(stream, attempts)
            if (!rotated && attempt.looksLikeBotCheck()) {
                rotated = true
                session = sessions.rotate(session)
                i = 0
                continue
            }
            i++
        }
        val needsSignIn = attempts.any { it.isAgeOrSignInGate() }
        return ResolveResult.Failure(needsSignIn, attempts)
    }

    private suspend fun tryClient(client: YouTubeClient, videoId: String, visitorData: String): Pair<ResolveAttempt, ResolvedStream?> {
        val response = try {
            val res = http.post(ClientConfig.API_BASE + "player?prettyPrint=false") {
                contentType(ContentType.Application.Json)
                header(HttpHeaders.UserAgent, client.userAgent)
                header("X-YouTube-Client-Name", client.clientId)
                header("X-YouTube-Client-Version", client.clientVersion)
                header("X-Goog-Visitor-Id", visitorData)
                setBody(GuestJson.encodeToString(PlayerBody.serializer(), PlayerBody(client.guestContext(visitorData, hl, gl()), videoId)))
            }
            if (!res.status.isSuccess()) {
                return ResolveAttempt(client.clientName, null, null, error = "HTTP ${res.status.value}") to null
            }
            GuestJson.decodeFromString(PlayerResponse.serializer(), res.bodyAsText())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return ResolveAttempt(client.clientName, null, null, error = e.describe()) to null
        }

        val status = response.playabilityStatus
        val base = ResolveAttempt(client.clientName, status?.status, status?.reason)
        if (status?.status != "OK") return base to null

        val format = pickFormat(response.streamingData?.adaptiveFormats.orEmpty(), maxKbps())
            ?: return base.copy(error = "No direct audio format") to null
        val url = format.url!!
        val headers = mapOf(HttpHeaders.UserAgent to client.userAgent)

        val probe = probe(url, headers, 0, PROBE_BYTES - 1)
        if (probe.status !in 200..299) {
            return base.copy(itag = format.itag, probeStatus = probe.status, error = probe.error ?: "Stream refused (HTTP ${probe.status})") to null
        }
        // A late range catches clients that only serve a ~1 MiB preview (measured by Echo Music).
        val length = format.contentLength?.toLongOrNull()
        val late = if (length != null && length > LATE_PROBE_OFFSET + 1024) probe(url, headers, LATE_PROBE_OFFSET, LATE_PROBE_OFFSET + 1023) else null
        val attempt = base.copy(itag = format.itag, probeStatus = probe.status, lateProbeStatus = late?.status)
        if (late != null && late.status !in 200..299) return attempt.copy(error = "Preview only (late range ${late.status ?: late.error})") to null

        val expiresIn = response.streamingData?.expiresInSeconds?.toLongOrNull() ?: DEFAULT_EXPIRY_S
        val details = response.videoDetails
        return attempt to ResolvedStream(
            videoId = videoId,
            url = url,
            itag = format.itag,
            mimeType = format.mimeType.substringBefore(';'),
            bitrate = format.bitrate,
            client = client.clientName,
            headers = headers,
            expiresAtMs = now() + (expiresIn - EXPIRY_MARGIN_S).coerceAtLeast(60) * 1000,
            loudnessDb = response.playerConfig?.audioConfig?.loudnessDb,
            title = details?.title,
            artist = details?.author,
        )
    }

    private data class Probe(val status: Int?, val error: String? = null)

    private suspend fun probe(url: String, headers: Map<String, String>, from: Long, to: Long): Probe = try {
        Probe(
            http.get(url) {
                headers.forEach { (k, v) -> header(k, v) }
                header(HttpHeaders.Range, "bytes=$from-$to")
            }.status.value,
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Probe(null, "Couldn't reach the stream server (${e.describe()})")
    }

    companion object {
        /** Must match the player's first request size so the probe tests what the player will ask for. */
        const val PROBE_BYTES = 512 * 1024L
        const val LATE_PROBE_OFFSET = 1_100_000L
        private const val DEFAULT_EXPIRY_S = 6 * 60 * 60L
        private const val EXPIRY_MARGIN_S = 5 * 60L

        /** Highest-bitrate original audio track with a direct URL; Opus wins ties (SPEC §3.2 research). */
        fun pickFormat(formats: List<PlayerResponse.Format>, maxKbps: Int = Int.MAX_VALUE): PlayerResponse.Format? {
            val audio = formats.filter { it.isAudio && it.url != null }
            val originals = audio.filter { it.isOriginal }.ifEmpty { audio }
            val best = compareBy<PlayerResponse.Format> { it.bitrate }.thenBy { if (it.isOpus) 1 else 0 }
            val capped = originals.filter { it.bitrate <= maxKbps.toLong() * 1000 }
            // Under the cap pick the best; if everything is above it, pick the smallest.
            return capped.maxWithOrNull(best) ?: originals.minByOrNull { it.bitrate }
        }
    }
}

/** Age-restricted or sign-in-only content. Not the bot check, which a new guest session can fix. */
private fun ResolveAttempt.isAgeOrSignInGate(): Boolean {
    if (playability != "LOGIN_REQUIRED" && playability != "AGE_CHECK_REQUIRED" && playability != "CONTENT_CHECK_REQUIRED") return false
    if (looksLikeBotCheck()) return false
    return true
}

private fun ResolveAttempt.looksLikeBotCheck() =
    playability == "LOGIN_REQUIRED" && reason?.contains("bot", ignoreCase = true) == true

private fun Throwable.describe() = Redact.text("${this::class.simpleName}: ${message ?: "no message"}")
