package app.celium.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space

/**
 * Seek bar: tap or drag to a position; the seek happens on release so audio doesn't stutter while
 * dragging. Screen readers can set the position directly.
 */
@Composable
fun SeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    fill: androidx.compose.ui.graphics.Color = CeliumColors.TextPrimary,
    track: androidx.compose.ui.graphics.Color = CeliumColors.Placeholder,
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var width by remember { mutableStateOf(1f) }
    val playing = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val shown = dragFraction ?: playing
    Box(
        modifier.fillMaxWidth().heightIn(min = Size.touchTarget)
            .pointerInput(durationMs) {
                width = size.width.toFloat().coerceAtLeast(1f)
                detectTapGestures { o -> if (durationMs > 0) onSeek(((o.x / width).coerceIn(0f, 1f) * durationMs).toLong()) }
            }
            .pointerInput(durationMs) {
                width = size.width.toFloat().coerceAtLeast(1f)
                detectHorizontalDragGestures(
                    onDragStart = { o -> dragFraction = (o.x / width).coerceIn(0f, 1f) },
                    onDragEnd = { dragFraction?.let { if (durationMs > 0) onSeek((it * durationMs).toLong()) }; dragFraction = null },
                    onDragCancel = { dragFraction = null },
                ) { change, _ -> dragFraction = (change.position.x / width).coerceIn(0f, 1f) }
            }
            .semantics {
                contentDescription = "Seek"
                progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f)
                setProgress { v -> if (durationMs > 0) onSeek((v * durationMs).toLong()); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxWidth().height(if (dragFraction != null) Space.s else Space.xs).clip(RoundedCornerShape(Space.xs)).background(track)) {
            Box(Modifier.fillMaxWidth(shown).fillMaxHeight().background(fill))
        }
    }
}

fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}
