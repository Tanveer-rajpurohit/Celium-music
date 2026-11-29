package app.celium.music.sources.ytmusic

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LanguageMixesTest {
    private fun page(name: String) = BrowseParser.parsePage(javaClass.getResource("/fixtures/$name")!!.readText())

    private class MemCache : ArtistIdCache {
        val map = mutableMapOf<String, String>()
        override suspend fun get(name: String) = map[name]
        override suspend fun put(name: String, id: String) { map[name] = id }
    }

    @Test
    fun hindiMixFromArtistPageIsOfficialAndStudio() = runTest {
        val cache = MemCache()
        var searches = 0
        val mixes = LanguageMixes(
            browse = { page("artist_arijit.json") },
            search = { searches++; page("search_arijit.json") },
            ids = cache,
            daySeed = { 0 },
        )
        val hindi = Languages.byCode("hi")!!
        val songs = mixes.mix(hindi, artistsPerMix = 1)
        assertTrue(songs.size >= 4, "got ${songs.size}")
        assertTrue(songs.all { it.isOfficial })
        assertTrue(songs.none { it.title.contains("live", true) })
        assertEquals("UCDxKh1gFWeYsqePvgVzmPoQ", cache.map["Arijit Singh"])
        mixes.mix(hindi, artistsPerMix = 1)
        assertEquals(1, searches, "artist id looked up once, then cached")
    }

    @Test
    fun indiaDefaultsToHindiPunjabiEnglish() =
        assertEquals(listOf("hi", "pa", "en"), Languages.defaultsFor("in").map { it.code })

    @Test
    fun feedShowsLanguageMixNearTop() = runTest {
        val mixes = LanguageMixes({ page("artist_arijit.json") }, { page("search_arijit.json") }, MemCache(), { 0 })
        val recorded = mapOf("FEmusic_explore" to "explore.json", "FEmusic_charts" to "charts.json")
        val feed = DefaultFeed(
            browse = { ref -> recorded[ref.browseId]?.let(::page) ?: if (ref.browseId.startsWith("VL")) page("playlist_chart.json") else throw BrowseException(404, "x") },
            mixes = mixes,
            languages = { listOf(Languages.byCode("hi")!!) },
        )
        val last = feed.load().toList().last()
        val kinds = last.shelves.map { it.kind }
        assertTrue(FeedKind.LanguageMix in kinds, kinds.toString())
        assertTrue(kinds.indexOf(FeedKind.LanguageMix) <= 3, "mix should be near the top: $kinds")
        assertEquals("Hindi hits", last.shelves.first { it.kind == FeedKind.LanguageMix }.title)
        assertTrue(feed.lastSongs.isNotEmpty())
    }
}
