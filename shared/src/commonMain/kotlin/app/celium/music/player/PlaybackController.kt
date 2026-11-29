package app.celium.music.player

import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.sources.ytmusic.Redact
import app.celium.music.sources.ytmusic.ResolveResult
import app.celium.music.sources.ytmusic.StreamResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** What the now-playing bar shows. */
data class NowPlaying(
    val song: MusicItem.Song,
    val resolving: Boolean,
    val player: PlayerState,
    val error: String? = null,
)

/**
 * Plays a song: resolves its stream as a guest, then hands it to the platform player.
 * Queue, next/previous and autoplay come with F019–F021.
 */
class PlaybackController(
    private val resolver: StreamResolver,
    private val player: AudioPlayer,
    private val scope: CoroutineScope,
) {
    private val current = MutableStateFlow<Triple<MusicItem.Song, Boolean, String?>?>(null)
    private var job: Job? = null

    val nowPlaying: StateFlow<NowPlaying?> = combine(current, player.state) { c, p ->
        c?.let { (song, resolving, error) -> NowPlaying(song, resolving, p, error ?: p.error?.let { "Couldn't play this song. Try another one." }) }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    fun play(song: MusicItem.Song) {
        job?.cancel()
        player.stop()
        current.value = Triple(song, true, null)
        job = scope.launch {
            val error = try {
                when (val r = resolver.resolve(song.videoId)) {
                    is ResolveResult.Success -> {
                        if (!player.isAvailable) player.unavailableReason ?: "Playback isn't available on this device yet."
                        else { player.play(r.stream.copy(title = song.title)); null }
                    }
                    is ResolveResult.Failure -> if (r.needsSignIn) "This song needs sign-in." else "Couldn't play this song. Try another one."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Couldn't reach YouTube Music. Check your connection. (${Redact.text(e.message ?: "")})"
            }
            current.value = Triple(song, false, error)
        }
    }

    fun togglePause() {
        if (player.state.value.status == PlaybackStatus.Playing) player.pause() else player.resume()
    }

    fun stop() {
        job?.cancel()
        player.stop()
        current.value = null
    }
}
