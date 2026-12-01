package app.celium.music.sources.ytmusic

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException

enum class FeedKind { Hero, QuickPicks, ForYou, OnRepeat, Rediscover, LanguageMix, NewReleases, TopSongs, CuratedPlaylists, Moods, Charts, TopArtists, MusicVideos, RecentlyPlayed, NewFromArtists, BecauseYouLike, DailyMix, DiscoverWeekly, TimeOfDay, YourYouTube }

@kotlinx.serialization.Serializable
data class FeedShelf(
    val kind: FeedKind,
    val title: String,
    val items: List<MusicItem>,
    val more: BrowseRef? = null,
    /** Stable id for lists (several LanguageMix shelves share a kind). */
    val id: String = kind.name,
    /** Short line under the title (e.g. a Daily Mix's artists). */
    val subtitle: String? = null,
)

/** One source page of the feed and whether it loaded. Errors are per source (F040). */
data class FeedSourceState(val id: String, val loading: Boolean, val error: String? = null)

data class FeedSnapshot(val shelves: List<FeedShelf>, val sources: List<FeedSourceState>) {
    val loading get() = sources.any { it.loading }
}

/**
 * The default Celium feed (SPEC §4): built only from guest pages, so it works with no account.
 * Pages are fetched in parallel; a new [FeedSnapshot] is emitted whenever one finishes, so
 * shelves appear as they become ready (F030).
 */
