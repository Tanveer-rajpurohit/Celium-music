package app.celium.music.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.celium.music.resources.Res
import app.celium.music.resources.jersey10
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
    /** Hairline borders on outlined chips, cards and buttons. */
    val outline: Color = Color(0xFF2E2E33),
)

/** Near-black with grain and a lime accent (reference: Sona / Universe dark screens). */
val DarkPalette = Palette(
    background = Color(0xFF0A0A0B), surface = Color(0xFF141416), surfaceRaised = Color(0xFF1C1C1F),
    textPrimary = Color(0xFFF4F4F5), textSecondary = Color(0xFF8E8E96), accent = Color(0xFFD8F25B), onAccent = Color(0xFF0A0A0B),
    success = Color(0xFF5FD38D), warning = Color(0xFFF5C451), error = Color(0xFFFF6B6B),
    placeholder = Color(0xFF222226), scrim = Color(0xCC000000), glassTint = Color(0x8C18181B), isDark = true,
    outline = Color(0xFF2E2E33),
)

/** Light variant of the same system (off-white, ink text, lime accent). */
val LightPalette = Palette(
    background = Color(0xFFF2F2F0), surface = Color(0xFFFFFFFF), surfaceRaised = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF111113), textSecondary = Color(0xFF6E6E76), accent = Color(0xFFC6E33E), onAccent = Color(0xFF111113),
    success = Color(0xFF2E9E57), warning = Color(0xFF9A6B00), error = Color(0xFFD13A3A),
    placeholder = Color(0xFFE2E2DF), scrim = Color(0x80202226), glassTint = Color(0xB3FFFFFF), isDark = false,
    outline = Color(0xFFD9D9D5),
)

val LocalPalette = staticCompositionLocalOf { DarkPalette }

@Immutable
data class Fonts(val display: FontFamily, val body: FontFamily, val dots: FontFamily)

val LocalFonts = staticCompositionLocalOf { Fonts(FontFamily.Default, FontFamily.Default, FontFamily.Monospace) }

/** User accessibility preferences that change visuals (F062). */
@Immutable
data class VisualPrefs(val reduceTransparency: Boolean = false, val reduceMotion: Boolean = false)

val LocalVisualPrefs = staticCompositionLocalOf { VisualPrefs() }

enum class ThemeMode(val label: String) { System("Follow system"), Light("Light"), Dark("Dark"), Black("Black (AMOLED)") }

/** Accent colours offered in Settings > Appearance. */
enum class AccentChoice(val label: String, val argb: Long) {
    Lime("Lime", 0xFFD8F25B), Ocean("Ocean", 0xFF2C7A96), Teal("Sea glass", 0xFF4E9C86), Indigo("Indigo", 0xFF5A63D6), Magenta("Magenta", 0xFFD94FA8), Sunset("Sunset", 0xFFE8703A), Ink("Ink", 0xFF15181C),
}

enum class GlassLevel(val label: String) { Off("Off (solid)"), Subtle("Subtle"), Full("Full liquid glass") }
enum class PlayerBackground(val label: String) { Glow("Art glow"), Blur("Blurred art"), Solid("Plain") }
enum class FontChoice(val label: String) { Grotesk("Space Grotesk"), Inter("Inter"), System("System") }

/** Everything the user can customise about the look (Settings > Appearance). */
@Immutable
data class Appearance(
    val theme: ThemeMode = ThemeMode.Dark,
    val accent: AccentChoice = AccentChoice.Lime,
    /** Accent follows the playing song's album art. */
    val dynamicAccent: Boolean = false,
    val glass: GlassLevel = GlassLevel.Full,
    val playerBackground: PlayerBackground = PlayerBackground.Glow,
    val font: FontChoice = FontChoice.Grotesk,
    /** Grain texture over the background (reference look). */
    val grain: Boolean = true,
    val reduceMotion: Boolean = false,
    val swipeActions: Boolean = true,
    /** Lyrics text scale, 0.8–1.6. */
    val lyricsScale: Float = 1f,
    /** Breathing album art in the player. */
    val breathingArt: Boolean = false,
)

val LocalAppearance = staticCompositionLocalOf { Appearance() }

