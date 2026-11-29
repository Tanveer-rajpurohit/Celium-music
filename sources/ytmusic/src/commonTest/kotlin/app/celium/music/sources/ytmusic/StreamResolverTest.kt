package app.celium.music.sources.ytmusic

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class StreamResolverTest {
    private fun ok(itag: Int = 251) = """{"playabilityStatus":{"status":"OK"},
      "streamingData":{"expiresInSeconds":"21540","adaptiveFormats":[
        {"itag":140,"url":"https://rr1.googlevideo.com/videoplayback?itag=140","mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","bitrate":130000,"contentLength":"4000000"},
        {"itag":$itag,"url":"https://rr1.googlevideo.com/videoplayback?itag=$itag","mimeType":"audio/webm; codecs=\"opus\"","bitrate":140000,"contentLength":"4000000"},
        {"itag":137,"url":"https://rr1.googlevideo.com/v","mimeType":"video/mp4","bitrate":4000000}]},
      "videoDetails":{"videoId":"abc","title":"Song","author":"Artist"},
      "playerConfig":{"audioConfig":{"loudnessDb":-3.5}}}"""
    private fun unplayable(reason: String, status: String = "UNPLAYABLE") = """{"playabilityStatus":{"status":"$status","reason":"$reason"}}"""

    private val requests = mutableListOf<HttpRequestData>()
    private fun clientOf(req: HttpRequestData): String? =
        ((req.body as? TextContent)?.text ?: (req.body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString())
            ?.let { Regex("\"clientName\":\"(\\w+)\"").find(it)?.groupValues?.get(1) }

    private fun resolver(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): Pair<StreamResolver, FakeGuestSessionStore> {
        val store = FakeGuestSessionStore()
        var n = 0
        val sessions = GuestSessionManager(store, { "CgtVisitor${++n}aaaaaaaaaaaaaaaa" }, { 0L })
        val http = createGuestHttpClient(MockEngine { req -> requests += req; handler(req) })
        return StreamResolver(http, sessions, { 0L }) to store
    }

    @Test
    fun picksFirstWorkingClientAndBestOpus() = runTest {
        val (r, _) = resolver { req ->
            when {
                req.url.host.contains("googlevideo") -> respond("", HttpStatusCode.PartialContent)
                clientOf(req) == "VISIONOS" -> respond(unplayable("This video is not available"))
                else -> respond(ok())
            }
        }
        val result = assertIs<ResolveResult.Success>(r.resolve("abc"))
        assertEquals("ANDROID_VR", result.stream.client)
        assertEquals(251, result.stream.itag)
        assertEquals("audio/webm", result.stream.mimeType)
        assertEquals(-3.5, result.stream.loudnessDb)
        assertEquals(2, result.attempts.size)
        assertTrue(result.stream.headers.containsKey(HttpHeaders.UserAgent))
    }

    @Test
    fun probeFailureMovesToNextClient() = runTest {
        val (r, _) = resolver { req ->
            when {
                req.url.host.contains("googlevideo") && req.url.parameters["itag"] == "251" && requests.count { it.url.host.contains("googlevideo") } <= 1 ->
                    respond("", HttpStatusCode.Forbidden)
                req.url.host.contains("googlevideo") -> respond("", HttpStatusCode.PartialContent)
                else -> respond(ok())
            }
        }
        val result = assertIs<ResolveResult.Success>(r.resolve("abc"))
        assertEquals(403, result.attempts.first().probeStatus)
        assertEquals("ANDROID_VR", result.stream.client)
    }

    @Test
    fun previewOnlyStreamIsRejected() = runTest {
        val (r, _) = resolver { req ->
            val range = req.headers[HttpHeaders.Range].orEmpty()
            when {
                req.url.host.contains("googlevideo") && range.startsWith("bytes=0-") -> respond("", HttpStatusCode.PartialContent)
                req.url.host.contains("googlevideo") -> respond("", HttpStatusCode.Forbidden)
                else -> respond(ok())
            }
        }
        val result = assertIs<ResolveResult.Failure>(r.resolve("abc"))
        assertTrue(result.attempts.all { it.error?.startsWith("Preview only") == true })
    }

    @Test
    fun botCheckRotatesSessionOnce() = runTest {
        var playerCalls = 0
        val (r, store) = resolver { req ->
            when {
                req.url.host.contains("googlevideo") -> respond("", HttpStatusCode.PartialContent)
                ++playerCalls == 1 -> respond(unplayable("Sign in to confirm you're not a bot", "LOGIN_REQUIRED"))
                else -> respond(ok())
            }
        }
        assertIs<ResolveResult.Success>(r.resolve("abc"))
        assertEquals(2, store.sessions.size)
        assertTrue(store.sessions.first().blockedAt != null)
    }

    @Test
    fun ageRestrictedNeedsSignIn() = runTest {
        val (r, _) = resolver { respond(unplayable("Sign in to confirm your age", "LOGIN_REQUIRED")) }
        val result = assertIs<ResolveResult.Failure>(r.resolve("abc"))
        assertTrue(result.needsSignIn)
        assertEquals(ClientConfig.GUEST_STREAM_CLIENTS.size, result.attempts.size)
    }

    @Test
    fun pageReloadIsNotMistakenForAgeGate() = runTest {
        val (r, _) = resolver { respond(unplayable("The page needs to be reloaded.")) }
        val result = assertIs<ResolveResult.Failure>(r.resolve("abc"))
        assertEquals(false, result.needsSignIn)
    }

    @Test
    fun unreachableStreamHostIsExplained() = runTest {
        val (r, _) = resolver { req ->
            if (req.url.host.contains("googlevideo")) throw IllegalStateException("403 from proxy") else respond(ok())
        }
        val result = assertIs<ResolveResult.Failure>(r.resolve("abc"))
        assertTrue(result.attempts.all { it.error?.startsWith("Couldn't reach the stream server") == true })
    }

    @Test
    fun allUnavailableIsPlainFailure() = runTest {
        val (r, _) = resolver { respond(unplayable("This video is not available")) }
        val result = assertIs<ResolveResult.Failure>(r.resolve("abc"))
        assertEquals(false, result.needsSignIn)
    }

    @Test
    fun playerRequestsNeverCarryCredentialsOrAccountId() = runTest {
        val (r, _) = resolver { respond(unplayable("x")) }
        r.resolve("abc")
        requests.forEach { req ->
            assertTrue(req.headers[HttpHeaders.Cookie] == null && req.headers[HttpHeaders.Authorization] == null)
            val body = (req.body as? TextContent)?.text ?: (req.body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString().orEmpty()
            assertTrue("onBehalfOfUser" !in body, "player body leaked account id")
            assertTrue("\"visitorData\"" in body)
        }
    }

    @Test
    fun pickFormatRespectsQualityCap() {
        val f = listOf(
            PlayerResponse.Format(251, "a", "audio/webm", 150_000), PlayerResponse.Format(140, "b", "audio/mp4", 130_000),
            PlayerResponse.Format(249, "c", "audio/webm", 60_000),
        )
        assertEquals(251, StreamResolver.pickFormat(f)?.itag)
        assertEquals(140, StreamResolver.pickFormat(f, 135)?.itag)
        assertEquals(249, StreamResolver.pickFormat(f, 72)?.itag)
        assertEquals(249, StreamResolver.pickFormat(f, 10)?.itag) // nothing under the cap: smallest
    }

    @Test
    fun pickFormatSkipsDubbedTracks() {
        val dubbed = PlayerResponse.Format(251, "u1", "audio/webm", 200000, audioTrack = PlayerResponse.AudioTrack("Spanish", false))
        val original = PlayerResponse.Format(140, "u2", "audio/mp4", 128000, audioTrack = PlayerResponse.AudioTrack("English", true))
        assertEquals(140, StreamResolver.pickFormat(listOf(dubbed, original))?.itag)
    }
}
