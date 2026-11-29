package app.celium.music.sources.lyrics

import kotlin.test.Test
import kotlin.test.assertNotNull

class ModuleSmokeTest {
    @Test
    fun moduleLoads() {
        assertNotNull(LyricsProviders)
    }
}
