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

    /** Look and feel choices (Settings > Appearance). */
    val appearance = app.celium.music.data.AppearanceStore(settings, scope)

    /** Artist-page based mixes; caches artist pages for the session (feed + onboarding share it). */
    val languageMixes = LanguageMixes(
        browse = { ref -> guestBrowse.browse(ref) },
        search = { q -> guestBrowse.search(q) },
        ids = settings.artistIds,
        daySeed = { (Clock.System.now().toEpochMilliseconds() / 86_400_000L).toInt() },
    )

    val defaultFeed = DefaultFeed(
        browse = { ref -> guestBrowse.browse(ref) },
        mixes = languageMixes,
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

    /** Home feed: built once in the background, ranked on the device, saved for instant start. */
    val homeFeed by lazy {
        app.celium.music.feed.HomeFeed(
            defaultFeed = defaultFeed,
            mixes = languageMixes,
            settings = settings,
            library = library,
            radio = { id -> guestBrowse.radio(id) },
            scope = scope,
            now = { Clock.System.now().toEpochMilliseconds() },
        )
    }

    /** Taste profile for autoplay ranking, refreshed at most every few minutes. */
    private var profileCache: Pair<Long, app.celium.music.recommend.FeedRanker.Profile>? = null

    private suspend fun profile(): app.celium.music.recommend.FeedRanker.Profile {
        val now = Clock.System.now().toEpochMilliseconds()
        profileCache?.takeIf { now - it.first < 5 * 60_000 }?.let { return it.second }
        val p = app.celium.music.recommend.FeedRanker.Profile.build(
            library.playsSince(now - 400L * 86_400_000L), library.liked.first(), settings.favouriteArtists(), now,
        )
        profileCache = now to p
        return p
    }

    /** Work started once at launch, in the background so the first frame isn't delayed. */
    fun onAppStart(onError: (Throwable) -> Unit) {
        scope.launch {
            runCatching { guestSessions.current() }.onFailure(onError)
        }
        // Restore the last queue (shown paused), then keep the saved copy up to date (F026).
        scope.launch {
            applyRegion()
            appearance.load()
            playback.autoplay = settings.autoplay()
            playback.rankAutoplay = { _, candidates -> app.celium.music.recommend.FeedRanker.rankRadio(candidates, profile()) }
            playback.normalize = settings.normalize()
            runCatching { queueStore.load() }.getOrNull()?.let { playback.restore(it.queue, it.positionMs) }
            playback.onPersist = { q, pos -> scope.launch { runCatching { queueStore.save(q, pos) } } }
            playback.onClear = { scope.launch { runCatching { queueStore.clear() } } }
            var finished = 0
            playback.onPlayFinished = { song, startedAt, ms, completed, reason ->
                if (ms > 0) scope.launch {
                    runCatching { library.recordPlay(song, startedAt, ms, completed, reason) }
                    // Every few songs, refresh Home quietly so it follows what you listen to.
                    if (completed && ++finished % 3 == 0) { profileCache = null; homeFeed.refreshAfterListening() }
                }
            }
        }
    }
}
