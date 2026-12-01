package app.celium.music.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.LocalAppearance
import app.celium.music.ui.theme.Space
import coil3.compose.AsyncImage
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import app.celium.music.resources.app_icon
import kotlin.random.Random

/** App name shown in the UI. */
const val APP_NAME = "Sona"

// ---------- Texture ----------

/** A 96×96 tile of random light specks, tiled as film grain. Built once. */
private val grainTile: ImageBitmap by lazy {
    val size = 96
    val bmp = ImageBitmap(size, size)
    val canvas = androidx.compose.ui.graphics.Canvas(bmp)
    val r = Random(7)
    val light = Paint().apply { color = Color.White.copy(alpha = 0.05f) }
    val dark = Paint().apply { color = Color.Black.copy(alpha = 0.08f) }
    val pts = { n: Int -> List(n) { Offset(r.nextInt(size).toFloat(), r.nextInt(size).toFloat()) } }
    canvas.drawPoints(PointMode.Points, pts(900), light)
    canvas.drawPoints(PointMode.Points, pts(900), dark)
    bmp
}

/** Film grain over whatever this modifier draws (off with Settings > Film grain). */
@Composable
fun Modifier.grain(): Modifier {
    if (!LocalAppearance.current.grain) return this
    val brush = remember { ShaderBrush(ImageShader(grainTile, TileMode.Repeated, TileMode.Repeated)) }
    return this.drawWithContent { drawContent(); drawRect(brush) }
}

/** Screen background: near-black with a faint cool light from the top (reference: Universe). */
@Composable
fun Modifier.sonaBackground(): Modifier {
    val bg = CeliumColors.Background
    val glow = if (app.celium.music.ui.theme.LocalPalette.current.isDark) Color(0xFF3A5A78).copy(alpha = 0.28f) else Color(0xFFCFE8DF).copy(alpha = 0.55f)
    val grain = LocalAppearance.current.grain
    val brush = remember { ShaderBrush(ImageShader(grainTile, TileMode.Repeated, TileMode.Repeated)) }
    // Grain goes under the content (drawBehind), never over text and buttons.
    return this.background(bg).background(Brush.radialGradient(listOf(glow, Color.Transparent), center = Offset(500f, -200f), radius = 1400f))
        .then(if (grain) Modifier.drawBehind { drawRect(brush) } else Modifier)
}

// ---------- Brand & sprites ----------

@Composable
fun Sprite(res: DrawableResource, size: Dp, modifier: Modifier = Modifier) =
    Image(painterResource(res), contentDescription = null, modifier = modifier.size(size))

/** The app's wordmark in the pixel font (reference: "Universe", "Mira"). */
@Composable
fun BrandMark(modifier: Modifier = Modifier, size: Int = 40) =
    BasicText(APP_NAME, modifier.semantics { heading() }, style = CeliumType.Pixel.copy(color = CeliumColors.TextPrimary, fontSize = size.sp, lineHeight = size.sp))

/** Pixel screen title in white ("Library", "Search", "Mood"). */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier, size: Int = 40) =
    BasicText(text, modifier.semantics { heading() }, style = CeliumType.Pixel.copy(color = CeliumColors.TextPrimary, fontSize = size.sp, lineHeight = (size * 0.95f).sp))

/** Onboarding only (Sona style): big lime uppercase pixel title. */
@Composable
fun OnboardingTitle(text: String, modifier: Modifier = Modifier, size: Int = 52) =
    BasicText(text.uppercase(), modifier.semantics { heading() }, style = CeliumType.Pixel.copy(fontSize = size.sp, lineHeight = (size * 0.9f).sp))

/** Section header in clean type with an optional "See all ›". */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, onSeeAll: (() -> Unit)? = null) = Row(
    modifier.fillMaxWidth().padding(horizontal = Space.m), verticalAlignment = Alignment.CenterVertically,
) {
    BasicText(title, Modifier.weight(1f).semantics { heading() }, style = CeliumType.Headline.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (onSeeAll != null) Row(
        Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onSeeAll).padding(horizontal = Space.s, vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText("See all", style = CeliumType.Caption.copy(color = CeliumColors.TextPrimary))
        LineIcon(Icon.ChevronRight, size = 14.dp, color = CeliumColors.TextPrimary)
    }
}

/** Onboarding progress: [total] dashes, the first [step] lit. */
@Composable
fun ProgressDashes(step: Int, total: Int = 3) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    repeat(total) { i -> Box(Modifier.size(width = 26.dp, height = 5.dp).clip(RoundedCornerShape(50)).background(if (i < step) CeliumColors.Accent else CeliumColors.Outline)) }
}

