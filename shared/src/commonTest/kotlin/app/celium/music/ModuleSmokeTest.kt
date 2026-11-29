package app.celium.music

import app.celium.music.sources.lyrics.LyricsProviders
import kotlin.test.Test
import kotlin.test.assertEquals

class ModuleSmokeTest {
    @Test
    fun sharedSeesSources() {
        assertEquals("lrclib", LyricsProviders.order.first())
    }
}
