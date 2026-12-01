package app.celium.music.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.celium.music.ui.color.rememberArtColors
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Space

/** Back button on the left, optional ⋮ on the right. Used at the top of every pushed page. */
@Composable
fun TopBar(onBack: () -> Unit, title: String? = null, onMore: (() -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().padding(horizontal = Space.m),
    verticalAlignment = Alignment.CenterVertically,
) {
    GlassIcon(Icon.Back, "Back", onBack)
    BasicText(title.orEmpty(), Modifier.weight(1f).padding(horizontal = Space.m), style = CeliumType.Headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (onMore != null) GlassIcon(Icon.More, "More options", onMore) else Spacer(Modifier.size(44.dp))
}

/**
 * Album / playlist / mix header: big cover (or collage), title, subtitle and two equal buttons.
 * The cover casts a shadow in its own colour.
 */
@Composable
fun ListHeader(
    title: String,
    subtitle: String?,
    covers: List<String>,
    onPlay: (() -> Unit)?,
    onShuffle: (() -> Unit)?,
    coverSize: Dp = 232.dp,
    onDownload: (() -> Unit)? = null,
) = Column(Modifier.fillMaxWidth().padding(horizontal = Space.m), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.s)) {
    val glow = rememberArtColors(covers.firstOrNull())?.primary ?: CeliumColors.Placeholder
    val shape = RoundedCornerShape(24.dp)
    Box(Modifier.size(coverSize).shadow(24.dp, shape, ambientColor = glow, spotColor = glow).clip(shape)) {
        if (covers.size >= 4) Column {
            covers.take(4).chunked(2).forEach { row -> Row { row.forEach { GradedArt(it, Modifier.size(coverSize / 2), RoundedCornerShape(0.dp), sizePx = 300) } } }
        } else GradedArt(covers.firstOrNull(), Modifier.size(coverSize), RoundedCornerShape(0.dp), sizePx = 600)
    }
    BasicText(title, Modifier.padding(top = Space.s).semantics { heading() }, style = CeliumType.Pixel.copy(color = CeliumColors.TextPrimary, fontSize = 38.sp, lineHeight = 36.sp, textAlign = TextAlign.Center), maxLines = 2, overflow = TextOverflow.Ellipsis)
    subtitle?.takeIf { it.isNotBlank() }?.let { BasicText(it, style = CeliumType.Caption.copy(textAlign = TextAlign.Center), maxLines = 2, overflow = TextOverflow.Ellipsis) }
    if (onPlay != null || onShuffle != null) Row(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(top = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        onPlay?.let { ActionButton("Play", Modifier.weight(1f), icon = Icon.Play, primary = true, onClick = it) }
        onShuffle?.let { ActionButton("Shuffle", Modifier.weight(1f), icon = Icon.Shuffle, style = ButtonStyle.Glass, onClick = it) }
        onDownload?.let { GlassIcon(Icon.Download, "Download all", it) }
    }
}
