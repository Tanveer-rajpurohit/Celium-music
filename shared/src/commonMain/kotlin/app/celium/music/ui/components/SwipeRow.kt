package app.celium.music.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Space
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Swipe a row right for [onSwipeRight] (e.g. Play next) or left for [onSwipeLeft] (e.g. Remove)
 * (F124). Both actions are also exposed as accessibility actions, so screen-reader users don't
 * need to swipe. Passing null disables that direction.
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
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val width = remember { floatArrayOf(1f) }
    val threshold = { width[0] * 0.3f }
    Box(
        modifier
            .onSizeChanged { width[0] = it.width.toFloat().coerceAtLeast(1f) }
            .semantics {
                customActions = listOfNotNull(
                    onSwipeRight?.let { CustomAccessibilityAction(rightLabel) { it(); true } },
                    onSwipeLeft?.let { CustomAccessibilityAction(leftLabel) { it(); true } },
                )
            },
    ) {
        val x = offset.value
        if (abs(x) > 1f) {
            val right = x > 0
            Box(
                Modifier.matchParentSize().clip(RoundedCornerShape(Radius.s))
                    .background(if (right) CeliumColors.Accent else CeliumColors.Error)
                    .padding(horizontal = Space.m),
                contentAlignment = if (right) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                BasicText(if (right) rightLabel else leftLabel, style = CeliumType.Body)
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        val next = offset.value + delta
                        val allowed = (next > 0 && onSwipeRight != null) || (next < 0 && onSwipeLeft != null)
                        scope.launch { offset.snapTo(if (allowed) next else 0f) }
                    },
                    onDragStopped = {
                        val x = offset.value
                        when {
                            x > threshold() -> onSwipeRight?.invoke()
                            x < -threshold() -> onSwipeLeft?.invoke()
                        }
                        offset.animateTo(0f)
                    },
                ),
        ) { content() }
    }
}
