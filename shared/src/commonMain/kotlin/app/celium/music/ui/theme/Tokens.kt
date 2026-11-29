package app.celium.music.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Design tokens (first version; the full system with fonts and light/dark is F046–F048).
 * Use these instead of literal colours, sizes or dp values.
 */
object CeliumColors {
    val Background = Color(0xFF0B0B0F)
    val Surface = Color(0xFF17171D)
    val SurfaceRaised = Color(0xFF22222A)
    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xFFA1A1AA)
    val Accent = Color(0xFFFF4D6D)
    val Success = Color(0xFF34C759)
    val Warning = Color(0xFFFFCC00)
    val Placeholder = Color(0xFF2A2A33)
    val Scrim = Color(0xCC0B0B0F)
    val Error = Color(0xFFFF453A)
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

/** Type scale 34 / 22 / 17 / 15 / 12. Fonts arrive with F047. */
object CeliumType {
    val Display = TextStyle(color = CeliumColors.TextPrimary, fontSize = 34.sp, fontWeight = FontWeight.Bold)
    val Title = TextStyle(color = CeliumColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    val Headline = TextStyle(color = CeliumColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    val Body = TextStyle(color = CeliumColors.TextPrimary, fontSize = 15.sp)
    val Caption = TextStyle(color = CeliumColors.TextSecondary, fontSize = 12.sp)
    val Mono = TextStyle(color = CeliumColors.TextSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
}
