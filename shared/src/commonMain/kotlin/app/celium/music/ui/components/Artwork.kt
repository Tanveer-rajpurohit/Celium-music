package app.celium.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.Radius

/** Album/track art with a placeholder colour while loading. Decorative for screen readers. */
@Composable
fun Artwork(url: String?, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(Radius.s), sizePx: Int = 544) {
    AsyncImage(
        model = url?.let { Thumbnails.sized(it, sizePx) },
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(shape).background(CeliumColors.Placeholder),
    )
}

/** Requests thumbnails at the size shown instead of the original (F065). */
object Thumbnails {
    private val GOOGLE_SIZE = Regex("""=w\d+-h\d+[^/?]*$""")
    fun sized(url: String, px: Int): String = when {
        GOOGLE_SIZE.containsMatchIn(url) -> url.replace(GOOGLE_SIZE, "=w$px-h$px-l90-rj")
        else -> url
    }
}
