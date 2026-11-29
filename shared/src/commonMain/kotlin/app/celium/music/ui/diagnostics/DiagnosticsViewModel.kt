package app.celium.music.ui.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.celium.music.AppContainer
import app.celium.music.player.PlayerState
import app.celium.music.sources.ytmusic.GuestSession
import app.celium.music.sources.ytmusic.NetworkLogEntry
import app.celium.music.sources.ytmusic.Redact
import app.celium.music.sources.ytmusic.ResolveAttempt
import app.celium.music.sources.ytmusic.ResolveResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

data class TestSong(val videoId: String, val label: String)

data class PlaybackTest(
    val song: TestSong,
    val running: Boolean,
    val attempts: List<ResolveAttempt> = emptyList(),
    val outcome: String? = null,
    val success: Boolean = false,
    val streamInfo: String? = null,
)

data class DiagnosticsState(
    val session: GuestSession? = null,
    val sessionError: String? = null,
    val network: List<NetworkLogEntry> = emptyList(),
    val songs: List<TestSong> = DEFAULT_SONGS,
    val test: PlaybackTest? = null,
    val player: PlayerState = PlayerState(),
    val playerAvailable: Boolean = true,
    val playerUnavailableReason: String? = null,
)

sealed interface DiagnosticsEvent {
    data object Refresh : DiagnosticsEvent
    data object NewGuestSession : DiagnosticsEvent
    data class TestPlayback(val song: TestSong) : DiagnosticsEvent
    data object TogglePause : DiagnosticsEvent
    data object Stop : DiagnosticsEvent
}

/** Top guest search results for these songs on 2026-11-29. */
val DEFAULT_SONGS = listOf(
    TestSong("iDVKMdnvgl8", "Blinding Lights · The Weeknd"),
    TestSong("JGwWNGJdvx8", "Shape of You · Ed Sheeran"),
    TestSong("BddP6PYo2gs", "Kesariya · Arijit Singh"),
)

class DiagnosticsViewModel(private val c: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(
        DiagnosticsState(playerAvailable = c.audioPlayer.isAvailable, playerUnavailableReason = c.audioPlayer.unavailableReason),
    )
    val state: StateFlow<DiagnosticsState> = _state

    init {
        onEvent(DiagnosticsEvent.Refresh)
        viewModelScope.launch { c.audioPlayer.state.collect { p -> _state.update { it.copy(player = p) } } }
    }

    fun onEvent(event: DiagnosticsEvent) {
        when (event) {
            DiagnosticsEvent.Refresh -> refresh()
            DiagnosticsEvent.NewGuestSession -> viewModelScope.launch {
                guarded { _state.value.session?.let { c.guestSessions.rotate(it) } ?: c.guestSessions.current() }
                refresh()
            }
            is DiagnosticsEvent.TestPlayback -> test(event.song)
            DiagnosticsEvent.TogglePause -> if (_state.value.player.status == app.celium.music.player.PlaybackStatus.Playing) c.audioPlayer.pause() else c.audioPlayer.resume()
            DiagnosticsEvent.Stop -> c.audioPlayer.stop()
        }
    }

    private fun refresh() = viewModelScope.launch {
        val session = guarded { c.guestSessions.current() }
        _state.update { it.copy(session = session ?: it.session, network = c.networkLog.snapshot().takeLast(30).reversed()) }
    }

    private fun test(song: TestSong) = viewModelScope.launch {
        c.audioPlayer.stop()
        _state.update { it.copy(test = PlaybackTest(song, running = true)) }
        val result = try {
            c.streamResolver.resolve(song.videoId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(test = PlaybackTest(song, running = false, outcome = "Lookup failed: ${Redact.text(e.message ?: e::class.simpleName.orEmpty())}")) }
            refresh(); return@launch
        }
        val test = when (result) {
            is ResolveResult.Success -> {
                val s = result.stream
                if (c.audioPlayer.isAvailable) {
                    c.playback.stop() // Diagnostics plays outside the queue
                    c.audioPlayer.play(s, app.celium.music.player.TrackMeta(song.label, "Diagnostics", null))
                }
                PlaybackTest(
                    song, running = false, attempts = result.attempts, success = true,
                    outcome = if (c.audioPlayer.isAvailable) "Stream found. Starting audio…" else "Stream found.",
                    streamInfo = "${s.client} · itag ${s.itag} · ${s.mimeType} · ${s.bitrate / 1000} kbps · loudness ${s.loudnessDb ?: "n/a"} dB",
                )
            }
            is ResolveResult.Failure -> PlaybackTest(
                song, running = false, attempts = result.attempts,
                outcome = if (result.needsSignIn) "This song needs sign-in." else "No client could play this song from this network.",
            )
        }
        _state.update { it.copy(test = test) }
        refresh()
    }

    private suspend fun <T> guarded(block: suspend () -> T): T? = try {
        block().also { _state.update { s -> s.copy(sessionError = null) } }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        _state.update { it.copy(sessionError = "Couldn't get a guest session: ${Redact.text(e.message ?: e::class.simpleName.orEmpty())}") }
        null
    }

    override fun onCleared() {
        c.audioPlayer.stop()
    }
}
