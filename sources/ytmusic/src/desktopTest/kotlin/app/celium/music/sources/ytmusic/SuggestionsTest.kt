package app.celium.music.sources.ytmusic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SuggestionsTest {
    @Test fun parsesRecordedSuggestions() {
        val s = parseSuggestions(javaClass.getResource("/fixtures/suggestions_sidhu.json")!!.readText())
        assertTrue(s.size >= 5)
        assertTrue("sidhu moose wala" in s)
        assertEquals(s.size, s.toSet().size)
    }
}
