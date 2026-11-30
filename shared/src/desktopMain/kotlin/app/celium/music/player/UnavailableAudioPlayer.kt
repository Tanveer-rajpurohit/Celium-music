package app.celium.music.player

import app.celium.music.sources.ytmusic.ResolvedStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Desktop audio output until the VLC player is built (F018). */
class UnavailableAudioPlayer : AudioPlayer {
    override val state: StateFlow<PlayerState> = MutableStateFlow(PlayerState())
    override val isAvailable = false
    override val unavailableReason = "To play music on desktop, install VLC media player (videolan.org, 64-bit) and restart Celium."
    override fun setListener(listener: PlayerListener) = Unit
    override fun play(stream: ResolvedStream, meta: TrackMeta) = Unit
    override fun seekTo(positionMs: Long) = Unit
    override fun pause() = Unit
    override fun resume() = Unit
    override fun stop() = Unit
    override fun release() = Unit
}