@Composable
fun CeliumTheme(
    prefs: VisualPrefs = VisualPrefs(),
    appearance: Appearance = Appearance(),
    /** Album-art colour used when [Appearance.dynamicAccent] is on. */
    artAccent: Color? = null,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (appearance.theme) { ThemeMode.System -> systemDark; ThemeMode.Light -> false; else -> true }
    val grotesk = FontFamily(
            Font(Res.font.space_grotesk_regular, FontWeight.Normal),
            Font(Res.font.space_grotesk_medium, FontWeight.Medium),
            Font(Res.font.space_grotesk_medium, FontWeight.SemiBold), // no SemiBold cut; Medium is closest
            Font(Res.font.space_grotesk_bold, FontWeight.Bold),
        )
    val inter = FontFamily(
            Font(Res.font.inter_regular, FontWeight.Normal),
            Font(Res.font.inter_medium, FontWeight.Medium),
            Font(Res.font.inter_semibold, FontWeight.SemiBold),
            Font(Res.font.inter_bold, FontWeight.Bold),
        )
    val fonts = Fonts(
        display = when (appearance.font) { FontChoice.Grotesk -> grotesk; FontChoice.Inter -> inter; FontChoice.System -> FontFamily.Default },
        body = if (appearance.font == FontChoice.System) FontFamily.Default else inter,
        dots = FontFamily(Font(Res.font.jersey10, FontWeight.Normal), Font(Res.font.jersey10, FontWeight.Bold)),
    )
    val base = when { !dark -> LightPalette; appearance.theme == ThemeMode.Black -> BlackPalette; else -> DarkPalette }
    // Ink is near-black: in dark themes use white so it stays visible.
    val chosen = Color(appearance.accent.argb).let { if (dark && appearance.accent == AccentChoice.Ink) Color(0xFFF2F5F7) else it }
    val accent = (if (appearance.dynamicAccent) artAccent else null) ?: chosen
    val palette = base.copy(accent = accent, onAccent = if (accent.luminance() > 0.5f) Color(0xFF16181B) else Color.White)
    val visual = prefs.copy(
        reduceTransparency = prefs.reduceTransparency || appearance.glass == GlassLevel.Off,
        reduceMotion = prefs.reduceMotion || appearance.reduceMotion,
    )
    CompositionLocalProvider(
        LocalPalette provides palette, LocalFonts provides fonts, LocalVisualPrefs provides visual, LocalAppearance provides appearance,
        content = content,
    )
}

/** Pure black for OLED screens. */
val BlackPalette = DarkPalette.copy(
    background = Color(0xFF000000), surface = Color(0xFF0D0D0F), surfaceRaised = Color(0xFF161618),
    placeholder = Color(0xFF1A1A1C), glassTint = Color(0x66161618),
)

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
    val Outline @Composable get() = LocalPalette.current.outline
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
    /** Pixel display font (Jersey 10) for screen titles and big numbers ("LIBRARY", "UP NEXT"). */
    val Pixel @Composable get() = TextStyle(color = CeliumColors.Accent, fontSize = 48.sp, lineHeight = 44.sp, fontFamily = LocalFonts.current.dots, letterSpacing = 1.sp)
    /** Pixel section header ("Quick picks", "SAVED ALBUMS"). */
    val PixelSection @Composable get() = TextStyle(color = CeliumColors.TextPrimary, fontSize = 30.sp, lineHeight = 30.sp, fontFamily = LocalFonts.current.dots, letterSpacing = 0.5.sp)
    /** Spaced small caps ("NOW PLAYING", "FEATURE MIX"). */
    val Kicker @Composable get() = TextStyle(color = CeliumColors.TextSecondary, fontSize = 11.sp, fontFamily = LocalFonts.current.body, fontWeight = FontWeight.Medium, letterSpacing = 3.sp)
    /** Times and counters: tabular figures so digits don't jump. */
    val Mono @Composable get() = TextStyle(color = CeliumColors.TextSecondary, fontSize = 12.sp, fontFamily = LocalFonts.current.body, fontFeatureSettings = "tnum", textAlign = TextAlign.Start)
}
