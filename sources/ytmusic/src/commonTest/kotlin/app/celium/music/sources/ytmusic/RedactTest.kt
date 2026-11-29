package app.celium.music.sources.ytmusic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class RedactTest {
    @Test
    fun redactsSecretQueryParams() {
        val url = "https://rr1---sn-abc.googlevideo.com/videoplayback?expire=1&itag=251&sig=SECRET&pot=TOKEN&n=NNN"
        assertEquals(
            "https://rr1---sn-abc.googlevideo.com/videoplayback?expire=1&itag=251&sig=REDACTED&pot=REDACTED&n=REDACTED",
            Redact.url(url),
        )
    }

    @Test
    fun redactsCookiesAndAuthInText() {
        val out = Redact.text("cookie: SAPISID=abc123; HSID=xyz Authorization: SAPISIDHASH 17_deadbeef")
        listOf("abc123", "xyz", "deadbeef").forEach { assertFalse(it in out, "leaked $it") }
    }
}
