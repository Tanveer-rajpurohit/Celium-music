package app.celium.music.recommend

import app.celium.music.data.PlayRecord
import app.celium.music.recommend.FeedRanker.Candidate
import app.celium.music.recommend.FeedRanker.Source
import app.celium.music.sources.ytmusic.ArtistRef
import app.celium.music.sources.ytmusic.MusicItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FeedRankerTest {
    private val day = 86_400_000L
    private val now = 400 * day
    private fun song(id: String, artist: String) = MusicItem.Song(id, "T$id", listOf(ArtistRef(artist, null)), thumbnailUrl = null)
    private fun play(s: MusicItem.Song, ago: Long, completed: Boolean = true, skipped: Boolean = false) = PlayRecord(s, now - ago, if (completed) 200_000 else 5_000, completed, skipped)

    @Test fun favouriteArtistOutranksTrending() {
        val p = FeedRanker.Profile.build(emptyList(), emptyList(), listOf("Sidhu Moose Wala"), now)
        val fav = Candidate(song("a", "Sidhu Moose Wala"), Source.Trending)
        val other = Candidate(song("b", "Someone"), Source.Trending)
        assertTrue(FeedRanker.score(fav, p) > FeedRanker.score(other, p))
    }

    @Test fun justPlayedAndSkippedSongsSink() {
        val a = song("a", "A"); val b = song("b", "B"); val c = song("c", "C")
        val plays = listOf(play(a, 1_000), play(b, 3 * day, completed = false, skipped = true), play(b, 2 * day, completed = false, skipped = true))
        val p = FeedRanker.Profile.build(plays, emptyList(), emptyList(), now)
        val ranked = FeedRanker.rank(listOf(a, b, c).map { Candidate(it, Source.LanguageMix) }, p, 3)
        assertEquals("c", ranked.first().videoId)
    }

    @Test fun oneArtistCannotTakeOverTheShelf() {
        val p = FeedRanker.Profile.build(emptyList(), emptyList(), listOf("A"), now)
        val cands = (1..8).map { Candidate(song("a$it", "A"), Source.Favourite) } + (1..4).map { Candidate(song("o$it", "O$it"), Source.Trending) }
        val top = FeedRanker.rank(cands, p, 8)
        assertTrue(top.count { it.artists.first().name == "A" } < 8)
        assertFalse(top.windowed(3).any { w -> w.all { it.artists.first().name == "A" } }, "three in a row: $top")
    }

    @Test fun duplicatesFromSeveralSourcesAppearOnce() {
        val s = song("x", "X")
        val ranked = FeedRanker.rank(listOf(Candidate(s, Source.Chart), Candidate(s, Source.Favourite)), FeedRanker.Profile.EMPTY, 5)
        assertEquals(1, ranked.size)
    }

    @Test fun jitterIsStableWithinADayAndChangesAcrossDays() {
        assertEquals(FeedRanker.jitter("v", 10), FeedRanker.jitter("v", 10))
        assertTrue(FeedRanker.jitter("v", 10) != FeedRanker.jitter("v", 11))
        assertTrue(FeedRanker.jitter("v", 10) in 0.0..1.0)
    }
}
