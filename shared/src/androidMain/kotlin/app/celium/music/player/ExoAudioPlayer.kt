package app.celium.music.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import app.celium.music.sources.ytmusic.Redact
import app.celium.music.sources.ytmusic.ResolvedStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * One ExoPlayer for the whole app. [sessionPlayer] is what the MediaSession (notification, lock
 * screen, headset buttons) talks to: it adds Next/Previous and routes them to [PlayerListener],
 * because the queue lives in [PlaybackController], not in ExoPlayer.
 * [onPlaybackStart] lets the app start its MediaSessionService (background playback, F017).
 */
@OptIn(UnstableApi::class)
class ExoAudioPlayer(
    private val context: Context,
    private val onPlaybackStart: () -> Unit,
) : AudioPlayer {
    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state
    override val isAvailable = true

    private val main = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var listener: PlayerListener? = null
    private var ticker: Job? = null

    val exo: ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
        .setHandleAudioBecomingNoisy(true) // pause when headphones are unplugged
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()
        .also {
            it.addListener(exoListener())
            // A fixed audio session so the system equaliser and bass boost can attach to it.
            it.audioSessionId = androidx.media3.common.util.Util.generateAudioSessionIdV21(context)
        }

    private val equalizer: android.media.audiofx.Equalizer? by lazy {
        try { android.media.audiofx.Equalizer(0, exo.audioSessionId) } catch (e: RuntimeException) { null } // not supported on this device
    }
    private val bass: android.media.audiofx.BassBoost? by lazy {
        try { android.media.audiofx.BassBoost(0, exo.audioSessionId) } catch (e: RuntimeException) { null }
    }

    override val equalizerPresets: List<String>
        get() = equalizer?.let { eq -> (0 until eq.numberOfPresets).map { eq.getPresetName(it.toShort()) } }.orEmpty()

    override fun setEqualizer(preset: Int?) {
        main.launch {
            val eq = equalizer ?: return@launch
            if (preset == null) { eq.enabled = false } else { eq.usePreset(preset.toShort()); eq.enabled = true }
        }
    }

    override fun setBassBoost(strength: Int) {
        main.launch {
            val b = bass ?: return@launch
            if (strength <= 0) b.enabled = false else { if (b.strengthSupported) b.setStrength(strength.coerceIn(0, 1000).toShort()); b.enabled = true }
        }
    }

    /** Player given to the MediaSession: Next/Previous always enabled and sent to the controller. */
    val sessionPlayer: Player = object : ForwardingPlayer(exo) {
        override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
            .add(Player.COMMAND_SEEK_TO_NEXT).add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS).add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .build()
        override fun isCommandAvailable(command: Int) = availableCommands.contains(command)
        override fun seekToNext() { listener?.onNext() }
        override fun seekToNextMediaItem() { listener?.onNext() }
        override fun seekToPrevious() { listener?.onPrevious() }
        override fun seekToPreviousMediaItem() { listener?.onPrevious() }
    }

    override fun setListener(listener: PlayerListener) { this.listener = listener }

    override fun play(stream: ResolvedStream, meta: TrackMeta) {
        main.launch {
            val http = DefaultHttpDataSource.Factory()
                .setUserAgent(stream.headers["User-Agent"])
                .setDefaultRequestProperties(stream.headers - "User-Agent")
                .setAllowCrossProtocolRedirects(true)
            val item = MediaItem.Builder()
                .setUri(stream.url)
                .setMediaId(stream.videoId)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(meta.title)
                        .setArtist(meta.artist)
                        .setArtworkUri(meta.artworkUrl?.let(Uri::parse))
                        .build(),
                )
                .build()
            _state.value = PlayerState(PlaybackStatus.Buffering, title = meta.title)
            gain = meta.gain
            exo.volume = gain * userVolume
            // DefaultDataSource handles both the guest HTTP stream and downloaded files (file://).
            exo.setMediaSource(ProgressiveMediaSource.Factory(androidx.media3.datasource.DefaultDataSource.Factory(context, http)).createMediaSource(item))
            exo.prepare()
            exo.playWhenReady = true
            onPlaybackStart()
            startTicker()
        }
    }

    private fun exoListener() = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            sync()
            if (playbackState == Player.STATE_ENDED) listener?.onEnded()
        }
        override fun onIsPlayingChanged(isPlaying: Boolean) = sync()
        override fun onPlayerError(error: PlaybackException) {
            _state.update { it.copy(status = PlaybackStatus.Error, error = Redact.text("${error.errorCodeName}: ${error.cause?.message ?: error.message}")) }
        }
    }

    private fun sync() {
        val status = when {
            _state.value.status == PlaybackStatus.Error -> PlaybackStatus.Error
            exo.playbackState == Player.STATE_BUFFERING -> PlaybackStatus.Buffering
            exo.playbackState == Player.STATE_ENDED -> PlaybackStatus.Ended
            exo.isPlaying -> PlaybackStatus.Playing
            exo.playbackState == Player.STATE_READY -> PlaybackStatus.Paused
            else -> PlaybackStatus.Idle
        }
        _state.update { it.copy(status = status, positionMs = exo.currentPosition, durationMs = exo.duration.coerceAtLeast(0)) }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = main.launch { while (isActive) { sync(); delay(500) } }
    }

    private var gain = 1f
    private var userVolume = 1f
    override fun setVolume(volume: Float) { userVolume = volume; main.launch { exo.volume = gain * userVolume } }
    override fun setSpeed(speed: Float) { main.launch { exo.setPlaybackSpeed(speed.coerceIn(0.5f, 2f)) } }
    override fun setSkipSilence(on: Boolean) { main.launch { exo.skipSilenceEnabled = on } }

    override fun pause() { main.launch { exo.pause() } }
    override fun resume() { main.launch { exo.play() } }
    override fun seekTo(positionMs: Long) { main.launch { exo.seekTo(positionMs); sync() } }

    override fun stop() {
        main.launch {
            ticker?.cancel()
            exo.stop()
            exo.clearMediaItems()
            _state.value = PlayerState()
        }
    }

    override fun release() {
        ticker?.cancel()
        exo.release()
    }
}
