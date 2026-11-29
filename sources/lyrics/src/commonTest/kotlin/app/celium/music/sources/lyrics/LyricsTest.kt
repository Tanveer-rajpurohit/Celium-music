package app.celium.music.sources.lyrics

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class LyricsTest {
    @Test fun parsesLrc() {
        val lines = LrcParser.parse("[ar:Someone]\n[00:12.50] First\n[00:15.00][01:15.00] Chorus\n[00:20] Third")
        assertEquals(listOf(12_500L, 15_000L, 20_000L, 75_000L), lines.map { it.timeMs })
        assertEquals("Chorus", lines[1].text)
    }

    @Test fun lineAtPosition() {
        val l = Lyrics.Synced(LrcParser.parse("[00:01.00]a\n[00:05.00]b\n[00:09.00]c"), "t")
        assertEquals(-1, l.lineAt(500)); assertEquals(0, l.lineAt(1_000)); assertEquals(1, l.lineAt(8_999)); assertEquals(2, l.lineAt(60_000))
    }

    @Test fun cleansTitles() {
        assertEquals("Kesariya", LrcLib.cleanTitle("Kesariya (From \"Brahmastra\") [Official Video]"))
        assertEquals("Tum Hi Ho", LrcLib.cleanTitle("Tum Hi Ho - Aashiqui 2"))
    }

    @Test fun exactMatchThenSearchFallback() = runTest {
        val engine = MockEngine { req ->
            when {
                req.url.encodedPath.endsWith("/api/get") -> respondError(HttpStatusCode.NotFound)
                else -> respond("""[{"trackName":"X","duration":300,"syncedLyrics":null,"plainLyrics":"wrong"},
                    {"trackName":"X","duration":201,"syncedLyrics":"[00:01.00] hello"}]""", headers = headersOf("Content-Type", "application/json"))
            }
        }
        val l = LrcLib(HttpClient(engine)).find("X", "Y", 200)
        assertIs<Lyrics.Synced>(l)
        assertEquals("hello", l.lines.single().text)
    }

    @Test fun instrumental() = runTest {
        val engine = MockEngine { respond("""{"instrumental":true}""", headers = headersOf("Content-Type", "application/json")) }
        assertIs<Lyrics.Instrumental>(LrcLib(HttpClient(engine)).find("X", "Y", null))
    }
}
