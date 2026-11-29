package app.celium.music

import app.celium.music.data.SqlGuestSessionStore
import app.celium.music.db.CeliumDatabase
import app.celium.music.player.AudioPlayer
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

    /** Work started once at launch, in the background so the first frame isn't delayed. */
    fun onAppStart(onError: (Throwable) -> Unit) {
        scope.launch {
            runCatching { guestSessions.current() }.onFailure(onError)
        }
    }
}
