package app.celium.music.feed

import app.celium.music.data.LibraryRepository
import app.celium.music.data.PlayRecord
import app.celium.music.data.SettingsStore
import app.celium.music.recommend.FeedRanker
import app.celium.music.recommend.FeedRanker.Candidate
import app.celium.music.recommend.FeedRanker.Source
import app.celium.music.recommend.Recommender
import app.celium.music.sources.ytmusic.DefaultFeed
import app.celium.music.sources.ytmusic.FeedKind
import app.celium.music.sources.ytmusic.FeedShelf
import app.celium.music.sources.ytmusic.FeedSnapshot
import app.celium.music.sources.ytmusic.LanguageMixes
import app.celium.music.sources.ytmusic.MusicItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class HomeFeedState(
    val shelves: List<FeedShelf> = emptyList(),
    /** True while a fresh feed is being built (shelves may be the saved copy meanwhile). */
    val loading: Boolean = true,
    /** Shown shelves come from the saved copy, not this session. */
    val fromCache: Boolean = false,
    /** Set when building failed and there is nothing to show. */
    val error: String? = null,
)

/**
 * Builds Home (SPEC §4/§6) in one go and publishes it once, so shelves never jump around:
 * a skeleton shows while a fresh feed is built in the background (guest pages, language
 * mixes, favourite artists, related artists, history radio), ranked on the device by
 * [FeedRanker], then swapped in and saved for next launch.
 */
