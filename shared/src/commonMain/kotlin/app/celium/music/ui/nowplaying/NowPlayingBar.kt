package app.celium.music.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.celium.music.player.NowPlaying
import app.celium.music.player.PlaybackStatus
import app.celium.music.ui.components.GradedArt
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.RowIconButton
import app.celium.music.ui.components.glass
import app.celium.music.ui.components.glassCard
import app.celium.music.ui.home.displayTitle
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Space

/** Floating glass mini player: art, title, ♡, play/pause, and a thin lime progress line. Tap or swipe up opens the player. */
@Composable
fun NowPlayingBar(
    np: NowPlaying,
    liked: Boolean,
    onOpen: () -> Unit,
    onToggleLike: () -> Unit,
    onTogglePause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    /** Merged with the collapsed tab bar: no ♡, a bit shorter, no outer padding. */
    compact: Boolean = false,
) {
    val shape = RoundedCornerShape(if (compact) 50 else 20)
    Column(
        modifier.then(if (compact) Modifier else Modifier.padding(horizontal = Space.s)).fillMaxWidth().glass(shape).glassCard(shape)
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(onDragStart = { total = 0f }, onDragEnd = { if (total < -60f) onOpen() }) { _, dy -> total += dy }
            },
    ) {
        Row(Modifier.fillMaxWidth().height(if (compact) 56.dp else 64.dp).padding(start = Space.s, end = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onOpen)
                    .semantics(mergeDescendants = true) { contentDescription = "Now playing ${displayTitle(np.song)}. Open player" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GradedArt(np.song.thumbnailUrl, Modifier.size(if (compact) 40.dp else 48.dp), if (compact) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(10.dp), sizePx = 144)
                Column(Modifier.weight(1f).padding(horizontal = Space.m)) {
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
            if (!compact) RowIconButton(if (liked) Icon.HeartFilled else Icon.Heart, if (liked) "Remove from Liked" else "Like", onToggleLike, tint = if (liked) CeliumColors.Accent else CeliumColors.TextPrimary)
            val playing = np.player.status == PlaybackStatus.Playing && np.error == null
            RowIconButton(if (playing) Icon.Pause else Icon.Play, if (playing) "Pause" else "Play", onTogglePause, tint = CeliumColors.TextPrimary)
            RowIconButton(Icon.Next, "Next", onNext, tint = CeliumColors.TextPrimary)
        }
        if (compact) return@Column
        val p = np.player
        val fraction = if (p.durationMs > 0) (p.positionMs.toFloat() / p.durationMs).coerceIn(0f, 1f) else 0f
        Box(Modifier.padding(horizontal = Space.m).fillMaxWidth().height(2.dp).clip(RoundedCornerShape(50)).background(CeliumColors.Outline)) {
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(CeliumColors.Accent))
        }
        Box(Modifier.height(6.dp))
    }
}
