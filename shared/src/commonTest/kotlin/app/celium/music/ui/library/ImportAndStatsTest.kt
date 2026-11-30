package app.celium.music.ui.library

import app.celium.music.data.PlayRecord
import app.celium.music.playlistIdFrom
import app.celium.music.sources.ytmusic.ArtistRef
import app.celium.music.sources.ytmusic.MusicItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ImportAndStatsTest {
    @Test fun playlistIdFromLinks() {
        assertEquals("PLabc_123", playlistIdFrom("https://music.youtube.com/playlist?list=PLabc_123&si=x"))
        assertEquals("OLAK5uy_xyz", playlistIdFrom("https://www.youtube.com/watch?v=dQw&list=OLAK5uy_xyz"))
        assertEquals("PLbare", playlistIdFrom("  PLbare "))
        assertNull(playlistIdFrom("https://music.youtube.com/watch?v=abc"))
        assertNull(playlistIdFrom("hello"))
    }

    @Test fun statsCountMinutesAndTopArtistsIgnoringSkips() {
        fun s(id: String, a: String) = MusicItem.Song(id, id, listOf(ArtistRef(a, null)), thumbnailUrl = null)
        val plays = listOf(
            PlayRecord(s("1", "A"), 0, 180_000, true, false),
            PlayRecord(s("1", "A"), 1, 180_000, true, false),
            PlayRecord(s("2", "B"), 2, 120_000, true, false),
            PlayRecord(s("3", "C"), 3, 5_000, false, true),
        )
        val st = listeningStats(plays)
        assertEquals(8, st.minutes)
        assertEquals(3, st.plays)
        assertEquals("A" to 2, st.topArtists.first())
        assertEquals("1", st.topSongs.first().first.videoId)
    }
}
