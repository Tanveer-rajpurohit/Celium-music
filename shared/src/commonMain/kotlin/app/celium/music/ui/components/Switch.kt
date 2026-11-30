package app.celium.music.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space

/**
 * Switch with a springy thumb that stretches while it travels (iOS-style). Pressing widens the
 * thumb, letting go snaps it across with a small overshoot.
 */
@Composable
fun CeliumSwitch(checked: Boolean, modifier: Modifier = Modifier, interaction: MutableInteractionSource = remember { MutableInteractionSource() }) {
    val pressed by interaction.collectIsPressedAsState()
    val trackW = 52.dp
    val thumb = 26.dp
    val thumbW by animateDpAsState(if (pressed) thumb + 8.dp else thumb, spring(dampingRatio = 0.7f, stiffness = 700f))
    val x by animateDpAsState(if (checked) trackW - thumbW - 3.dp else 3.dp, spring(dampingRatio = 0.62f, stiffness = 420f))
    val track by animateColorAsState(if (checked) CeliumColors.Accent else CeliumColors.Placeholder)
    Box(modifier.width(trackW).size(trackW, 32.dp).clip(RoundedCornerShape(50)).background(track), contentAlignment = Alignment.CenterStart) {
        Box(
            Modifier.offset(x = x).size(thumbW, thumb).shadow(3.dp, RoundedCornerShape(50)).clip(RoundedCornerShape(50)).background(Color.White),
        )
    }
}

/** A settings row: label (+ optional hint) on the left, switch on the right. The whole row toggles. */
@Composable
fun SwitchRow(label: String, checked: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .clickable(interactionSource = source, indication = null, role = Role.Switch) { onChange(!checked) }
            .semantics(mergeDescendants = true) { stateDescription = if (checked) "On" else "Off" }
            .heightIn(min = Size.touchTarget).padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(label, style = CeliumType.Body)
            hint?.let { BasicText(it, style = CeliumType.Caption) }
        }
        CeliumSwitch(checked, interaction = source)
    }
}
