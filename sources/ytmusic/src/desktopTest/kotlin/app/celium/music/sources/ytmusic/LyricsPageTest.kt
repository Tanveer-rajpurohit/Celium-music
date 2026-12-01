package app.celium.music.sources.ytmusic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LyricsPageTest {
    @Test fun findsLyricsIdInRealNextResponse() {
        val next = javaClass.getResource("/fixtures/radio_next.json")!!.readText()
        assertEquals("MPLYt_rcD0oWKILiz", lyricsBrowseId(next))
    }

    @Test fun parsesTextAndCredit() {
        val json = """{"contents":{"sectionListRenderer":{"contents":[{"musicDescriptionShelfRenderer":{"description":{"runs":[{"text":"Line one\nLine two"}]},"footer":{"runs":[{"text":"Source: LyricFind"}]}}}]}}}"""
        assertEquals("Line one\nLine two" to "Source: LyricFind", parseLyricsPage(json))
    }

    @Test fun noShelfMeansNoLyrics() = assertNull(parseLyricsPage("""{"contents":{"sectionListRenderer":{"contents":[]}}}"""))
}
