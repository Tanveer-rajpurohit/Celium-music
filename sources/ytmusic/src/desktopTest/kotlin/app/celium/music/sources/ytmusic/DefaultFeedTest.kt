package app.celium.music.sources.ytmusic

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DefaultFeedTest {
    private fun page(name: String) = BrowseParser.parsePage(javaClass.getResource("/fixtures/$name")!!.readText())

    private val recorded = mapOf(
        "FEmusic_explore" to "explore.json",
        "FEmusic_charts" to "charts.json",
        "FEmusic_new_releases" to "new_releases.json",
    )

    private val fakeBrowse: suspend (BrowseRef) -> BrowsePage = { ref ->
        when {
            ref.browseId in recorded -> page(recorded.getValue(ref.browseId))
            ref.browseId.startsWith("VL") -> page("playlist_chart.json")
            else -> throw BrowseException(404, "not found") // new_releases_albums / moods 404 from this IP
        }
    }

    @Test
    fun feedFromRecordedGuestPages() = runTest {
        val snapshots = DefaultFeed(fakeBrowse).load().toList()
        val last = snapshots.last()
        assertTrue(!last.loading)
        val kinds = last.shelves.map { it.kind }
        assertEquals(FeedKind.Hero, kinds.first())
        listOf(FeedKind.QuickPicks, FeedKind.TopSongs, FeedKind.Charts, FeedKind.TopArtists, FeedKind.MusicVideos).forEach {
            assertTrue(it in kinds, "missing $it in $kinds")
        }
        // Optional pages that 404 don't show as errors; required ones loaded fine.
        assertTrue(last.sources.all { it.error == null }, last.sources.toString())
    }

    @Test
    fun shelvesAppearProgressively() = runTest {
        val snapshots = DefaultFeed(fakeBrowse).load().toList()
        assertTrue(snapshots.first().shelves.isEmpty() && snapshots.first().loading)
        assertTrue(snapshots.size >= 4, "expected several snapshots, got ${snapshots.size}")
    }

    @Test
    fun noDuplicateSongsAcrossShelves() = runTest {
        val last = DefaultFeed(fakeBrowse).load().toList().last()
        val keys = last.shelves.flatMap { s -> s.items.map { it.key } }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun noArtistMoreThanTwiceInARow() = runTest {
        val last = DefaultFeed(fakeBrowse).load().toList().last()
        last.shelves.forEach { shelf ->
            val names = shelf.items.filterIsInstance<MusicItem.Song>().map { it.artists.firstOrNull()?.name }
            names.windowed(3).forEach { w -> assertTrue(!(w[0] != null && w[0] == w[1] && w[1] == w[2]), "${shelf.title}: $w") }
        }
    }

    @Test
    fun requiredSourceFailureIsReportedPerSource() = runTest {
        val last = DefaultFeed(browse = { ref -> if (ref.browseId == "FEmusic_charts") throw BrowseException(500, "boom") else fakeBrowse(ref) }).load().toList().last()
        val charts = last.sources.first { it.id == DefaultFeed.CHARTS }
        assertNotNull(charts.error)
        assertTrue(last.shelves.any { it.kind == FeedKind.QuickPicks }, "other shelves still shown")
    }

    @Test
    fun noArtistMoreThanThreeTimesPerShelf() = runTest {
        val last = DefaultFeed(fakeBrowse).load().toList().last()
        last.shelves.forEach { shelf ->
            val counts = shelf.items.filterIsInstance<MusicItem.Song>().groupingBy { it.artists.firstOrNull()?.name }.eachCount()
            counts.forEach { (artist, n) -> if (artist != null) assertTrue(n <= 3, "${shelf.title}: $artist x$n") }
        }
    }

    @Test
    fun topChartAvoidsLiveAndGenreCharts() {
        val chart = DefaultFeed.topChartPlaylist(page("charts.json"))
        assertNotNull(chart)
        assertTrue("live" !in chart.title.lowercase(), chart.title)
        assertTrue(chart.title.startsWith("Daily Top Music Videos"), chart.title)
    }

    @Test
    fun limitArtistRunsReorders() {
        fun s(id: String, a: String) = MusicItem.Song(id, id, listOf(ArtistRef(a, null)), thumbnailUrl = null)
        val out = DefaultFeed.limitArtistRuns(listOf(s("1", "A"), s("2", "A"), s("3", "A"), s("4", "B")))
        assertEquals(listOf("1", "2", "4", "3"), out.map { it.videoId })
    }
}
