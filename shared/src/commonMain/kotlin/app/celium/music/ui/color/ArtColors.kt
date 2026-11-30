package app.celium.music.ui.color

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import coil3.Image
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import kotlin.math.max
import kotlin.math.min

/** Colours taken from album art so the UI matches the music (user request). */
data class ArtColors(val primary: Color, val secondary: Color, val tertiary: Color) {
    val list get() = listOf(primary, secondary, tertiary)
}

/** ARGB pixels sampled on a small grid (platform code reads the bitmap). */
expect fun samplePixels(image: Image, grid: Int = 24): IntArray

/**
 * Picks three pleasant colours: the most vivid hue cluster, a second distinct hue, and a deep
 * version of the main colour for depth. Greys and near-black/white pixels are ignored so faces and
 * borders don't wash the palette out.
 */
fun extractArtColors(pixels: IntArray): ArtColors? {
    data class Hsv(val h: Float, val s: Float, val v: Float, val argb: Int)
    val hsv = pixels.map { p ->
        val r = (p shr 16 and 0xff) / 255f; val g = (p shr 8 and 0xff) / 255f; val b = (p and 0xff) / 255f
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val d = mx - mn
        val h = when {
            d == 0f -> 0f
            mx == r -> 60f * (((g - b) / d) % 6f)
            mx == g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }.let { if (it < 0) it + 360f else it }
        Hsv(h, if (mx == 0f) 0f else d / mx, mx, p)
    }
    val colourful = hsv.filter { it.s > 0.18f && it.v in 0.18f..0.98f }
    if (colourful.size < pixels.size / 20) {
        // Mostly grey art: use its average brightness with a cool tint.
        val avg = hsv.map { it.v }.average().toFloat()
        val base = Color.hsv(220f, 0.18f, avg.coerceIn(0.25f, 0.75f))
        return ArtColors(base, Color.hsv(260f, 0.22f, (avg + 0.1f).coerceAtMost(0.9f)), Color.hsv(220f, 0.3f, 0.18f))
    }
    // 12 hue buckets weighted by saturation x value.
    val buckets = Array(12) { mutableListOf<Hsv>() }
    colourful.forEach { buckets[((it.h / 30f).toInt()).coerceIn(0, 11)] += it }
    val ranked = buckets.withIndex().filter { it.value.isNotEmpty() }
        .sortedByDescending { b -> b.value.sumOf { (it.s * it.v).toDouble() } }
    fun avg(list: List<Hsv>): Color {
        val h = list.map { it.h }.average().toFloat(); val s = list.map { it.s }.average().toFloat(); val v = list.map { it.v }.average().toFloat()
        return Color.hsv(h, s.coerceIn(0.35f, 0.9f), v.coerceIn(0.45f, 0.95f))
    }
    val main = ranked.first()
    val second = ranked.drop(1).firstOrNull { kotlin.math.abs(it.index - main.index).let { d -> min(d, 12 - d) } >= 2 } ?: ranked.getOrNull(1) ?: main
    val p = avg(main.value)
    val mh = main.value.map { it.h }.average().toFloat()
    return ArtColors(p, avg(second.value), Color.hsv(mh, 0.6f, 0.22f))
}

/** Loads a small copy of the art and extracts its colours; null until ready or when there's no art. */
@Composable
fun rememberArtColors(url: String?): ArtColors? {
    val ctx = LocalPlatformContext.current
    var colors by remember(url) { mutableStateOf(url?.let { ArtColorCache.get(it) }) }
    LaunchedEffect(url) {
        if (url == null || colors != null) return@LaunchedEffect
        val req = ImageRequest.Builder(ctx).data(app.celium.music.ui.components.Thumbnails.sized(url, 96)).size(48).build()
        val result = SingletonImageLoader.get(ctx).execute(req) as? SuccessResult ?: return@LaunchedEffect
        // Off the UI thread: sampling a bitmap on the main thread made scrolling and startup stutter.
        val extracted = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { runCatching { extractArtColors(samplePixels(result.image)) }.getOrNull() } ?: return@LaunchedEffect
        ArtColorCache.put(url, extracted)
        colors = extracted
    }
    return colors
}

/** Small in-memory cache so scrolling back doesn't re-analyse art. */
object ArtColorCache {
    private val map = LinkedHashMap<String, ArtColors>()
    fun get(url: String) = map[url]
    fun put(url: String, c: ArtColors) { map[url] = c; while (map.size > 300) map.remove(map.keys.first()) }
}
