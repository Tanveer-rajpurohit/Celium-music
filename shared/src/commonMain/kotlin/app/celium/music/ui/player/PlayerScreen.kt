package app.celium.music.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.celium.music.data.LibraryRepository
import app.celium.music.player.PlaybackController
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import app.celium.music.player.PlaybackStatus
import app.celium.music.player.RepeatMode
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.components.ArtBloom
import app.celium.music.ui.components.GlassCircleButton
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.RingPlayButton
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.celium.music.ui.components.Artwork
import app.celium.music.ui.components.SeekBar
import app.celium.music.ui.components.formatTime
import app.celium.music.ui.home.displayTitle
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Space

/** Full player (F023). Swipe down to close. Landscape/desktop puts art and controls side by side. */
@Composable
fun PlayerScreen(playback: PlaybackController, library: LibraryRepository, onClose: () -> Unit, onOpenQueue: () -> Unit) {
    val scope = rememberCoroutineScope()
    val np by playback.nowPlaying.collectAsStateWithLifecycle()
    val now = np
    Box(Modifier.fillMaxSize()) {
    now?.let { ArtBloom(it.song.thumbnailUrl, it.song.key, Modifier.fillMaxSize(), blur = 80.dp) }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(onDragStart = { total = 0f }, onDragEnd = { if (total > 150f) onClose() }) { _, dy -> total += dy }
            }
            .safeDrawingPadding()
            .padding(Space.l),
    ) {
        if (now == null) {
            Column { GlassCircleButton(Icon.Down, "Close player", onClose); BasicText("Nothing is playing.", style = CeliumType.Body) }
            return@Box
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth > maxHeight
            val artMax = maxHeight
            val art: @Composable (Modifier) -> Unit = { m -> Artwork(now.song.thumbnailUrl, m.aspectRatio(1f), RoundedCornerShape(Radius.l), sizePx = 1080) }
            val controls: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(Space.m)) {
                    BasicText(displayTitle(now.song), Modifier.semantics { heading() }, style = CeliumType.Display.copy(color = Color.White, fontSize = 28.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val liked by library.isLiked(now.song.videoId).collectAsState(false)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(now.song.artistLine, Modifier.weight(1f), style = CeliumType.Body.copy(color = Color.White.copy(alpha = 0.8f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        GlassCircleButton(if (liked) Icon.HeartFilled else Icon.Heart, if (liked) "Remove from Liked" else "Like", { scope.launch { library.setLiked(now.song, !liked) } }, tint = Color.White, glassTint = Color.White.copy(alpha = 0.18f))
                    }
                    val p = now.player
                    val position = if (now.restored) now.restoredPositionMs else p.positionMs
                    val duration = if (p.durationMs > 0) p.durationMs else (now.song.durationSec ?: 0) * 1000L
                    SeekBar(position, duration, onSeek = playback::seekTo)
                    Row(Modifier.fillMaxWidth()) {
                        BasicText(formatTime(position), style = CeliumType.Dots.copy(fontSize = 18.sp, color = Color.White))
                        Spacer(Modifier.weight(1f))
                        BasicText(formatTime(duration), style = CeliumType.Dots.copy(fontSize = 18.sp, color = Color.White.copy(alpha = 0.7f)))
                    }
                    when {
                        now.error != null -> BasicText(now.error, style = CeliumType.Body.copy(color = Color.White))
                        now.resolving -> BasicText("Loading…", style = CeliumType.Caption.copy(color = Color.White))
                        p.status == PlaybackStatus.Buffering -> BasicText("Buffering…", style = CeliumType.Caption.copy(color = Color.White))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        GlassCircleButton(Icon.Previous, "Previous", playback::previous, size = 60.dp, tint = Color.White, glassTint = Color.White.copy(alpha = 0.18f))
                        RingPlayButton(p.status == PlaybackStatus.Playing && now.error == null, onClick = playback::togglePause, size = 84.dp, enabled = !now.resolving)
                        GlassCircleButton(Icon.Next, "Next", playback::next, size = 60.dp, tint = Color.White, glassTint = Color.White.copy(alpha = 0.18f))
                    }
                    val q = now.queue
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        GlassCircleButton(Icon.Shuffle, if (q.shuffled) "Shuffle on" else "Shuffle off", { playback.setShuffle(!q.shuffled) }, tint = if (q.shuffled) CeliumColors.Accent else Color.White, glassTint = Color.White.copy(alpha = 0.18f))
                        GlassCircleButton(Icon.Repeat, when (q.repeat) { RepeatMode.Off -> "Repeat off"; RepeatMode.All -> "Repeat all"; RepeatMode.One -> "Repeat one" }, {
                            playback.setRepeat(RepeatMode.entries[(q.repeat.ordinal + 1) % RepeatMode.entries.size])
                        }, tint = if (q.repeat != RepeatMode.Off) CeliumColors.Accent else Color.White, glassTint = Color.White.copy(alpha = 0.18f))
                        GlassCircleButton(Icon.Queue, "Queue", onOpenQueue, tint = Color.White, glassTint = Color.White.copy(alpha = 0.18f))
                    }
                }
            }
            Column(Modifier.fillMaxSize()) {
                GlassCircleButton(Icon.Down, "Close player", onClose, tint = Color.White, glassTint = Color.White.copy(alpha = 0.18f))
                if (wide) {
                    Row(Modifier.fillMaxSize().padding(top = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.xl), verticalAlignment = Alignment.CenterVertically) {
                        art(Modifier.weight(1f).widthIn(max = artMax))
                        controls(Modifier.weight(1f))
                    }
                } else {
                    Column(Modifier.fillMaxSize().padding(top = Space.m), verticalArrangement = Arrangement.spacedBy(Space.l)) {
                        art(Modifier.fillMaxWidth())
                        controls(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
}