@OptIn(ExperimentalCoroutinesApi::class) // Deferred.getCompleted for the early publish
class HomeFeed(
    private val defaultFeed: DefaultFeed,
    private val mixes: LanguageMixes,
    private val settings: SettingsStore,
    private val library: LibraryRepository,
    private val radio: suspend (String) -> List<MusicItem.Song>,
    private val scope: CoroutineScope,
    private val now: () -> Long,
    /** First retry delay; doubles each time (tests pass a tiny value). */
    private val retryDelayMs: Long = 4_000L,
    /** Shelves from your signed-in YouTube Music home (empty when signed out). */
    private val accountShelves: suspend () -> List<FeedShelf> = { emptyList() },
) {
    private val _state = MutableStateFlow(HomeFeedState())
    val state: StateFlow<HomeFeedState> = _state
    private var job: Job? = null
    /** When the shown feed was built (0 = never this session). */
    private var builtAt = 0L
    /** Guest pages change slowly; reuse them for [GUEST_TTL] so quiet rebuilds stay cheap. */
    private var guestCache: Pair<Long, FeedSnapshot>? = null

    init {
        // Recently played follows history live, without waiting for a rebuild.
        scope.launch {
            library.history.collect { plays ->
                val recent = plays.sortedByDescending { it.startedAt }.map { it.song }.distinctBy { it.videoId }.take(15)
                _state.update { st ->
                    if (st.shelves.isEmpty() || recent.size < 3) return@update st
                    val shelf = FeedShelf(FeedKind.RecentlyPlayed, "Recently played", recent, id = "recent")
                    val i = st.shelves.indexOfFirst { it.kind == FeedKind.RecentlyPlayed }
                    val at = if (i >= 0) i else st.shelves.indexOfFirst { it.kind !in MIX_KINDS }.coerceAtLeast(0)
                    st.copy(shelves = st.shelves.toMutableList().apply { if (i >= 0) set(i, shelf) else add(at, shelf) })
                }
            }
        }
    }

    /** ~50 ranked picks from the last build; Home shows [QUICK_SHOWN] at a time and rotates them. */
    private var quickPool: List<MusicItem.Song> = emptyList()
    private var quickOffset = 0

    /**
     * Shows the next set of Quick picks from the pool (called each time Home appears), so coming
     * back to Home always shows different songs without fetching anything.
     */
    fun rotateQuickPicks() {
        if (quickPool.size <= QUICK_SHOWN) return
        quickOffset = (quickOffset + QUICK_SHOWN) % quickPool.size
        val window = (quickPool.drop(quickOffset) + quickPool.take(quickOffset)).take(QUICK_SHOWN)
        _state.update { st -> st.copy(shelves = st.shelves.map { if (it.kind == FeedKind.QuickPicks) it.copy(items = window) else it }) }
    }

    /** Keeps Home fresh: a full rebuild in the background every [STALE_MS]. */
    fun startAutoRefresh() {
        scope.launch {
            while (true) {
                kotlinx.coroutines.delay(STALE_MS)
                refreshIfStale()
            }
        }
    }

    /** Rebuilds if the feed is older than [STALE_MS] (opening Home after a while). */
    fun refreshIfStale() { if (now() - builtAt > STALE_MS && job?.isActive != true) refresh() }

    /** Called after listening: rebuild in the background so Recently played, your mix and picks follow what you hear. */
    fun refreshAfterListening() { if (job?.isActive != true) refresh() }

    /** Starts (or restarts) building a fresh feed. Safe to call often; the last call wins. */
    fun refresh() {
        job?.cancel()
        job = scope.launch { rebuild() }
    }

    /** Builds a fresh feed now (with retries) and publishes it if it has real content. */
    internal suspend fun rebuild() {
            _state.update { it.copy(loading = true, error = null) }
            // A build that couldn't reach YouTube Music has only your history in it. It must never
            // replace a real feed (or the saved copy); retry a few times instead.
            for (attempt in 0 until RETRIES) {
                val built = try { build(::publishEarly) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
                if (built != null && hasFeed(built)) {
                    builtAt = now()
                    _state.value = HomeFeedState(built, loading = false)
                    return
                }
                if (attempt < RETRIES - 1) kotlinx.coroutines.delay(retryDelayMs shl attempt)
            }
            _state.update {
                it.copy(loading = false, error = if (!hasFeed(it.shelves)) "Couldn't load your feed. Check your connection and tap Retry." else null)
            }
    }

    /** Shows a first version of Home while the rest is still loading (only if it beats what's shown). */
    private fun publishEarly(shelves: List<FeedShelf>) {
        if (!hasFeed(shelves)) return
        if (builtAt != 0L && hasFeed(_state.value.shelves)) return // a full feed is already on screen: wait for the new one
        stickyQuick = shelves.firstOrNull { it.kind == FeedKind.QuickPicks }?.items.orEmpty().filterIsInstance<MusicItem.Song>()
        _state.value = HomeFeedState(shelves, loading = true)
    }

    /** Quick picks already on screen from an early publish; kept in place when the full feed lands. */
    private var stickyQuick: List<MusicItem.Song> = emptyList()

    /** True when there is more than history: guest shelves or mixes. */
    private fun hasFeed(shelves: List<FeedShelf>) = shelves.any { it.kind !in HISTORY_ONLY }

    private suspend fun build(publish: (List<FeedShelf>) -> Unit = {}): List<FeedShelf> = coroutineScope {
        val started = kotlin.time.TimeSource.Monotonic.markNow()
        stickyQuick = emptyList()
        val t = now()
        val favourites = settings.favouriteArtists()
        val plays = library.playsSince(t - 400L * DAY)
        val liked = library.liked.first()
        // Variety changes every half hour (each rebuild), not once a day.
        val profile = FeedRanker.Profile.build(plays, liked, favourites, t, settings.notInterested()).copy(day = (t / VARIETY_MS).toInt())
        val aff = profile.affinity
        val topArtists = topArtistNames(plays, aff)
        // "Because you like X": your most played artist, else a favourite (rotated daily).
        val anchor = topArtists.firstOrNull() ?: favourites.takeIf { it.isNotEmpty() }?.let { it[(t / DAY).toInt().mod(it.size)] }
        val because = async { anchor?.let { a -> withTimeoutOrNull(PERSONAL_TIMEOUT) { mixes.becauseYouLike(a) } }.orEmpty() }
        val releases = async { withTimeoutOrNull(PERSONAL_TIMEOUT) { mixes.latestReleases((favourites + topArtists).distinct().take(6)) }.orEmpty() }
        // Your daily mix: radio from your two most loved tracks (needs some history).
        val seeds = aff.tracks.entries.filter { it.value > 0.5 }.sortedByDescending { it.value }.take(2).map { it.key }
        val daily = async {
            withTimeoutOrNull(PERSONAL_TIMEOUT) { seeds.flatMap { id -> orEmpty { radio(id) } } }.orEmpty()
                .filter { it.videoId !in seeds }.distinctBy { it.videoId }
        }

        // Taste clusters → Daily Mixes, plus Discover Weekly and "More like" from related artists.
        val taste = (topArtists + favourites).distinct().take(8)
        val personal = async { withTimeoutOrNull(PERSONAL_TIMEOUT * 2) { personalMixes(taste, topArtists.getOrNull(1), plays, t) } ?: PersonalMixes() }
        val yours = async { withTimeoutOrNull(PERSONAL_TIMEOUT) { accountShelves() }.orEmpty() }

        fun <T> Deferred<T>.now(empty: T): T = if (isCompleted) getCompleted() else empty
        fun partial(base: List<FeedShelf>) =
            compose(base, profile, plays, because.now(emptyList()), anchor, releases.now(emptyList()), daily.now(emptyList()), t, personal.now(PersonalMixes()), yours.now(emptyList()))
        // Guest pages stream in: show Home once the core pages are in (or after EARLY_MS, whatever has arrived).
        var shown = false
        val snap = lastSnapshot { part ->
            // Explore, charts and your language mixes make a full-looking Home; top songs and "Made for you" follow.
            val core = part.sources.filter { it.id == DefaultFeed.EXPLORE || it.id == DefaultFeed.CHARTS || it.id.startsWith("lang:") }
            val coreReady = core.isNotEmpty() && core.none { it.loading }
            if (!shown && part.shelves.isNotEmpty() && (coreReady || started.elapsedNow().inWholeMilliseconds >= EARLY_MS)) { publish(partial(part.shelves)); shown = true }
        }
        val base = snap?.shelves.orEmpty()
        // Nothing from YouTube Music: fail instead of building a page out of history alone.
        if (base.isEmpty()) return@coroutineScope emptyList()
        // Guest pages are in: show Home now, and add the slower personal mixes when they're ready.
        if (listOf(because, releases, daily, personal, yours).any { !it.isCompleted }) publish(partial(base))
        compose(base, profile, plays, because.await(), anchor, releases.await(), daily.await(), t, personal.await(), yours.await())
    }

    /** Daily Mixes (taste clusters), Discover Weekly and a second "More like" row. */
    internal data class PersonalMixes(
        val daily: List<Pair<String, List<MusicItem.Song>>> = emptyList(),
        val discover: List<MusicItem.Song> = emptyList(),
        val moreLike: Pair<String, List<MusicItem.Song>>? = null,
    )

    private suspend fun personalMixes(taste: List<String>, second: String?, plays: List<PlayRecord>, t: Long): PersonalMixes = coroutineScope {
        if (taste.isEmpty()) return@coroutineScope PersonalMixes()
        val relatedArtists = taste.map { a -> async { a to orEmpty { mixes.related(a) } } }.map { it.await() }.toMap()
        val relatedNames = relatedArtists.mapValues { (_, list) -> list.map { it.title }.toSet() }
        val clusters = TasteMixes.clusters(taste, relatedNames)
        val tasteSet = taste.map { it.lowercase() }.toSet()
        val dailyJobs = clusters.map { group ->
            async {
                val own = group.map { async { orEmpty { mixes.songsOf(it, 8) } } }.awaitAll().flatten()
                val near = group.flatMap { a -> relatedArtists[a].orEmpty().filter { it.title.lowercase() !in tasteSet }.take(2) }
                    .distinctBy { it.ref.browseId }.map { async { orEmpty { mixes.songsOfArtist(it, 4) } } }.awaitAll().flatten()
                TasteMixes.subtitle(group) to (own + near).distinctBy { it.videoId }
            }
        }
        // Discover Weekly: related artists you don't play yet, songs you've never heard.
        val played = plays.map { it.song.videoId }.toSet()
        val fresh = relatedArtists.values.flatten().filter { it.title.lowercase() !in tasteSet }.distinctBy { it.ref.browseId }
            .shuffled(kotlin.random.Random(TasteMixes.week(t))).take(8)
        val discoverJobs = fresh.map { a -> async { orEmpty { mixes.songsOfArtist(a, 5) } } }
        val moreLikeJob = async { second?.let { s -> s to orEmpty { mixes.becauseYouLike(s) } }?.takeIf { it.second.size >= 6 } }
        // Mixes, Discover Weekly and "More like" load at the same time, not one after another.
        val daily = dailyJobs.awaitAll().filter { it.second.size >= 8 }
        val discover = discoverJobs.awaitAll().flatten().filter { it.videoId !in played }.distinctBy { it.videoId }
        val moreLike = moreLikeJob.await()
        PersonalMixes(daily, discover, moreLike)
    }

    /** Waits for every guest source to finish (or fail) and returns that final snapshot. */
    private suspend fun lastSnapshot(onPartial: (FeedSnapshot) -> Unit = {}): FeedSnapshot? {
        guestCache?.takeIf { now() - it.first < GUEST_TTL }?.let { return it.second }
        var last: FeedSnapshot? = null
        withTimeoutOrNull(GUEST_TIMEOUT) { defaultFeed.load().collect { last = it; onPartial(it) } }
        val got = last?.takeIf { it.shelves.isNotEmpty() }
        if (got != null) {
            lastGoodGuest = got
            if (got.sources.none { s -> s.error != null }) guestCache = now() to got
            return got
        }
        // Nothing came back (offline, blocked, slow network): use the last good pages instead.
        return lastGoodGuest
    }

    /** Last guest snapshot that had shelves, kept for the whole session as a fallback. */
    private var lastGoodGuest: FeedSnapshot? = null

    /** Forget cached guest pages (languages or region changed). */
    fun invalidate() { guestCache = null }

    internal fun compose(
        base: List<FeedShelf>,
        profile: FeedRanker.Profile,
        plays: List<PlayRecord>,
        because: List<MusicItem.Song>,
        anchor: String?,
        releases: List<MusicItem.Album>,
        daily: List<MusicItem.Song>,
        t: Long,
        mine: PersonalMixes = PersonalMixes(),
        yours: List<FeedShelf> = emptyList(),
    ): List<FeedShelf> {
        fun songs(kind: FeedKind) = base.filter { it.kind == kind }.flatMap { it.items }.filterIsInstance<MusicItem.Song>()
        fun cands(list: List<MusicItem.Song>, src: Source) = list.mapIndexed { i, s -> Candidate(s, src, i, list.size) }

        val forYou = songs(FeedKind.ForYou)
        val langMixes = base.filter { it.kind == FeedKind.LanguageMix }
        val trending = songs(FeedKind.QuickPicks)
        val top = songs(FeedKind.TopSongs)
        val familiar = plays.filter { (profile.affinity.tracks[it.song.videoId] ?: 0.0) > 0.8 }.map { it.song }.distinctBy { it.videoId }

        val out = mutableListOf<FeedShelf>()
        // Top picks: big mix cards (Home groups these kinds into one carousel).
        if (forYou.size >= 4) out += FeedShelf(FeedKind.ForYou, "Made for you", FeedRanker.rank(cands(forYou, Source.Favourite), profile, 24), id = "for_you")
        mine.daily.forEachIndexed { i, (artists, songs) ->
            // Familiar first in each mix, with related artists mixed through (Source weights decide).
            out += FeedShelf(FeedKind.DailyMix, "Daily Mix ${i + 1}", FeedRanker.rank(cands(songs, Source.Favourite), profile, 30), id = "daily${i + 1}", subtitle = artists)
        }
        if (mine.daily.isEmpty() && daily.size >= 6) out += FeedShelf(FeedKind.DailyMix, "Your daily mix", FeedRanker.rankRadio(daily, profile).take(25), id = "daily")
        if (mine.discover.size >= 8) out += FeedShelf(FeedKind.DiscoverWeekly, "Discover Weekly", FeedRanker.rank(cands(mine.discover, Source.Related), profile.copy(day = TasteMixes.week(t)), 30), id = "discover", subtitle = "New to you · refreshed every Monday")
        if (because.size >= 4 && anchor != null) out += FeedShelf(FeedKind.BecauseYouLike, "More like $anchor", FeedRanker.rank(cands(because, Source.Related), profile, 20), id = "because")
        mine.moreLike?.let { (name, songs) -> out += FeedShelf(FeedKind.BecauseYouLike, "More like $name", FeedRanker.rank(cands(songs, Source.Related), profile, 20), id = "because2") }
        langMixes.forEach { mix ->
            val ranked = FeedRanker.rank(cands(mix.items.filterIsInstance<MusicItem.Song>(), Source.LanguageMix), profile, 24)
            if (ranked.size >= 4) out += mix.copy(items = ranked)
        }

        // Recently played (newest first, one entry per song).
        val recent = plays.sortedByDescending { it.startedAt }.map { it.song }.distinctBy { it.videoId }.take(15)
        if (recent.size >= 3) out += FeedShelf(FeedKind.RecentlyPlayed, "Recently played", recent, id = "recent")

        // Quick picks: one ranked blend of everything, familiar and new.
        val quick = FeedRanker.rank(
            cands(forYou, Source.Favourite) + cands(daily, Source.Radio) + cands(because, Source.Related) +
                langMixes.flatMap { cands(it.items.filterIsInstance<MusicItem.Song>(), Source.LanguageMix) } +
                cands(trending, Source.Trending) + cands(top, Source.Chart) + cands(familiar, Source.History),
            profile, QUICK_POOL,
        )
        // Songs already shown by an early publish stay first, so Quick picks don't jump while you look.
        val pool = (stickyQuick + quick).distinctBy { it.videoId }.take(QUICK_POOL)
        quickPool = pool
        quickOffset = 0
        if (pool.size >= 4) out += FeedShelf(FeedKind.QuickPicks, "Quick picks", pool.take(QUICK_SHOWN), id = "quick")
        // Your personal YouTube Music home (signed in), right after Quick picks.
        out += yours

        TasteMixes.aroundThisHour(plays, localHourOf(t), ::localHourOf).takeIf { it.size >= 4 }?.let {
            out += FeedShelf(FeedKind.TimeOfDay, TasteMixes.partOfDay(localHourOf(t)), it, id = "time_of_day")
        }
        if (releases.size >= 3) out += FeedShelf(FeedKind.NewFromArtists, "Release Radar", releases, id = "new_from")
        Recommender.onRepeat(plays, t).takeIf { it.size >= 3 }?.let { out += FeedShelf(FeedKind.OnRepeat, "On repeat", it, id = "on_repeat") }

        // The rest of the guest feed, in its own order (no hero: Top picks replace it).
        val shown = out.flatMap { it.items }.map { it.key }.toMutableSet()
        base.filter { it.kind !in PERSONALISED }.forEach { shelf ->
            val items = shelf.items.filter { it.key !in shown || shelf.kind == FeedKind.TopSongs }
            if (items.size >= 3) { out += shelf.copy(items = items); if (shelf.kind != FeedKind.TopSongs) shown += items.map { it.key } }
        }
        TasteMixes.forgotten(plays, t).takeIf { it.size >= 3 }?.let { out += FeedShelf(FeedKind.Rediscover, "Forgotten favourites", it, id = "rediscover") }
        return out
    }

    private fun topArtistNames(plays: List<PlayRecord>, aff: Recommender.Affinity): List<String> {
        // Affinity keys are lower case; show the name as it was spelled on the songs.
        val spelled = plays.flatMap { it.song.artists }.associate { it.name.lowercase() to it.name }
        return Recommender.topArtists(aff, 5).filter { (aff.artists[it] ?: 0.0) >= 2.0 }.mapNotNull { spelled[it] }
    }

    /** A failed personal source just means that shelf is missing; cancellation still propagates. */
    private suspend fun <T> orEmpty(block: suspend () -> List<T>): List<T> = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList()
    }

    companion object {
        private const val DAY = 86_400_000L
        private const val GUEST_TIMEOUT = 30_000L
        /** After this long, Home shows whatever guest shelves have arrived rather than a skeleton. */
        private const val EARLY_MS = 2_500L
        private const val RETRIES = 3
        private val HISTORY_ONLY = setOf(FeedKind.RecentlyPlayed, FeedKind.OnRepeat, FeedKind.Rediscover, FeedKind.TimeOfDay)
        private const val PERSONAL_TIMEOUT = 12_000L
        private const val STALE_MS = 10 * 60_000L
        private const val QUICK_POOL = 50
        private const val QUICK_SHOWN = 10
        private const val GUEST_TTL = 10 * 60_000L
        private const val VARIETY_MS = 10 * 60_000L
        private val PERSONALISED = setOf(FeedKind.Hero, FeedKind.QuickPicks, FeedKind.ForYou, FeedKind.LanguageMix)

        /** Kinds shown as big mix cards in the "Top picks" carousel. */
        val MIX_KINDS = setOf(FeedKind.ForYou, FeedKind.DailyMix, FeedKind.DiscoverWeekly, FeedKind.BecauseYouLike, FeedKind.LanguageMix)
    }
}