class DefaultFeed(
    private val browse: suspend (BrowseRef) -> BrowsePage,
    private val mixes: LanguageMixes? = null,
    private val languages: suspend () -> List<MusicLanguage> = { emptyList() },
    private val favouriteArtists: suspend () -> List<String> = { emptyList() },
) {
    /** Latest songs shown, used as an autoplay fallback when a radio has no official music. */
    var lastSongs: List<MusicItem.Song> = emptyList()
        private set

    fun load(): Flow<FeedSnapshot> = channelFlow {
        val pages = mutableMapOf<String, BrowsePage?>()
        val mixShelves = mutableMapOf<String, FeedShelf>()
        val states = SOURCES.associate { it.first to FeedSourceState(it.first, loading = true) }.toMutableMap()
        val lock = Mutex()
        val langs = runCatchingNonCancel { languages() }.getOrDefault(emptyList())
        langs.forEach { states["lang:${it.code}"] = FeedSourceState("lang:${it.code}", loading = true) }

        suspend fun emitNow() {
            val shelves = compose(pages, listOfNotNull(mixShelves["for_you"]) + langs.mapNotNull { mixShelves[it.code] })
            lastSongs = shelves.flatMap { it.items }.filterIsInstance<MusicItem.Song>()
            send(FeedSnapshot(shelves, states.values.toList()))
        }
        emitNow()

        val favs = runCatchingNonCancel { favouriteArtists() }.getOrDefault(emptyList())
        if (favs.isNotEmpty()) states["for_you"] = FeedSourceState("for_you", loading = true)
        coroutineScope {
            if (mixes != null && favs.isNotEmpty()) launch {
                val songs = runCatchingNonCancel { mixes.favourites(favs) }.getOrDefault(emptyList())
                lock.withLock {
                    if (songs.isNotEmpty()) mixShelves["for_you"] = FeedShelf(FeedKind.ForYou, "Made for you", songs, id = "for_you")
                    states["for_you"] = FeedSourceState("for_you", loading = false)
                    emitNow()
                }
            }
            if (mixes != null) langs.forEach { lang ->
                launch {
                    val songs = runCatchingNonCancel { mixes.mix(lang) }.getOrDefault(emptyList())
                    lock.withLock {
                        if (songs.isNotEmpty()) mixShelves[lang.code] = FeedShelf(FeedKind.LanguageMix, "${lang.label} hits", songs, id = "lang:${lang.code}")
                        states["lang:${lang.code}"] = FeedSourceState("lang:${lang.code}", loading = false)
                        emitNow()
                    }
                }
            }
            SOURCES.forEach { (id, ref, optional) ->
                launch {
                    val result = runCatchingNonCancel { browse(ref) }
                    lock.withLock {
                        pages[id] = result.getOrNull()
                        val error = result.exceptionOrNull()?.takeIf { !optional }?.let { describe(it) }
                        states[id] = FeedSourceState(id, loading = false, error = error)
                        emitNow()
                    }
                    // Top songs come from the first chart playlist, which we only know after charts load.
                    if (id == CHARTS) {
                        val chart = result.getOrNull()?.let(::topChartPlaylist) ?: return@launch
                        lock.withLock { states[TOP_SONGS] = FeedSourceState(TOP_SONGS, loading = true); emitNow() }
                        val top = runCatchingNonCancel { browse(chart.ref) }
                        lock.withLock {
                            pages[TOP_SONGS] = top.getOrNull()
                            states[TOP_SONGS] = FeedSourceState(TOP_SONGS, loading = false, error = top.exceptionOrNull()?.let(::describe))
                            emitNow()
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val EXPLORE = "explore"
        const val CHARTS = "charts"
        const val NEW_RELEASES = "new_releases"
        const val NEW_ALBUMS = "new_albums"
        const val MOODS = "moods"
        const val TOP_SONGS = "top_songs"

        /** id, page, optional (optional pages don't exist in every region and fail quietly). */
        val SOURCES = listOf(
            Triple(EXPLORE, BrowseRef("FEmusic_explore"), false),
            Triple(CHARTS, BrowseRef("FEmusic_charts"), false),
            Triple(NEW_RELEASES, BrowseRef("FEmusic_new_releases"), true),
            Triple(NEW_ALBUMS, BrowseRef("FEmusic_new_releases_albums"), true),
            Triple(MOODS, BrowseRef("FEmusic_moods_and_genres"), true),
        )

        private val NON_MUSIC_SHELF = Regex("podcast|episode", RegexOption.IGNORE_CASE)

        /** Picks the chart that best means "top songs": songs > daily/weekly top > other top charts; never live or genre charts. */
        fun topChartPlaylist(charts: BrowsePage): MusicItem.Playlist? =
            charts.shelves.filterNot { NON_MUSIC_SHELF.containsMatchIn(it.title) }
                .flatMap { it.items }.filterIsInstance<MusicItem.Playlist>()
                .maxByOrNull { chartScore(it.title) }?.takeIf { chartScore(it.title) > 0 }

        internal fun chartScore(title: String): Int {
            val t = title.lowercase()
            if ("live" in t || "podcast" in t) return 0
            var s = 1
            if ("song" in t) s += 6
            if ("top" in t) s += 3
            if ("daily" in t || "weekly" in t) s += 2
            if ("trending" in t) s += 1
            // Genre charts ("Top 50 Jazz Music Videos") are narrower than the main chart.
            if (Regex("""top \d+ \w+ (music|songs)""").containsMatchIn(t) && "music videos" in t) s -= 4
            return s
        }

        /** Pure: arranges whatever pages and language mixes have loaded into Home shelves. */
        fun compose(pages: Map<String, BrowsePage?>, languageMixes: List<FeedShelf> = emptyList()): List<FeedShelf> {
            // Official music only (F121): drop user uploads and re-upload noise from every shelf.
            val shelves = pages.values.filterNotNull().flatMap { it.shelves }.filterNot { NON_MUSIC_SHELF.containsMatchIn(it.title) }
                .map { s -> s.copy(items = s.items.filter { it !is MusicItem.Song || MusicQuality.isGoodMusic(it) }) }
            val seen = mutableSetOf<String>()
            fun List<MusicItem>.fresh(limit: Int) = filter { seen.add(it.key) }.take(limit)

            val songShelves = shelves.filter { s -> s.items.count { it is MusicItem.Song } > s.items.size / 2 }
            val trending = shelves.firstOrNull { it.title.equals("Trending", true) } ?: songShelves.firstOrNull { it.layout != ShelfLayout.List }
            val albums = shelves.flatMap { s -> s.items.filterIsInstance<MusicItem.Album>() }
            val topSongs = pages[TOP_SONGS]?.shelves?.flatMap { it.items }?.filterIsInstance<MusicItem.Song>().orEmpty().filter(MusicQuality::isGoodMusic)
            val moods = shelves.flatMap { s -> s.items.filterIsInstance<MusicItem.Mood>() }.distinctBy { it.key }
            val charts = (pages[CHARTS]?.shelves.orEmpty()).flatMap { it.items }.filterIsInstance<MusicItem.Playlist>()
            val artists = shelves.flatMap { s -> s.items.filterIsInstance<MusicItem.Artist>() }
            val videos = shelves.filter { it.title.contains("video", true) }.flatMap { it.items }.filterIsInstance<MusicItem.Song>()

            val curated = shelves.flatMap { it.items }.filterIsInstance<MusicItem.Playlist>()
                .filter { it.ref.browseId.startsWith("VLRDCLAK5uy") || it.ref.browseId.startsWith("RDCLAK5uy") }

            val out = mutableListOf<FeedShelf>()
            val mixSongs = languageMixes.flatMap { it.items }.filterIsInstance<MusicItem.Song>()
            val hero = albums.firstOrNull() ?: mixSongs.firstOrNull() ?: trending?.items?.firstOrNull() ?: topSongs.firstOrNull()
            hero?.let { if (seen.add(it.key)) out += FeedShelf(FeedKind.Hero, "Today's pick", listOf(it)) }

            // Quick picks: from the user's language mixes first; trending only tops it up.
            val quickPool = languageMixes.map { it.items.filterIsInstance<MusicItem.Song>().drop(12) }.flatten().shuffled(kotlin.random.Random(languageMixes.size)) +
                trending?.items.orEmpty().filterIsInstance<MusicItem.Song>().sortedBy { if (it.isVideo) 1 else 0 }
            val quick = limitArtistRuns(capPerArtist(quickPool, 3)).fresh(16)
            if (quick.isNotEmpty()) out += FeedShelf(FeedKind.QuickPicks, "Quick picks", quick, trending?.more)

            languageMixes.forEach { mix ->
                val items = mix.items.filterIsInstance<MusicItem.Song>().fresh(20)
                if (items.size >= 4) out += mix.copy(items = items)
            }
            curated.fresh(16).takeIf { it.size >= 3 }?.let { out += FeedShelf(FeedKind.CuratedPlaylists, "From YouTube Music", it) }

            albums.fresh(20).takeIf { it.isNotEmpty() }?.let { out += FeedShelf(FeedKind.NewReleases, "New releases", it) }

            val top = limitArtistRuns(capPerArtist(topSongs, 3)).fresh(20)
            if (top.isNotEmpty()) out += FeedShelf(FeedKind.TopSongs, pages[TOP_SONGS]?.title ?: "Top songs", top)

            moods.fresh(24).takeIf { it.isNotEmpty() }?.let { out += FeedShelf(FeedKind.Moods, "Moods & genres", it) }
            charts.fresh(16).takeIf { it.isNotEmpty() }?.let { out += FeedShelf(FeedKind.Charts, "Charts", it) }
            artists.fresh(20).takeIf { it.isNotEmpty() }?.let { out += FeedShelf(FeedKind.TopArtists, "Top artists", it) }
            limitArtistRuns(capPerArtist(videos, 3)).fresh(20).takeIf { it.isNotEmpty() }?.let { out += FeedShelf(FeedKind.MusicVideos, "New music videos", it) }
            return out
        }

        /** Keeps at most [max] songs per lead artist, in order (one artist must not take over a shelf). */
        fun capPerArtist(songs: List<MusicItem.Song>, max: Int): List<MusicItem.Song> {
            val counts = mutableMapOf<String, Int>()
            return songs.filter { s ->
                val a = s.artists.firstOrNull()?.name?.lowercase() ?: return@filter true
                val n = (counts[a] ?: 0) + 1
                counts[a] = n
                n <= max
            }
        }

        /** Reorders songs so no artist appears more than [maxRun] times in a row (SPEC §4). */
        fun limitArtistRuns(songs: List<MusicItem.Song>, maxRun: Int = 2): List<MusicItem.Song> {
            val pending = songs.toMutableList()
            val out = mutableListOf<MusicItem.Song>()
            while (pending.isNotEmpty()) {
                val lastArtist = out.lastOrNull()?.artists?.firstOrNull()?.name
                val run = out.takeLastWhile { it.artists.firstOrNull()?.name == lastArtist && lastArtist != null }.size
                val pick = if (run >= maxRun) pending.firstOrNull { it.artists.firstOrNull()?.name != lastArtist } else pending.first()
                if (pick == null) { out += pending; break } // only that artist left
                pending.remove(pick); out += pick
            }
            return out
        }

        private fun describe(e: Throwable) = when (e) {
            is BrowseException -> "YouTube Music returned an error (HTTP ${e.httpStatus})."
            else -> "Couldn't connect to YouTube Music."
        }
    }
}

internal suspend inline fun <T> runCatchingNonCancel(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}
