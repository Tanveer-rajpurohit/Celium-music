package app.celium.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space
import coil3.compose.AsyncImage

/**
 * The only colour fields the app paints (reference: rondesignlab glass cards). Album art never
 * paints raw colours; it only picks which of these fits best ([glowFor]).
 * Each set is light → mid → deep.
 */
enum class Glow(val light: Color, val mid: Color, val deep: Color) {
    /** Deep navy into teal-cyan haze (the big "Flasks per day" card). */
    Ocean(Color(0xFF8FD3DF), Color(0xFF2F7F9E), Color(0xFF102A44)),
    /** Hot pink into dusty plum. */
    Magenta(Color(0xFFF7A6D8), Color(0xFFE25DB4), Color(0xFF5B3A5E)),
    /** Periwinkle into deep indigo. */
    Indigo(Color(0xFFC3CBFA), Color(0xFF6E7BE0), Color(0xFF2A2C7A)),
    /** Peach into flame orange. */
    Sunset(Color(0xFFFFD2A8), Color(0xFFF2803E), Color(0xFFB8361E)),
    /** Sea-glass green (the active tab pill). */
    Teal(Color(0xFFB4E6D6), Color(0xFF4E9C86), Color(0xFF173E3A));

    val list get() = listOf(light, mid, deep)
}

fun glowForSeed(seed: String): Glow = Glow.entries[(seed.hashCode() and 0x7fffffff) % Glow.entries.size]

/** Nearest curated glow to an art colour, by hue; greys fall back to Ocean. */
fun glowFor(c: Color?, seed: String = ""): Glow {
    if (c == null) return glowForSeed(seed)
    val max = maxOf(c.red, c.green, c.blue); val min = minOf(c.red, c.green, c.blue)
    val d = max - min
    if (d < 0.12f) return Glow.Ocean
    val h = when (max) {
        c.red -> 60f * (((c.green - c.blue) / d) % 6f)
        c.green -> 60f * ((c.blue - c.red) / d + 2f)
        else -> 60f * ((c.red - c.green) / d + 4f)
    }.let { if (it < 0) it + 360f else it }
    return when {
        h < 18f || h >= 330f -> Glow.Magenta
        h < 65f -> Glow.Sunset
        h < 165f -> Glow.Teal
        h < 215f -> Glow.Ocean
        h < 270f -> Glow.Indigo
        else -> Glow.Magenta
    }
}

/** Kept for callers that want a list of three colours (always from [Glow]). */
fun bloomColors(seed: String): List<Color> = glowForSeed(seed).list

/**
 * Soft frosted colour field: a deep base, a light bloom from the top-left, a mid-tone pool at the
 * bottom-right and a milky wash, like light through tinted glass.
 */
fun Modifier.meshGlow(glow: Glow): Modifier = this.drawBehind {
    val w = size.width; val h = size.height; val r = maxOf(w, h)
    drawRect(Brush.linearGradient(listOf(glow.mid, glow.deep), start = Offset(0f, 0f), end = Offset(w, h)))
    drawRect(Brush.radialGradient(listOf(glow.light.copy(alpha = 0.95f), glow.light.copy(alpha = 0f)), center = Offset(w * 0.15f, h * 0.1f), radius = r * 0.75f))
    drawRect(Brush.radialGradient(listOf(glow.mid.copy(alpha = 0.85f), glow.mid.copy(alpha = 0f)), center = Offset(w * 0.9f, h * 0.95f), radius = r * 0.6f))
    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.Transparent, Color.Black.copy(alpha = 0.18f))))
}

/**
 * The glowing field behind the player and big cards: a curated [Glow] chosen from the art, with
 * the art itself blown up, blurred and faded in so the photo's shapes show through the haze.
 */
@Composable
fun ArtBloom(url: String?, seed: String, modifier: Modifier = Modifier, blur: Dp = 48.dp, colors: List<Color>? = null, animated: Boolean = false) {
    val glow = glowFor(colors?.firstOrNull() ?: app.celium.music.ui.color.rememberArtColors(url)?.primary, seed)
    Box(if (animated) modifier else modifier.meshGlow(glow)) {
        if (animated) AnimatedGlow(glow, Modifier.fillMaxSize())
        if (url != null) AsyncImage(
            model = Thumbnails.sized(url, 120),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().scale(1.6f).blur(blur).graphicsLayer { alpha = 0.42f },
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.Transparent, glow.deep.copy(alpha = 0.45f)))))
    }
}

/** Big rounded gradient card (reference: "Superpower Score", "Biological age"). */
@Composable
fun GlowCard(
    url: String?,
    seed: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(Radius.xl),
    onClick: (() -> Unit)? = null,
    description: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val glow = glowFor(app.celium.music.ui.color.rememberArtColors(url)?.primary, seed).mid
    Box(
        modifier
            .shadow(18.dp, shape, ambientColor = glow, spotColor = glow)
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .then(if (description != null) Modifier.semantics(mergeDescendants = true) { contentDescription = description } else Modifier),
    ) {
        ArtBloom(url, seed, Modifier.matchParentSize())
        content()
    }
}

/** White rounded pill with a soft shadow (reference: "Robert R." contact pills). */
@Composable
fun PillSurface(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(Radius.l), content: @Composable BoxScope.() -> Unit) {
    val dark = app.celium.music.ui.theme.LocalPalette.current.isDark
    Box(
        modifier.shadow(if (dark) 0.dp else 10.dp, shape, ambientColor = Color(0x33000000), spotColor = Color(0x22000000))
            .clip(shape).background(CeliumColors.SurfaceRaised)
            .border(1.dp, Color.White.copy(alpha = if (dark) 0.06f else 0.7f), shape),
        content = content,
    )
}

/** Round frosted-glass button (reference: back / filter buttons). */
@Composable
fun GlassCircleButton(
    icon: Icon,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = Size.glassButton,
    tint: Color = CeliumColors.TextPrimary,
    glassTint: Color = CeliumColors.GlassTint,
) {
    Box(
        modifier.size(size).glass(CircleShape, glassTint).border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { LineIcon(icon, size = size * 0.42f, color = tint) }
}

/** The main play button: solid circle with a glowing gradient ring (reference: coin button). */
@Composable
fun RingPlayButton(playing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 64.dp, enabled: Boolean = true) {
    Box(
        modifier.size(size).clip(CircleShape)
            .background(Brush.sweepGradient(listOf(Glow.Magenta.mid, Glow.Sunset.mid, Glow.Teal.mid, Glow.Ocean.light, Glow.Indigo.mid, Glow.Magenta.mid)))
            .padding(size * 0.06f).clip(CircleShape).background(Color.White)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (playing) "Pause" else "Play" },
        contentAlignment = Alignment.Center,
    ) { LineIcon(if (playing) Icon.Pause else Icon.Play, size = size * 0.36f, color = Color(0xFF16181B)) }
}

/** Small frosted tag with an accent dot (reference: "Total", status chips). */
@Composable
fun Tag(text: String, modifier: Modifier = Modifier) = androidx.compose.foundation.layout.Row(
    modifier.clip(RoundedCornerShape(Radius.l)).background(CeliumColors.SurfaceRaised).border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(Radius.l))
        .padding(horizontal = Space.s + Space.xs, vertical = Space.xs),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(6.dp).clip(CircleShape).background(CeliumColors.Accent))
    BasicText(text, Modifier.padding(start = Space.s), style = CeliumType.Caption.copy(color = CeliumColors.TextPrimary))
}
