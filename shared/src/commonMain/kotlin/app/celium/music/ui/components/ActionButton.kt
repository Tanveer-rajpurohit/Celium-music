package app.celium.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.LocalPalette
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space

/** Pill button in the reference style: white (or deep glass in dark) with a soft shadow and light rim. */
@Composable
fun ActionButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, primary: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    val dark = LocalPalette.current.isDark
    val bg = when {
        primary -> CeliumColors.Accent
        dark -> CeliumColors.SurfaceRaised
        else -> CeliumColors.SurfaceRaised
    }
    Box(
        modifier
            .shadow(if (enabled && !dark) 6.dp else 0.dp, shape, ambientColor = Color(0x22000000), spotColor = Color(0x22000000))
            .clip(shape)
            .background(if (enabled) bg else bg.copy(alpha = 0.5f))
            .border(1.dp, Color.White.copy(alpha = if (dark) 0.08f else 0.8f), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = Size.touchTarget)
            .padding(horizontal = Space.l, vertical = Space.s),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text,
            style = CeliumType.Body.copy(
                color = when { primary -> CeliumColors.OnAccent; enabled -> CeliumColors.TextPrimary; else -> CeliumColors.TextSecondary },
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}
