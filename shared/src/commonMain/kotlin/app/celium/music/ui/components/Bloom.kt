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

/** Gradient sets used when there's no art yet (and under the blurred art). Picked by a stable seed. */
private val FALLBACK = listOf(
    listOf(Color(0xFFFF5FA2), Color(0xFFFF9A3C), Color(0xFFFFD36E)),
    listOf(Color(0xFF2EC4B6), Color(0xFF3A7BD5), Color(0xFF9B8CFF)),
    listOf(Color(0xFF7BE495), Color(0xFF329D9C), Color(0xFF205072)),
    listOf(Color(0xFFFF8A65), Color(0xFFE040FB), Color(0xFF5C6BC0)),
    listOf(Color(0xFFB7F35A), Color(0xFF3BB273), Color(0xFF1B5E5A)),
)

fun bloomColors(seed: String): List<Color> = FALLBACK[(seed.hashCode() and 0x7fffffff) % FALLBACK.size]

/**
 * The glowing colour field of the reference cards: the album art blown up and blurred, over a
 * matching gradient. Gives every card the colours of its own music.
 */
@Composable
fun ArtBloom(url: String?, seed: String, modifier: Modifier = Modifier, blur: Dp = 48.dp, colors: List<Color>? = null) {
    val artColors = colors ?: app.celium.music.ui.color.rememberArtColors(url)?.list
    val colors = artColors ?: bloomColors(seed)
    Box(modifier.background(Brush.linearGradient(colors))) {
        if (url != null) AsyncImage(
            model = Thumbnails.sized(url, 120),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().scale(1.6f).blur(blur),
        )
        // A soft light wash so text on top stays readable (reference: milky highlights).
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent, Color.Black.copy(alpha = 0.28f)))))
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
    val glow = app.celium.music.ui.color.rememberArtColors(url)?.primary ?: bloomColors(seed)[1]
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
            .background(Brush.sweepGradient(listOf(Color(0xFFFF7AB6), Color(0xFFFFC46B), Color(0xFFD7F35A), Color(0xFF7ADCF5), Color(0xFFFF7AB6))))
            .padding(size * 0.06f).clip(CircleShape).background(Color.White)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (playing) "Pause" else "Play" },
        contentAlignment = Alignment.Center,
    ) { LineIcon(if (playing) Icon.Pause else Icon.Play, size = size * 0.36f, color = Color(0xFF16181B)) }
}

/** Small lime tag (reference: "Total", "Go Pro"). */
@Composable
fun LimeTag(text: String, modifier: Modifier = Modifier) = BasicText(
    text,
    modifier.clip(RoundedCornerShape(Radius.l)).background(CeliumColors.Accent).padding(horizontal = Space.s, vertical = Space.xs / 2),
    style = CeliumType.Caption.copy(color = CeliumColors.OnAccent),
)
