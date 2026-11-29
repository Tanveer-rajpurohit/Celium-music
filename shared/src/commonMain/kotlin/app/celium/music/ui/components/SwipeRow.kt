package app.celium.music.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Space
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Swipe a row right for [onSwipeRight] (Play next) or left for [onSwipeLeft] (Remove) (F124).
 * The row follows the finger up to a limit (then resists), triggers once past the threshold, and
 * always springs back on release. Both actions are also accessibility actions.
 * Don't use inside a horizontally scrolling shelf: the gestures would fight.
 */
@Composable
fun SwipeRow(
    modifier: Modifier = Modifier,
    rightLabel: String = "Play next",
    leftLabel: String = "Remove",
    onSwipeRight: (() -> Unit)? = null,
    onSwipeLeft: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    if (onSwipeRight == null && onSwipeLeft == null) { Box(modifier) { content() }; return }
    var width by remember { mutableFloatStateOf(1f) }
    var drag by remember { mutableFloatStateOf(0f) }        // raw finger distance
    val settle = remember { Animatable(0f) }                // used only for the spring back
    var settling by remember { mutableFloatStateOf(0f) }
    val limit = width * 0.32f
    val threshold = width * 0.22f
    // Rubber band: 1:1 until the limit, then a quarter of the extra distance.
    fun shown(raw: Float): Float {
        val a = abs(raw)
        return sign(raw) * if (a <= limit) a else limit + (a - limit) * 0.25f
    }
    val x = if (settling != 0f) settling else shown(drag)
    Box(
        modifier
            .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
            .semantics {
                customActions = listOfNotNull(
                    onSwipeRight?.let { CustomAccessibilityAction(rightLabel) { it(); true } },
                    onSwipeLeft?.let { CustomAccessibilityAction(leftLabel) { it(); true } },
                )
            },
    ) {
        if (abs(x) > 1f) {
            val right = x > 0
            val armed = abs(x) >= threshold
            Row(
                Modifier.matchParentSize().clip(RoundedCornerShape(Radius.l))
                    .background(if (right) CeliumColors.Accent else CeliumColors.Error)
                    .padding(horizontal = Space.l),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (right) androidx.compose.foundation.layout.Arrangement.Start else androidx.compose.foundation.layout.Arrangement.End,
            ) {
                BasicText(
                    if (right) rightLabel else leftLabel,
                    Modifier.graphicsLayer { val s = if (armed) 1.08f else 0.92f; scaleX = s; scaleY = s; alpha = if (armed) 1f else 0.7f },
                    style = CeliumType.Body.copy(color = if (right) CeliumColors.OnAccent else Color.White),
                )
            }
        }
        Box(
            Modifier
                .offset { IntOffset(x.roundToInt(), 0) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        val next = drag + delta
                        drag = when {
                            next > 0 && onSwipeRight == null -> 0f
                            next < 0 && onSwipeLeft == null -> 0f
                            else -> next
                        }
                    },
                    onDragStarted = { settle.stop(); settling = 0f },
                    onDragStopped = {
                        val end = shown(drag)
                        drag = 0f
                        when {
                            end >= threshold -> onSwipeRight?.invoke()
                            end <= -threshold -> onSwipeLeft?.invoke()
                        }
                        // Spring back to rest from wherever the finger let go.
                        settle.snapTo(end)
                        settling = end
                        settle.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)) { settling = value.takeIf { abs(it) > 0.5f } ?: 0f }
                        settling = 0f
                    },
                ),
        ) { content() }
    }
}
