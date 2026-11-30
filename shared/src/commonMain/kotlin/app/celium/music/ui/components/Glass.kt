package app.celium.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.LocalVisualPrefs
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

/** The backdrop that floating glass controls refract (the screen content). Null = no glass. */
val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * Liquid glass (F049, Kyant Backdrop): lens refraction at the edges, blur, vibrancy and a light tint
 * so labels stay readable. Only for floating controls (tab bar, mini player, sheets, search field).
 * Falls back to a solid surface when there's no backdrop or the user wants less transparency (F062).
 * On Android 12 the library draws blur only, and below 12 a plain tinted surface.
 */
@Composable
fun Modifier.glass(shape: Shape, tint: Color = CeliumColors.GlassTint): Modifier {
    val backdrop = LocalBackdrop.current
    if (LocalVisualPrefs.current.reduceTransparency) return this.clip(shape).background(CeliumColors.SurfaceRaised)
    // No backdrop to refract (e.g. over the player's own glow): frosted tint only.
    if (backdrop == null) return this.clip(shape).background(tint)
    val full = app.celium.music.ui.theme.LocalAppearance.current.glass == app.celium.music.ui.theme.GlassLevel.Full
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(if (full) 6.dp.toPx() else 14.dp.toPx())
            // Subtle: frosted blur only; Full: refraction at the edges too.
            if (full) lens(14.dp.toPx(), 28.dp.toPx())
        },
        onDrawSurface = { drawRect(tint) },
    )
}
