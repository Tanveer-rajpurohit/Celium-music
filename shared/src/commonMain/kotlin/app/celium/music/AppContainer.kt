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
    )

    /** Guest browse/search (no account) for the feed, search and album/playlist pages. */
    val guestBrowse = GuestBrowse(guestHttp, guestSessions, gl = { region })

    /** Region for charts. Device locale for now; Settings > Region is F033. */
    var region: String = "US"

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

    /** Likes, local playlists and play history (no account needed). */
    val library = LibraryRepository(database, io) { Clock.System.now().toEpochMilliseconds() }

    /** Plain client for album art (image CDNs need no YouTube headers and get no cookies). */
    val imageHttp = HttpClient(httpEngine)

    /** Work started once at launch, in the background so the first frame isn't delayed. */
    fun onAppStart(onError: (Throwable) -> Unit) {
        scope.launch {
            runCatching { guestSessions.current() }.onFailure(onError)
        }
        // Restore the last queue (shown paused), then keep the saved copy up to date (F026).
        scope.launch {
            runCatching { queueStore.load() }.getOrNull()?.let { playback.restore(it.queue, it.positionMs) }
            playback.onPersist = { q, pos -> scope.launch { runCatching { queueStore.save(q, pos) } } }
            playback.onClear = { scope.launch { runCatching { queueStore.clear() } } }
            playback.onPlayFinished = { song, startedAt, ms, completed, reason ->
                if (ms > 0) scope.launch { runCatching { library.recordPlay(song, startedAt, ms, completed, reason) } }
            }
        }
    }
}
