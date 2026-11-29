package app.celium.music.ui.nowplaying

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import app.celium.music.player.NowPlaying
import app.celium.music.player.PlaybackStatus
import app.celium.music.ui.components.Artwork
import app.celium.music.ui.components.GlassCircleButton
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.RingPlayButton
import app.celium.music.ui.components.glass
import app.celium.music.ui.home.displayTitle
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space

/** Floating glass mini player: round art, ring play button, next. Tap or swipe up opens the player. */
@Composable
fun NowPlayingBar(
    np: NowPlaying,
    onOpen: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    Column(
        modifier.padding(horizontal = Space.s).fillMaxWidth().glass(shape).border(1.dp, Color.White.copy(alpha = 0.3f), shape)
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(onDragStart = { total = 0f }, onDragEnd = { if (total < -60f) onOpen() }) { _, dy -> total += dy }
            },
    ) {
        Row(Modifier.fillMaxWidth().height(Size.nowPlayingBar).padding(horizontal = Space.s), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onOpen)
                    .semantics(mergeDescendants = true) { contentDescription = "Now playing ${displayTitle(np.song)}. Open player" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(np.song.thumbnailUrl, Modifier.size(Size.thumbSmall), CircleShape, sizePx = 144)
                Column(Modifier.weight(1f).padding(horizontal = Space.s)) {
                    BasicText(displayTitle(np.song), style = CeliumType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val line = when {
                        np.error != null -> np.error
                        np.resolving -> "Loading…"
                        np.restored -> "Paused · tap play to resume"
                        np.player.status == PlaybackStatus.Buffering -> "Buffering…"
                        else -> np.song.artistLine
                    }
                    BasicText(line, style = CeliumType.Caption.copy(color = if (np.error != null) CeliumColors.Error else CeliumColors.TextSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            RingPlayButton(np.player.status == PlaybackStatus.Playing && np.error == null, onClick = onTogglePause, size = 46.dp, enabled = !np.resolving)
            Spacer(Modifier.width(Space.xs))
            GlassCircleButton(Icon.Next, "Next", onNext, size = 44.dp)
        }
        val p = np.player
        val fraction = if (p.durationMs > 0) (p.positionMs.toFloat() / p.durationMs).coerceIn(0f, 1f) else 0f
        Box(Modifier.padding(horizontal = Space.xl).fillMaxWidth().height(2.dp).clip(RoundedCornerShape(50)).background(CeliumColors.Placeholder)) {
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(CeliumColors.Accent))
        }
        Spacer(Modifier.height(Space.xs))
    }
}
