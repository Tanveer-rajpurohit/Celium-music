package app.celium.music.recommend

import app.celium.music.data.PlayRecord
import app.celium.music.sources.ytmusic.ArtistRef
import app.celium.music.sources.ytmusic.MusicItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecommenderTest {
    private val day = 86_400_000L
    private val now = 1_000 * day
    private fun s(id: String, artist: String) = MusicItem.Song(id, id, listOf(ArtistRef(artist, null)), thumbnailUrl = null)
    private fun play(song: MusicItem.Song, daysAgo: Long, done: Boolean = true, skipped: Boolean = false) =
        PlayRecord(song, now - daysAgo * day, if (done) 200_000 else 10_000, done, skipped)

    @Test fun decayHalvesEveryThirtyDays() {
        assertEquals(1.0, Recommender.decay(0), 1e-9)
        assertEquals(0.5, Recommender.decay(30 * day), 1e-6)
    }

    @Test fun skipsLowerAffinity() {
        val a = s("a", "A"); val b = s("b", "B")
        val aff = Recommender.affinity(listOf(play(a, 1), play(b, 1, done = false, skipped = true)), emptyList(), now)
        assertTrue(aff.tracks.getValue("a") > 0 && aff.tracks.getValue("b") < 0)
    }

    @Test fun quickPicksMixFavouritesAndNewFromLikedArtists() {
        val fav = s("fav", "Arijit")
        val plays = List(5) { play(fav, 3L + it) }
        val candidates = listOf(s("new1", "Arijit"), s("other", "Someone"), s("fav", "Arijit"))
        val aff = Recommender.affinity(plays, emptyList(), now)
        val picks = Recommender.quickPicks(aff, plays, candidates, now)
        assertEquals("fav", picks.first().videoId)
        assertTrue(picks.indexOfFirst { it.videoId == "new1" } < picks.indexOfFirst { it.videoId == "other" }, "liked artist's new song ranks higher")
    }

    @Test fun onRepeatAndRediscover() {
        val hit = s("hit", "X"); val old = s("old", "Y")
        val plays = List(3) { play(hit, 2L + it) } + List(4) { play(old, 90L + it) }
        assertEquals(listOf("hit"), Recommender.onRepeat(plays, now).map { it.videoId })
        assertEquals(listOf("old"), Recommender.rediscover(plays, now).map { it.videoId })
    }
}
