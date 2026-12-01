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

/** Shown in the system media controls (notification, lock screen, OS media overlay). */
data class TrackMeta(val title: String, val artist: String, val artworkUrl: String?, val gain: Float = 1f)

/** Events from the platform player and its system media controls, handled by [PlaybackController]. */
interface PlayerListener {
    fun onEnded()
    fun onNext()
    fun onPrevious()
}

/** Platform audio output. Android: Media3 ExoPlayer in a MediaSessionService. Desktop: VLCj (F018). */
interface AudioPlayer {
    val state: StateFlow<PlayerState>
    /** False where playback isn't built yet; [unavailableReason] explains why. */
    val isAvailable: Boolean
    val unavailableReason: String? get() = null
    fun setListener(listener: PlayerListener)
    fun play(stream: ResolvedStream, meta: TrackMeta)
    fun pause()
    fun resume()
    fun seekTo(positionMs: Long)
    /** 0..1 on top of the loudness gain; used by the sleep timer fade. */
    fun setVolume(volume: Float) = Unit
    /** Playback speed, 0.5–2.0 (pitch kept). */
    fun setSpeed(speed: Float) = Unit
    /** Skip silent parts (quiet intros/outros). */
    fun setSkipSilence(on: Boolean) = Unit
    /** Equaliser presets the device offers (empty = no equaliser here). */
    val equalizerPresets: List<String> get() = emptyList()
    /** Index into [equalizerPresets], or null to switch the equaliser off. */
    fun setEqualizer(preset: Int?) = Unit
    /** Bass boost strength 0–1000 (0 = off); ignored where unsupported. */
    fun setBassBoost(strength: Int) = Unit
    fun stop()
    fun release()
}
