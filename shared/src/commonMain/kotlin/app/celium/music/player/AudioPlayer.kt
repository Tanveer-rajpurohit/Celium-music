package app.celium.music.player

import app.celium.music.sources.ytmusic.ResolvedStream
import kotlinx.coroutines.flow.StateFlow

enum class PlaybackStatus { Idle, Buffering, Playing, Paused, Ended, Error }

data class PlayerState(
    val status: PlaybackStatus = PlaybackStatus.Idle,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val error: String? = null,
    val title: String? = null,
)

/** Platform audio output. Android: Media3 ExoPlayer. Desktop: VLCj (F018). */
interface AudioPlayer {
    val state: StateFlow<PlayerState>
    /** False where playback isn't built yet; [unavailableReason] explains why. */
    val isAvailable: Boolean
    val unavailableReason: String? get() = null
    fun play(stream: ResolvedStream)
    fun pause()
    fun resume()
    fun stop()
    fun release()
}
