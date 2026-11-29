package app.celium.music.sources.spotify

import kotlin.test.Test
import kotlin.test.assertNotNull

class ModuleSmokeTest {
    @Test
    fun moduleLoads() {
        assertNotNull(SpotifyImport)
    }
}
