package app.celium.music.feed

import app.celium.music.data.LibraryRepository
import app.celium.music.data.SettingsStore
import app.celium.music.data.createDesktopDatabase
import app.celium.music.sources.ytmusic.ArtistRef
import app.celium.music.sources.ytmusic.BrowsePage
import app.celium.music.sources.ytmusic.BrowseRef
import app.celium.music.sources.ytmusic.DefaultFeed
import app.celium.music.sources.ytmusic.FeedKind
import app.celium.music.sources.ytmusic.LanguageMixes
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.sources.ytmusic.Shelf
import app.celium.music.sources.ytmusic.ShelfLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlin.test.assertEquals
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.CompletableDeferred
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue

/** A rebuild that can't reach YouTube Music must never replace the feed with history only. */
class HomeFeedTest {
    private val db = createDesktopDatabase(Files.createTempFile("celium-feed", ".db").toFile().apply { delete(); deleteOnExit() })
    private val settings = SettingsStore(db, Dispatchers.IO)
    private var clock = 100L * 86_400_000L
    private val library = LibraryRepository(db, Dispatchers.IO) { clock++ }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var online = true

    private fun song(id: String) = MusicItem.Song(id, "Song $id", listOf(ArtistRef("Artist ${id.last()}", "UC$id")), thumbnailUrl = null)
    private val page = BrowsePage(null, null, null, listOf(Shelf("Trending", (1..12).map { song("t$it") }, ShelfLayout.Carousel)))
    /** Artist pages (personal mixes) wait for this; guest pages don't. */
    private var artistPagesOpen = CompletableDeferred(Unit)
    private val browse: suspend (BrowseRef) -> BrowsePage = { ref ->
        if (!online) throw IllegalStateException("offline")
        if (ref.browseId.startsWith("UC")) artistPagesOpen.await()
        page
    }

    private fun feed() = HomeFeed(
        defaultFeed = DefaultFeed(browse),
        mixes = LanguageMixes(browse, { throw IllegalStateException("offline") }, settings.artistIds) { 0 },
        settings = settings, library = library, radio = { emptyList() }, scope = scope, now = { clock }, retryDelayMs = 5,
    )

    private fun hasFeed(f: HomeFeed) = f.state.value.shelves.any { it.kind !in setOf(FeedKind.RecentlyPlayed, FeedKind.OnRepeat, FeedKind.Rediscover) }

    @Test fun offlineRebuildKeepsTheFeedAndTheSavedCopy() = runBlocking {
        repeat(5) { library.recordPlay(song("h$it"), clock, 200_000, completed = true, reason = "user") }
        val first = feed()
        first.rebuild()
        assertTrue(hasFeed(first), "online build has guest shelves")

        online = false
        first.invalidate()
        first.rebuild()
        assertTrue(hasFeed(first), "offline rebuild falls back to the last good pages")

        // A fresh start while offline: an error with Retry, never a history-only page.
        val restarted = feed()
        restarted.rebuild()
        assertTrue(restarted.state.value.shelves.isEmpty(), "history alone is not published as a feed")
        assertTrue(restarted.state.value.error != null)
    }

    @Test fun slowPersonalMixesDontHoldBackHome() = runBlocking {
        settings.setFavouriteArtists(listOf("Artist A"))
        settings.artistIds.put("Artist A", "UCartistA")
        artistPagesOpen = CompletableDeferred()
        val f = feed()
        val build = scope.launch { f.rebuild() }
        withTimeout(5_000) { while (f.state.value.shelves.isEmpty()) delay(10) }
        assertTrue(hasFeed(f) && f.state.value.loading, "guest shelves show while personal mixes still load")
        val early = f.state.value.shelves.first { it.kind == FeedKind.QuickPicks }.items

        artistPagesOpen.complete(Unit)
        build.join()
        assertTrue(!f.state.value.loading, "full feed published once mixes finish")
        val after = f.state.value.shelves.first { it.kind == FeedKind.QuickPicks }.items
        assertEquals(early, after, "Quick picks already on screen don't jump when the full feed lands")
    }
}
