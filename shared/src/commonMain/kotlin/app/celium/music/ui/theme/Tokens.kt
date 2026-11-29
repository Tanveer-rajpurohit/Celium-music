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
import app.celium.music.resources.doto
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

/** Deep blue-teal night (reference: dark glass screens). */
val DarkPalette = Palette(
    background = Color(0xFF0A141B), surface = Color(0xFF13222C), surfaceRaised = Color(0xFF1C2F3B),
    textPrimary = Color(0xFFF2F5F7), textSecondary = Color(0xFF93A4AF), accent = Color(0xFFD7F35A), onAccent = Color(0xFF10140A),
    success = Color(0xFF5FD38D), warning = Color(0xFFF5C451), error = Color(0xFFFF6B6B),
    placeholder = Color(0xFF1E2E38), scrim = Color(0xCC071016), glassTint = Color(0x661C2F3B), isDark = true,
)

/** Soft studio grey with white pills (reference: light product screens). */
val LightPalette = Palette(
    background = Color(0xFFE7E8EB), surface = Color(0xFFF8F8F9), surfaceRaised = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF16181B), textSecondary = Color(0xFF7A7F87), accent = Color(0xFFD7F35A), onAccent = Color(0xFF16181B),
    success = Color(0xFF2E9E57), warning = Color(0xFF9A6B00), error = Color(0xFFD13A3A),
    placeholder = Color(0xFFDCDDE1), scrim = Color(0x80202226), glassTint = Color(0x8CFFFFFF), isDark = false,
)

val LocalPalette = staticCompositionLocalOf { DarkPalette }

@Immutable
data class Fonts(val display: FontFamily, val body: FontFamily, val dots: FontFamily)

val LocalFonts = staticCompositionLocalOf { Fonts(FontFamily.Default, FontFamily.Default, FontFamily.Monospace) }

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
        dots = FontFamily(Font(Res.font.doto, FontWeight.Normal), Font(Res.font.doto, FontWeight.Bold)),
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
    val s = 10.dp
    val m = 18.dp
    val l = 28.dp
    /** Big squircle cards (reference: gradient cards). */
    val xl = 36.dp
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
    val glassButton = 48.dp
    val mixCard = 220.dp
    val pill = 64.dp
}

/**
 * Type scale 34 / 22 / 17 / 15 / 12. Light Space Grotesk for display (the references use thin,
 * airy headings), Inter for text, Doto dot-matrix for numbers.
 */
object CeliumType {
    val Display @Composable get() = TextStyle(color = CeliumColors.TextPrimary, fontSize = 34.sp, fontWeight = FontWeight.Normal, fontFamily = LocalFonts.current.display, letterSpacing = (-0.8).sp)
    val Title @Composable get() = TextStyle(color = CeliumColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Normal, fontFamily = LocalFonts.current.display, letterSpacing = (-0.3).sp)
    val Headline @Composable get() = TextStyle(color = CeliumColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = LocalFonts.current.body)
    val Body @Composable get() = TextStyle(color = CeliumColors.TextPrimary, fontSize = 15.sp, fontFamily = LocalFonts.current.body)
    val Caption @Composable get() = TextStyle(color = CeliumColors.TextSecondary, fontSize = 12.sp, fontFamily = LocalFonts.current.body)
    /** Dot-matrix numbers (counts, ranks, times). */
    val Dots @Composable get() = TextStyle(color = CeliumColors.TextPrimary, fontSize = 28.sp, fontFamily = LocalFonts.current.dots, fontWeight = FontWeight.Bold)
    /** Times and counters: tabular figures so digits don't jump. */
    val Mono @Composable get() = TextStyle(color = CeliumColors.TextSecondary, fontSize = 12.sp, fontFamily = LocalFonts.current.body, fontFeatureSettings = "tnum", textAlign = TextAlign.Start)
}
