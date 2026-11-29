package app.celium.music.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.celium.music.player.NowPlaying
import app.celium.music.player.PlaybackStatus
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.components.Artwork
import app.celium.music.ui.components.glass
import app.celium.music.ui.home.displayTitle
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space

/** Now-playing bar. Becomes the glass mini player with the expand gesture in F023/F049. */
@Composable
fun NowPlayingBar(
    np: NowPlaying,
    onOpen: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().glass(RoundedCornerShape(Radius.m))
            // Swipe up to open the full player.
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(onDragStart = { total = 0f }, onDragEnd = { if (total < -60f) onOpen() }) { _, dy -> total += dy }
            },
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Size.nowPlayingBar).padding(Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).clickable(role = Role.Button, onClick = onOpen).semantics(mergeDescendants = true) { contentDescription = "Now playing ${displayTitle(np.song)}. Open player" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(np.song.thumbnailUrl, Modifier.size(Size.thumbSmall), sizePx = 144)
                Column(Modifier.weight(1f).padding(horizontal = Space.s)) {
                    BasicText(displayTitle(np.song), style = CeliumType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val line = when {
                        np.error != null -> np.error
                        np.resolving -> "Loading…"
                        np.restored -> "Paused · tap ▶ to resume"
                        np.player.status == PlaybackStatus.Buffering -> "Buffering…"
                        else -> np.song.artistLine
                    }
                    BasicText(line, style = CeliumType.Caption.copy(color = if (np.error != null) CeliumColors.Error else CeliumColors.TextSecondary), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            ActionButton("⏮", onClick = onPrevious)
            ActionButton(
                when {
                    np.error != null -> "Retry"
                    np.player.status == PlaybackStatus.Playing -> "⏸"
                    else -> "▶"
                },
                enabled = !np.resolving,
                onClick = onTogglePause,
            )
            ActionButton("⏭", onClick = onNext)
        }
        val p = np.player
        val fraction = if (p.durationMs > 0) (p.positionMs.toFloat() / p.durationMs).coerceIn(0f, 1f) else 0f
        Box(Modifier.fillMaxWidth().height(Space.xs / 2).background(CeliumColors.Placeholder)) {
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(CeliumColors.Accent))
        }
    }
}
