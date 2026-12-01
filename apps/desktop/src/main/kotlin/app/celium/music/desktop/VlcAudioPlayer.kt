package app.celium.music.desktop

import app.celium.music.player.AudioPlayer
import app.celium.music.player.PlaybackStatus
import app.celium.music.player.PlayerListener
import app.celium.music.player.PlayerState
import app.celium.music.player.TrackMeta
import app.celium.music.sources.ytmusic.ResolvedStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter

/**
 * Desktop audio through the installed VLC (F018, via vlcj). Plays the same guest stream URL as
 * Android, with the client's User-Agent. If VLC isn't installed, [isAvailable] is false and the
 * player shows how to fix it.
 */
class VlcAudioPlayer private constructor(private val factory: MediaPlayerFactory) : AudioPlayer {
    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state
    override val isAvailable = true
    private var listener: PlayerListener? = null
    private val mp: MediaPlayer = factory.mediaPlayers().newMediaPlayer()
    private var gain = 1f
    private var userVolume = 1f

    init {
        mp.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun playing(mediaPlayer: MediaPlayer) = _state.update { it.copy(status = PlaybackStatus.Playing, error = null) }
            override fun paused(mediaPlayer: MediaPlayer) = _state.update { it.copy(status = PlaybackStatus.Paused) }
            override fun buffering(mediaPlayer: MediaPlayer, newCache: Float) {
                if (newCache < 100f) _state.update { if (it.status == PlaybackStatus.Playing) it else it.copy(status = PlaybackStatus.Buffering) }
            }
            override fun timeChanged(mediaPlayer: MediaPlayer, newTime: Long) = _state.update { it.copy(positionMs = newTime) }
            override fun lengthChanged(mediaPlayer: MediaPlayer, newLength: Long) = _state.update { it.copy(durationMs = newLength) }
            // Never call back into VLC from its own event thread: hand off with submit().
            override fun finished(mediaPlayer: MediaPlayer) { _state.update { it.copy(status = PlaybackStatus.Ended) }; mp.submit { listener?.onEnded() } }
            override fun error(mediaPlayer: MediaPlayer) = _state.update { it.copy(status = PlaybackStatus.Error, error = "VLC couldn't play this stream.") }
        })
    }

    override fun setListener(listener: PlayerListener) { this.listener = listener }

    override fun play(stream: ResolvedStream, meta: TrackMeta) {
        gain = meta.gain
        _state.value = PlayerState(status = PlaybackStatus.Buffering, title = meta.title)
        val options = buildList {
            add(":no-video")
            stream.headers["User-Agent"]?.let { add(":http-user-agent=$it") }
            stream.headers["Referer"]?.let { add(":http-referrer=$it") }
        }
        mp.submit {
            // Downloaded files are passed as a plain path (works with Windows drive letters too).
            mp.media().play(if (stream.url.startsWith("file://")) stream.url.removePrefix("file://") else stream.url, *options.toTypedArray())
            applyVolume()
        }
    }

    override fun pause() = mp.submit { mp.controls().setPause(true) }
    override fun resume() = mp.submit { mp.controls().setPause(false) }
    override fun seekTo(positionMs: Long) = mp.submit { mp.controls().setTime(positionMs) }
    override fun setVolume(volume: Float) { userVolume = volume.coerceIn(0f, 1f); mp.submit { applyVolume() } }
    override val equalizerPresets: List<String> by lazy { factory.equalizer().presets() }
    override fun setEqualizer(preset: Int?) = mp.submit {
        mp.audio().setEqualizer(preset?.let { equalizerPresets.getOrNull(it) }?.let { factory.equalizer().newEqualizer(it) })
    }
    override fun setSpeed(speed: Float) = mp.submit { mp.controls().setRate(speed.coerceIn(0.5f, 2f)) }
    override fun stop() = mp.submit { mp.controls().stop() }
    override fun release() { mp.release(); factory.release() }

    private fun applyVolume() { mp.audio().setVolume((100 * gain * userVolume).toInt().coerceIn(0, 100)) }

    companion object {
        /** VLC player if VLC is installed, else null. */
        fun createOrNull(): VlcAudioPlayer? = try {
            if (!NativeDiscovery().discover()) null else VlcAudioPlayer(MediaPlayerFactory("--no-video", "--quiet", "--intf=dummy"))
        } catch (e: UnsatisfiedLinkError) {
            null // VLC found but its libraries don't match this JVM (e.g. 32-bit VLC)
        } catch (e: RuntimeException) {
            null
        }
    }
}
