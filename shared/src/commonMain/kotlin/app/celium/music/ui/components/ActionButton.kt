package app.celium.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space

/** Plain text button, at least 48dp tall. */
@Composable
fun ActionButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    BasicText(
        text,
        modifier
            .clip(RoundedCornerShape(Radius.s))
            .background(if (enabled) CeliumColors.SurfaceRaised else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = Size.touchTarget)
            .padding(horizontal = Space.m, vertical = Space.s),
        style = CeliumType.Body.copy(color = if (enabled) CeliumColors.TextPrimary else CeliumColors.TextSecondary),
    )
}