/** Frosted dark glass card with a hairline rim (reference: "My vibes songs", Mood cards). */
@Composable
fun Modifier.glassCard(shape: Shape = RoundedCornerShape(22.dp), selected: Boolean = false): Modifier {
    val dark = app.celium.music.ui.theme.LocalPalette.current.isDark
    return this.clip(shape)
        .background(if (dark) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.85f))
        .border(1.dp, if (selected) CeliumColors.Accent.copy(alpha = 0.8f) else if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f), shape)
}

/** Small lime pill with an icon ("▷ Play"). */
@Composable
fun LimePill(text: String, icon: Icon = Icon.Play, modifier: Modifier = Modifier, onClick: () -> Unit) = Row(
    modifier.height(38.dp).clip(RoundedCornerShape(50)).background(CeliumColors.Accent).clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.m),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
) {
    LineIcon(icon, size = 16.dp, color = CeliumColors.OnAccent)
    BasicText(text, style = CeliumType.Body.copy(color = CeliumColors.OnAccent, fontWeight = FontWeight.Medium))
}

/** Dark glass circle icon button (bell, shuffle, back). */
@Composable
fun GlassIcon(icon: Icon, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 44.dp, tint: Color = CeliumColors.TextPrimary) = Box(
    modifier.size(size).glassCard(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) { LineIcon(icon, size = size * 0.42f, color = tint) }

// ---------- Buttons & chips ----------

/** Full-width lime call to action with a trailing arrow ("Get started →"). */
@Composable
fun CtaButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(dampingRatio = 0.6f, stiffness = 600f))
    Row(
        modifier.fillMaxWidth().height(58.dp).graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else 0.45f }
            .clip(RoundedCornerShape(18.dp)).background(CeliumColors.Accent)
            .clickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(24.dp))
        BasicText(text, Modifier.weight(1f), style = CeliumType.Headline.copy(color = CeliumColors.OnAccent, fontSize = 18.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center))
        LineIcon(Icon.Back, Modifier.graphicsLayer { rotationZ = 180f }, size = 24.dp, color = CeliumColors.OnAccent)
    }
}

/** Outlined pill chip; lime-filled when selected ("For you", "Albums"). */
@Composable
fun Chip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = BasicText(
    label,
    modifier.clip(RoundedCornerShape(50))
        .then(if (selected) Modifier.background(CeliumColors.Accent) else Modifier.border(1.2.dp, CeliumColors.TextPrimary.copy(alpha = 0.55f), RoundedCornerShape(50)))
        .clickable(role = Role.Tab, onClick = onClick).semantics { this.selected = selected }
        .heightIn(min = 40.dp).padding(horizontal = Space.m + Space.xs, vertical = 10.dp),
    style = CeliumType.Body.copy(color = if (selected) CeliumColors.OnAccent else CeliumColors.TextPrimary, fontWeight = FontWeight.Medium),
    maxLines = 1,
)

/** Round outlined icon button (heart, download, ⋯ on list pages). */
@Composable
fun OutlineCircle(icon: Icon, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 48.dp, tint: Color = CeliumColors.TextPrimary) = Box(
    modifier.size(size).clip(CircleShape).border(1.2.dp, CeliumColors.TextPrimary.copy(alpha = 0.6f), CircleShape)
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) { LineIcon(icon, size = size * 0.42f, color = tint) }

/** Lime circle with a play triangle (Quick picks rows, card badges). */
@Composable
fun LimePlay(onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 36.dp, playing: Boolean = false, label: String = "Play") = Box(
    modifier.size(size).clip(CircleShape).background(CeliumColors.Accent).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) { LineIcon(if (playing) Icon.Pause else Icon.Play, size = size * 0.45f, color = CeliumColors.OnAccent) }

// ---------- Artwork ----------

/** A gentle grade on cover art: a bit more contrast and depth, like printed photos in the references. */
val ArtGrade: ColorFilter = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
    1.08f, 0f, 0f, 0f, -10f,
    0f, 1.06f, 0f, 0f, -10f,
    0f, 0f, 1.10f, 0f, -6f,
    0f, 0f, 0f, 1f, 0f,
)))

/** Black-and-white (artist photos in onboarding). */
val Grayscale: ColorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** Cover art with the grade and grain; [filter] overrides the grade (e.g. [Grayscale]). */
@Composable
fun GradedArt(url: String?, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(14.dp), sizePx: Int = 544, filter: ColorFilter? = ArtGrade, overlay: @Composable BoxScope.() -> Unit = {}) =
    Box(modifier.clip(shape).background(CeliumColors.Placeholder)) {
        AsyncImage(
            model = url?.let { Thumbnails.sized(it, sizePx) }, contentDescription = null, contentScale = ContentScale.Crop,
            colorFilter = filter, modifier = Modifier.matchParentSize().grain(),
        )
        overlay()
    }

/** The app icon (for the desktop window). */
@Composable
fun appIconPainter(): androidx.compose.ui.graphics.painter.Painter = painterResource(app.celium.music.resources.Res.drawable.app_icon)
