package app.celium.music.sources.ytmusic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ContinuationTest {
    private fun track(id: String) = """{"musicResponsiveListItemRenderer":{"flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Song $id","navigationEndpoint":{"watchEndpoint":{"videoId":"$id"}}}]}}},{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Artist","navigationEndpoint":{"browseEndpoint":{"browseId":"UCx","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_ARTIST"}}}}}]}}}],"playlistItemData":{"videoId":"$id"}}}"""

    @Test fun newStyleContinuationGivesItemsAndNextToken() {
        val json = """{"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[${track("a1")},${track("a2")},{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"NEXT"}}}}]}}]}"""
        val (items, next) = BrowseParser.parseContinuation(json)
        assertEquals(listOf("a1", "a2"), items.filterIsInstance<MusicItem.Song>().map { it.videoId })
        assertEquals("NEXT", next)
    }

    @Test fun oldStyleLastPageHasNoToken() {
        val json = """{"continuationContents":{"musicPlaylistShelfContinuation":{"contents":[${track("b1")}]}}}"""
        val (items, next) = BrowseParser.parseContinuation(json)
        assertEquals(1, items.size)
        assertNull(next)
    }
}
