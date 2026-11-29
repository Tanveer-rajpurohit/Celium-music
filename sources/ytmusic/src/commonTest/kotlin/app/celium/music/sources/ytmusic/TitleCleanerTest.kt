package app.celium.music.sources.ytmusic

import kotlin.test.Test
import kotlin.test.assertEquals

class TitleCleanerTest {
    @Test
    fun stripsVideoNoise() {
        assertEquals("Babydoll", TitleCleaner.clean("Babydoll (Official Music Video)"))
        assertEquals("Anuel AA ft Cosculluela, Chris Jedi | LOS DIABLOS", TitleCleaner.clean("Anuel AA ft Cosculluela, Chris Jedi | LOS DIABLOS ( Visualizer ) | R.H.L.M 2").substringBefore(" | R.H.L.M"))
        assertEquals("Jadiya", TitleCleaner.clean("Jadiya『Official MV』"))
        assertEquals("Kesariya", TitleCleaner.clean("Kesariya [Lyric Video]"))
    }

    @Test
    fun keepsRealTitles() {
        assertEquals("Iris (Live)", TitleCleaner.clean("Iris (Live)"))
        assertEquals("part III.", TitleCleaner.clean("part III."))
        assertEquals("(Video)", TitleCleaner.clean("(Video)")) // never returns blank
    }
}
