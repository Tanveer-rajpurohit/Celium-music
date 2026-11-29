package app.celium.music.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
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
 * Media3 ExoPlayer output. Sends the resolving client's headers (User-Agent) with every media
 * request, because googlevideo checks they match. Background playback service is F017.
 */
@OptIn(UnstableApi::class)
class ExoAudioPlayer(private val context: Context) : AudioPlayer {
    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state
    override val isAvailable = true

    private val main = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var player: ExoPlayer? = null
    private var ticker: Job? = null

    override fun play(stream: ResolvedStream) {
        main.launch {
            player?.release()
            val http = DefaultHttpDataSource.Factory()
                .setUserAgent(stream.headers["User-Agent"])
                .setDefaultRequestProperties(stream.headers - "User-Agent")
                .setAllowCrossProtocolRedirects(true)
            val exo = ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(http))
                .build()
            exo.addListener(listener)
            exo.setMediaItem(MediaItem.fromUri(stream.url))
            exo.prepare()
            exo.playWhenReady = true
            player = exo
            _state.value = PlayerState(PlaybackStatus.Buffering, title = stream.title)
            startTicker()
        }
    }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) = sync()
        override fun onIsPlayingChanged(isPlaying: Boolean) = sync()
        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(status = PlaybackStatus.Error, error = Redact.text("${error.errorCodeName}: ${error.cause?.message ?: error.message}"))
            }
        }
    }

    private fun sync() {
        val p = player ?: return
        val status = when {
            _state.value.status == PlaybackStatus.Error -> PlaybackStatus.Error
            p.playbackState == Player.STATE_BUFFERING -> PlaybackStatus.Buffering
            p.playbackState == Player.STATE_ENDED -> PlaybackStatus.Ended
            p.isPlaying -> PlaybackStatus.Playing
            p.playbackState == Player.STATE_READY -> PlaybackStatus.Paused
            else -> PlaybackStatus.Idle
        }
        _state.update { it.copy(status = status, positionMs = p.currentPosition, durationMs = p.duration.coerceAtLeast(0)) }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = main.launch { while (isActive) { sync(); delay(500) } }
    }

    override fun pause() { main.launch { player?.pause() } }
    override fun resume() { main.launch { player?.play() } }

    override fun stop() {
        main.launch {
            ticker?.cancel()
            player?.release()
            player = null
            _state.value = PlayerState()
        }
    }

    override fun release() = stop()
}
