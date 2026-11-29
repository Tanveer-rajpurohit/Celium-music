package app.celium.music.sources.ytmusic

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MusicQualityTest {
    private fun page(name: String) = BrowseParser.parsePage(javaClass.getResource("/fixtures/$name")!!.readText())

    @Test
    fun radioFromDataCentreIsAllUploadsAndGetsDropped() {
        // The recorded radio is all UGC from personal channels: none of it should autoplay.
        val radio = RadioParser.parse(javaClass.getResource("/fixtures/radio_next.json")!!.readText())
        assertTrue(radio.isNotEmpty())
        assertTrue(radio.none { RadioParser.isAutoplayable(it) })
    }

    @Test
    fun noiseTitlesAreRejected() {
        fun s(t: String) = MusicItem.Song("x", t, emptyList(), thumbnailUrl = null, isOfficial = true)
        assertFalse(MusicQuality.isGoodMusic(s("Kesariya (Slowed + Reverb)")))
        assertFalse(MusicQuality.isGoodMusic(s("Funny reaction #shorts")))
        assertFalse(MusicQuality.isGoodMusic(s("Tum Hi Ho 8D Audio")))
        assertTrue(MusicQuality.isGoodMusic(s("Tum Hi Ho")))
        assertFalse(MusicQuality.isGoodMusic(s("Prahaar (Full Album) | Rajkummar Rao")))
        assertFalse(MusicQuality.isGoodMusic(s("Winky Wednesday | Punjabi Songs Collection")))
        assertFalse(MusicQuality.isGoodMusic(s("I'm Better Now - Skit")))
        assertFalse(MusicQuality.isGoodMusic(s("Jatt Da Muqabala (Lo-fi Mix)")))
        assertFalse(MusicQuality.isGoodMusic(s("Shahid Kapoor Mashup")))
        assertFalse(MusicQuality.isGoodMusic(MusicItem.Song("x", "Tum Hi Ho", emptyList(), thumbnailUrl = null, isOfficial = false)))
    }

    @Test
    fun feedSongsAreAllOfficial() = runTest {
        val recorded = mapOf("FEmusic_explore" to "explore.json", "FEmusic_charts" to "charts.json", "FEmusic_new_releases" to "new_releases.json")
        val last = DefaultFeed(browse = { ref ->
            recorded[ref.browseId]?.let(::page) ?: if (ref.browseId.startsWith("VL")) page("playlist_chart.json") else throw BrowseException(404, "x")
        }).load().toList().last()
        val songs = last.shelves.flatMap { it.items }.filterIsInstance<MusicItem.Song>()
        assertTrue(songs.isNotEmpty(), "feed still has songs after filtering")
        assertTrue(songs.all { it.isOfficial })
    }
}
