package app.celium.music.ui.library

import app.celium.music.data.ListenBrainz
import app.celium.music.sources.ytmusic.ArtistRef
import app.celium.music.sources.ytmusic.MusicItem
import io.ktor.client.HttpClient
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ListenBrainzTest {
    private val lb = ListenBrainz(HttpClient()) { null }

    @Test fun countsFinishedOrHalfPlayedSongs() {
        assertTrue(lb.counts(10_000, 200, completed = true))
        assertTrue(lb.counts(100_000, 200, completed = false), "half of 200 s")
        assertTrue(lb.counts(240_000, 900, completed = false), "4 minutes of a long track")
        assertFalse(lb.counts(20_000, 200, completed = false))
    }

    @Test fun listenJsonHasArtistTrackAndTime() {
        val json = ListenBrainz.listenJson(MusicItem.Song("abc", "Song (Official Video)", listOf(ArtistRef("A", null)), albumTitle = "Al", durationSec = 200, thumbnailUrl = null), 1_700_000_000)
        assertTrue(json.contains("\"listened_at\":1700000000"))
        assertTrue(json.contains("\"artist_name\":\"A\""))
        assertTrue(json.contains("\"release_name\":\"Al\""))
    }
}
