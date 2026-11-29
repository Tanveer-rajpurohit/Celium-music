package app.celium.music.sources.ytmusic

import kotlin.test.Test
import kotlin.test.assertNotNull

class ModuleSmokeTest {
    @Test
    fun moduleLoads() {
        assertNotNull(YtMusicSource)
    }
}
