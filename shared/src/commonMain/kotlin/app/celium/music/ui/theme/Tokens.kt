package app.celium.music.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.celium.music.resources.Res
import app.celium.music.resources.inter_bold
import app.celium.music.resources.inter_medium
import app.celium.music.resources.inter_regular
import app.celium.music.resources.inter_semibold
import app.celium.music.resources.space_grotesk_bold
import app.celium.music.resources.space_grotesk_medium
import app.celium.music.resources.space_grotesk_regular
import org.jetbrains.compose.resources.Font

/**
 * Design tokens (F046–F048). Use these instead of literal colours, sizes or dp values.
 * Colours follow the system light/dark setting; colour from album art is layered on top later.
 */
@Immutable
data class Palette(
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val placeholder: Color,
    val scrim: Color,
    /** Tint laid over liquid glass so text on it stays readable. */
    val glassTint: Color,
    val isDark: Boolean,
)

val DarkPalette = Palette(
    background = Color(0xFF0B0B0F), surface = Color(0xFF17171D), surfaceRaised = Color(0xFF22222A),
    textPrimary = Color(0xFFF5F5F7), textSecondary = Color(0xFFA1A1AA), accent = Color(0xFFFF4D6D), onAccent = Color(0xFF14080B),
    success = Color(0xFF34C759), warning = Color(0xFFFFCC00), error = Color(0xFFFF453A),
    placeholder = Color(0xFF2A2A33), scrim = Color(0xCC0B0B0F), glassTint = Color(0x8C17171D), isDark = true,
)

val LightPalette = Palette(
    background = Color(0xFFF6F6F8), surface = Color(0xFFFFFFFF), surfaceRaised = Color(0xFFECECF1),
    textPrimary = Color(0xFF111114), textSecondary = Color(0xFF5E5E68), accent = Color(0xFFD81B47), onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF1E8E3E), warning = Color(0xFF9A6B00), error = Color(0xFFC62828),
    placeholder = Color(0xFFE2E2E8), scrim = Color(0x99000000), glassTint = Color(0xA6FFFFFF), isDark = false,
)

val LocalPalette = staticCompositionLocalOf { DarkPalette }

@Immutable
data class Fonts(val display: FontFamily, val body: FontFamily)

val LocalFonts = staticCompositionLocalOf { Fonts(FontFamily.Default, FontFamily.Default) }

/** User accessibility preferences that change visuals (F062). */
@Immutable
data class VisualPrefs(val reduceTransparency: Boolean = false, val reduceMotion: Boolean = false)

val LocalVisualPrefs = staticCompositionLocalOf { VisualPrefs() }

@Composable
fun CeliumTheme(prefs: VisualPrefs = VisualPrefs(), dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val fonts = Fonts(
        display = FontFamily(
            Font(Res.font.space_grotesk_regular, FontWeight.Normal),
            Font(Res.font.space_grotesk_medium, FontWeight.Medium),
            Font(Res.font.space_grotesk_medium, FontWeight.SemiBold), // no SemiBold cut; Medium is closest
            Font(Res.font.space_grotesk_bold, FontWeight.Bold),
        ),
        body = FontFamily(
            Font(Res.font.inter_regular, FontWeight.Normal),
            Font(Res.font.inter_medium, FontWeight.Medium),
            Font(Res.font.inter_semibold, FontWeight.SemiBold),
            Font(Res.font.inter_bold, FontWeight.Bold),
        ),
    )
    CompositionLocalProvider(LocalPalette provides if (dark) DarkPalette else LightPalette, LocalFonts provides fonts, LocalVisualPrefs provides prefs, content = content)
}

/** Current palette colours (read inside composables). */
object CeliumColors {
    val Background @Composable get() = LocalPalette.current.background
    val Surface @Composable get() = LocalPalette.current.surface
    val SurfaceRaised @Composable get() = LocalPalette.current.surfaceRaised
    val TextPrimary @Composable get() = LocalPalette.current.textPrimary
    val TextSecondary @Composable get() = LocalPalette.current.textSecondary
    val Accent @Composable get() = LocalPalette.current.accent
    val OnAccent @Composable get() = LocalPalette.current.onAccent
    val Success @Composable get() = LocalPalette.current.success
    val Warning @Composable get() = LocalPalette.current.warning
    val Error @Composable get() = LocalPalette.current.error
    val Placeholder @Composable get() = LocalPalette.current.placeholder
    val Scrim @Composable get() = LocalPalette.current.scrim
    val GlassTint @Composable get() = LocalPalette.current.glassTint
}

/** 4/8 spacing scale. */
object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 16.dp
    val l = 24.dp
    val xl = 32.dp
}

object Radius {
    val s = 8.dp
    val m = 14.dp
    val l = 22.dp
}

/** Component sizes. */
object Size {
    val touchTarget = 48.dp
    val thumbSmall = 48.dp
    val card = 156.dp
    val cardWide = 280.dp
    val artist = 120.dp
    val hero = 220.dp
    val nowPlayingBar = 64.dp
    val tabBar = 56.dp
    val moodTile = 52.dp
}

/** Type scale 34 / 22 / 17 / 15 / 12. Space Grotesk for display, Inter for everything else. */
object CeliumType {
    val Display @Composable get() = TextStyle(color = CeliumColors.TextPrimary, fontSize = 34.sp, fontWeight = FontWeight.Bold, fontFamily = LocalFonts.current.display, letterSpacing = (-0.5).sp)
    val Title @Composable get() = TextStyle(color = CeliumColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = LocalFonts.current.display)
    val Headline @Composable get() = TextStyle(color = CeliumColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = LocalFonts.current.body)
    val Body @Composable get() = TextStyle(color = CeliumColors.TextPrimary, fontSize = 15.sp, fontFamily = LocalFonts.current.body)
    val Caption @Composable get() = TextStyle(color = CeliumColors.TextSecondary, fontSize = 12.sp, fontFamily = LocalFonts.current.body)
    /** Times and counters: tabular figures so digits don't jump. */
    val Mono @Composable get() = TextStyle(color = CeliumColors.TextSecondary, fontSize = 12.sp, fontFamily = LocalFonts.current.body, fontFeatureSettings = "tnum", textAlign = TextAlign.Start)
}
