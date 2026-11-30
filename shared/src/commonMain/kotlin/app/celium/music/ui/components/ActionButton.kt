package app.celium.music.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.LocalPalette
import app.celium.music.ui.theme.Space

/** How a [ActionButton] is filled. All variants share one shape, height and type size. */
enum class ButtonStyle { Solid, Accent, Glass, Ghost }

/** Height of every pill button in the app, so rows of buttons line up. */
val ButtonHeight = 44.dp

/**
 * The one pill button of the app: optional icon + label on one line (never wraps), soft press
 * scale. [primary] is the lime call-to-action.
 */
@Composable
fun ActionButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    icon: Icon? = null,
    style: ButtonStyle = if (primary) ButtonStyle.Accent else ButtonStyle.Solid,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    val dark = LocalPalette.current.isDark
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, spring(dampingRatio = 0.6f, stiffness = 600f))
    val bg = when (style) {
        ButtonStyle.Accent -> CeliumColors.Accent
        ButtonStyle.Solid -> CeliumColors.SurfaceRaised
        ButtonStyle.Glass -> if (dark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.05f)
        ButtonStyle.Ghost -> Color.Transparent
    }
    val fg = when {
        !enabled -> CeliumColors.TextSecondary
        style == ButtonStyle.Accent -> CeliumColors.OnAccent
        else -> CeliumColors.TextPrimary
    }
    Row(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow(if (enabled && !dark && style == ButtonStyle.Solid) 4.dp else 0.dp, shape, ambientColor = Color(0x1A000000), spotColor = Color(0x1A000000))
            .clip(shape)
            .background(if (enabled) bg else bg.copy(alpha = bg.alpha * 0.5f))
            .then(if (style == ButtonStyle.Ghost) Modifier else Modifier.border(1.dp, if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f), shape))
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .height(ButtonHeight)
            .padding(horizontal = if (text.isEmpty()) Space.s + Space.xs else Space.m + Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.s, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { LineIcon(it, size = 18.dp, color = fg) }
        if (text.isNotEmpty()) BasicText(
            text,
            style = CeliumType.Body.copy(color = fg, fontWeight = FontWeight.Medium),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
