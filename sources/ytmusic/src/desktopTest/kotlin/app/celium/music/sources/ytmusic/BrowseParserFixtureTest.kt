package app.celium.music.sources.ytmusic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Parses real guest responses recorded on 2026-11-29 (src/desktopTest/resources/fixtures). */
class BrowseParserFixtureTest {
    private fun fixture(name: String) =
        requireNotNull(javaClass.getResource("/fixtures/$name")) { "missing fixture $name" }.readText()

    @Test
    fun explorePageHasTrendingSongsAndVideos() {
        val page = BrowseParser.parsePage(fixture("explore.json"))
        val titles = page.shelves.map { it.title }
        assertTrue("Trending" in titles, "shelves: $titles")
        val trending = page.shelves.first { it.title == "Trending" }
        assertTrue(trending.items.size >= 10)
        val song = trending.items.first() as MusicItem.Song
        assertEquals(11, song.videoId.length)
        assertTrue(song.artists.isNotEmpty(), "artists missing for ${song.title}")
        assertNotNull(song.thumbnailUrl)
        assertNotNull(trending.more, "Trending links to its playlist")
    }

    @Test
    fun podcastEpisodesAreDropped() {
        val page = BrowseParser.parsePage(fixture("explore.json"))
        // "Popular episodes" uses musicMultiRowListItemRenderer, which we don't parse, so the shelf disappears.
        assertTrue(page.shelves.none { it.title.contains("episodes", ignoreCase = true) })
    }

    @Test
    fun chartsPageHasChartPlaylistsAndArtists() {
        val page = BrowseParser.parsePage(fixture("charts.json"))
        val video = page.shelves.first { it.title == "Video charts" }
        assertTrue(video.items.all { it is MusicItem.Playlist })
        val artists = page.shelves.first { it.title == "Top artists" }
        assertTrue(artists.items.size >= 20 && artists.items.all { it is MusicItem.Artist })
    }

    @Test
    fun chartPlaylistTracksHaveDurationAndArtists() {
        val page = BrowseParser.parsePage(fixture("playlist_chart.json"))
        val tracks = page.shelves.flatMap { it.items }.filterIsInstance<MusicItem.Song>()
        assertEquals(100, tracks.size)
        assertTrue(tracks.count { it.durationSec != null } > 90)
        assertTrue(tracks.first().artists.isNotEmpty())
        assertNotNull(page.title, "playlist header title")
    }

    @Test
    fun newReleasesParse() {
        val page = BrowseParser.parsePage(fixture("new_releases.json"))
        assertTrue(page.shelves.isNotEmpty())
        assertTrue(page.shelves.first().items.size >= 10)
    }

    @Test
    fun searchHasTopResultAndSongs() {
        val page = BrowseParser.parsePage(fixture("search_arijit.json"))
        val all = page.shelves.flatMap { it.items }
        assertTrue(all.any { it is MusicItem.Artist && it.title.contains("Arijit", ignoreCase = true) }, page.shelves.map { it.title }.toString())
        assertTrue(all.count { it is MusicItem.Song } >= 3)
        assertEquals("Top result", page.shelves.first().title)
        assertTrue(page.shelves.any { it.title == "Results" && it.items.size > 5 })
    }

    @Test
    fun searchDropsEpisodesPodcastsAndProfiles() {
        val all = BrowseParser.parsePage(fixture("search_arijit.json")).shelves.flatMap { it.items }
        assertTrue(all.none { it.title.startsWith("Arijit Rekha Jodi") }, "episode kept")
        assertTrue(all.none { it.title == "Arjit sing singing career" }, "podcast kept")
        assertTrue(all.none { it.title == "Silent_listenerr" }, "user profile kept")
    }

    @Test
    fun guestHomeHasNoMusicShelvesHere() {
        // From a data-centre IP the guest home is podcasts + a taste builder; the feed must not rely on it.
        val page = BrowseParser.parsePage(fixture("home_guest.json"))
        assertTrue(page.shelves.all { s -> s.items.none { it is MusicItem.Song } })
    }

    @Test
    fun durationParsing() {
        assertEquals(243, BrowseParser.parseDuration("4:03"))
        assertEquals(3723, BrowseParser.parseDuration("1:02:03"))
        assertEquals(null, BrowseParser.parseDuration("5.4M views"))
    }
}
