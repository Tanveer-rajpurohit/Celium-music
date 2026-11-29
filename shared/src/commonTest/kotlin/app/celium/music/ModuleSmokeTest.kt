package app.celium.music

import app.celium.music.sources.lyrics.LrcParser
import kotlin.test.Test
import kotlin.test.assertEquals

class ModuleSmokeTest {
    @Test
    fun sharedSeesSources() {
        assertEquals(1, LrcParser.parse("[00:01.00] hi").size)
    }
}
