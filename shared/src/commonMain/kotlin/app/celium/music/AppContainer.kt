package app.celium.music

import app.celium.music.data.LibraryRepository
import app.celium.music.data.QueueStore
import app.celium.music.data.SettingsStore
import app.celium.music.data.SqlGuestSessionStore
import app.celium.music.sources.ytmusic.LanguageMixes
import app.celium.music.db.CeliumDatabase
import app.celium.music.player.AudioPlayer
import app.celium.music.player.PlaybackController
import app.celium.music.sources.ytmusic.DefaultFeed
import app.celium.music.sources.ytmusic.GuestBrowse
import io.ktor.client.HttpClient
import app.celium.music.sources.ytmusic.StreamResolver
import app.celium.music.sources.ytmusic.GuestSessionManager
import app.celium.music.sources.ytmusic.NetworkLog
import app.celium.music.sources.ytmusic.NetworkLogEntry
import app.celium.music.sources.ytmusic.VisitorData
import app.celium.music.sources.ytmusic.createGuestHttpClient
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Clock

/**
 * Wires the app together (manual constructor injection). Platforms pass in what differs:
 * the database, the HTTP engine and the IO dispatcher.
 */
class AppContainer(
    val database: CeliumDatabase,
    httpEngine: HttpClientEngine,
    io: CoroutineDispatcher,
    val audioPlayer: AudioPlayer,
    /** Debug builds show the Diagnostics screen. */
    val isDebug: Boolean,
    /** True on mobile data (or any metered network); picks the mobile quality setting. */
    private val isMetered: () -> Boolean = { false },
    /** False when the device has no network (F039). */
    val isOnline: () -> Boolean = { true },
    val appVersion: String = "dev",
    /** Device region, used unless the user picks one in Settings. */
    private val deviceRegion: String = "US",
    debugNetworkLog: ((NetworkLogEntry) -> Unit)? = null,
) {
    val scope = CoroutineScope(SupervisorJob() + io)
    val networkLog = NetworkLog(onEntry = debugNetworkLog)

    /** Playback lane. Has no cookie store and refuses credentials (SPEC §5). */
    val guestHttp = createGuestHttpClient(httpEngine, networkLog)

    val guestSessionStore = SqlGuestSessionStore(database, io)
    val guestSessions = GuestSessionManager(
        store = guestSessionStore,
        fetchVisitorData = { VisitorData.fetch(guestHttp) },
        now = { Clock.System.now().toEpochMilliseconds() },
    )

    val streamResolver = StreamResolver(
        http = guestHttp,
        sessions = guestSessions,
        now = { Clock.System.now().toEpochMilliseconds() },
        maxKbps = { settings.quality(isMetered()).maxKbps },
    )

    /** Guest browse/search (no account) for the feed, search and album/playlist pages. */
    val guestBrowse = GuestBrowse(guestHttp, guestSessions, gl = { region })

    /** Region for charts: Settings > Region, else the device's (F033). */
    var region: String = deviceRegion

    suspend fun applyRegion() {
        region = settings.regionOverride()?.takeIf { it.isNotBlank() } ?: deviceRegion
    }

    val settings = SettingsStore(database, io)

    val defaultFeed = DefaultFeed(
        browse = { ref -> guestBrowse.browse(ref) },
        mixes = LanguageMixes(
            browse = { ref -> guestBrowse.browse(ref) },
            search = { q -> guestBrowse.search(q) },
            ids = settings.artistIds,
            daySeed = { (Clock.System.now().toEpochMilliseconds() / 86_400_000L).toInt() },
        ),
        languages = { settings.languages(region) },
        favouriteArtists = { settings.favouriteArtists() },
    )

    val playback = PlaybackController(
        resolve = { id -> streamResolver.resolve(id) },
        radio = { id -> guestBrowse.radio(id) },
        fallback = { defaultFeed.lastSongs },
        player = audioPlayer,
        scope = scope,
        now = { Clock.System.now().toEpochMilliseconds() },
    )

    val queueStore = QueueStore(database, settings, io)

    /** Synced lyrics from LRCLIB (plain client, no YouTube headers or cookies). */
    val lyrics by lazy { app.celium.music.sources.lyrics.LyricsRepository(app.celium.music.sources.lyrics.LrcLib(imageHttp)) }

    /** Likes, local playlists and play history (no account needed). */
    val library = LibraryRepository(database, io) { Clock.System.now().toEpochMilliseconds() }

    /** Plain client for album art (image CDNs need no YouTube headers and get no cookies). */
    val imageHttp = HttpClient(httpEngine)

    /** Personal shelves from local history (F086, F089); empty until there are 8+ plays. */
    suspend fun personalShelves(feed: List<app.celium.music.sources.ytmusic.FeedShelf>): List<app.celium.music.sources.ytmusic.FeedShelf> {
        val now = Clock.System.now().toEpochMilliseconds()
        val plays = library.playsSince(now - 400L * 86_400_000L)
        if (plays.size < 8) return emptyList()
        val liked = library.liked.first()
        val aff = app.celium.music.recommend.Recommender.affinity(plays, liked, now)
        val candidates = feed.flatMap { it.items }.filterIsInstance<app.celium.music.sources.ytmusic.MusicItem.Song>()
        return listOfNotNull(
            app.celium.music.recommend.Recommender.quickPicks(aff, plays, candidates, now).takeIf { it.size >= 4 }?.let { app.celium.music.sources.ytmusic.FeedShelf(app.celium.music.sources.ytmusic.FeedKind.QuickPicks, "Quick picks for you", it) },
            app.celium.music.recommend.Recommender.onRepeat(plays, now).takeIf { it.size >= 3 }?.let { app.celium.music.sources.ytmusic.FeedShelf(app.celium.music.sources.ytmusic.FeedKind.OnRepeat, "On repeat", it) },
            app.celium.music.recommend.Recommender.rediscover(plays, now).takeIf { it.size >= 3 }?.let { app.celium.music.sources.ytmusic.FeedShelf(app.celium.music.sources.ytmusic.FeedKind.Rediscover, "Rediscover", it) },
        )
    }

    /** Work started once at launch, in the background so the first frame isn't delayed. */
    fun onAppStart(onError: (Throwable) -> Unit) {
        scope.launch {
            runCatching { guestSessions.current() }.onFailure(onError)
        }
        // Restore the last queue (shown paused), then keep the saved copy up to date (F026).
        scope.launch {
            applyRegion()
            playback.autoplay = settings.autoplay()
            playback.normalize = settings.normalize()
            runCatching { queueStore.load() }.getOrNull()?.let { playback.restore(it.queue, it.positionMs) }
            playback.onPersist = { q, pos -> scope.launch { runCatching { queueStore.save(q, pos) } } }
            playback.onClear = { scope.launch { runCatching { queueStore.clear() } } }
            playback.onPlayFinished = { song, startedAt, ms, completed, reason ->
                if (ms > 0) scope.launch { runCatching { library.recordPlay(song, startedAt, ms, completed, reason) } }
            }
        }
    }
}
