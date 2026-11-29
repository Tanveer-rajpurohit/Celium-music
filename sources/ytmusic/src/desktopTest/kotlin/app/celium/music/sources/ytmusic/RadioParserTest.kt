package app.celium.music.sources.ytmusic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RadioParserTest {
    private val json = javaClass.getResource("/fixtures/radio_next.json")!!.readText()

    @Test
    fun parsesRecordedRadio() {
        val songs = RadioParser.parse(json)
        assertTrue(songs.size >= 20, "got ${songs.size}")
        assertEquals("aAkMkVFwAoo", songs.first().videoId) // radio starts with the seed song
        assertTrue(songs.all { it.artists.isNotEmpty() && it.durationSec != null })
    }

    @Test
    fun autoplaySkipsMixesAndCompilations() {
        fun s(title: String, sec: Int?) = MusicItem.Song("x", title, emptyList(), durationSec = sec, thumbnailUrl = null)
        assertTrue(RadioParser.isAutoplayable(s("Kesariya", 173)))
        assertFalse(RadioParser.isAutoplayable(s("Best of Arijit Singh Jukebox", 200)))
        assertFalse(RadioParser.isAutoplayable(s("Arijit Singh Mashup 2024", 300)))
        assertFalse(RadioParser.isAutoplayable(s("Some song", 3600)))
    }
}
