package app.celium.music.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.celium.music.ui.theme.CeliumColors

/** Thin line icons drawn in code (one consistent family, no icon font). */
enum class Icon { Home, Search, Library, Play, Pause, Next, Previous, Heart, HeartFilled, Plus, Back, Down, Settings, Shuffle, Repeat, Queue, Close, Up, More, Check, PlaylistAdd, Trash, Edit, Radio, Lyrics, Timer, ChevronRight, Sparkle, Palette, Person, Album, Share, Send, Download, Equalizer }

@Composable
fun LineIcon(icon: Icon, modifier: Modifier = Modifier, size: Dp = 22.dp, color: Color = CeliumColors.TextPrimary) {
    Canvas(modifier.size(size)) { drawIcon(icon, color) }
}

private fun DrawScope.drawIcon(icon: Icon, color: Color) {
    val w = size.width
    val s = Stroke(width = w * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(x: Float, y: Float) = Offset(x * w, y * w)
    fun line(a: Offset, b: Offset) = drawLine(color, a, b, s.width, StrokeCap.Round)
    fun path(fill: Boolean = false, block: Path.() -> Unit) { val pa = Path().apply(block); if (fill) drawPath(pa, color) else drawPath(pa, color, style = s) }
    when (icon) {
        Icon.Home -> path { moveTo(p(.18f, .48f).x, p(0f, .48f).y); lineTo(p(.5f, 0f).x, p(0f, .2f).y); lineTo(p(.82f, 0f).x, p(0f, .48f).y); lineTo(p(.82f, 0f).x, p(0f, .82f).y); lineTo(p(.18f, 0f).x, p(0f, .82f).y); close() }
        Icon.Search -> { drawCircle(color, w * .27f, p(.44f, .44f), style = s); line(p(.64f, .64f), p(.84f, .84f)) }
        Icon.Library -> { line(p(.22f, .2f), p(.22f, .82f)); line(p(.42f, .2f), p(.42f, .82f)); line(p(.6f, .24f), p(.8f, .8f)) }
        Icon.Play -> path(fill = true) { moveTo(p(.3f, .18f).x, p(0f, .18f).y); lineTo(p(.82f, 0f).x, p(0f, .5f).y); lineTo(p(.3f, 0f).x, p(0f, .82f).y); close() }
        Icon.Pause -> { drawRoundRect(color, p(.26f, .2f), Size(w * .15f, w * .6f), androidx.compose.ui.geometry.CornerRadius(w * .05f)); drawRoundRect(color, p(.59f, .2f), Size(w * .15f, w * .6f), androidx.compose.ui.geometry.CornerRadius(w * .05f)) }
        Icon.Next -> { path(fill = true) { moveTo(p(.2f, .22f).x, p(0f, .22f).y); lineTo(p(.66f, 0f).x, p(0f, .5f).y); lineTo(p(.2f, 0f).x, p(0f, .78f).y); close() }; line(p(.8f, .22f), p(.8f, .78f)) }
        Icon.Previous -> { path(fill = true) { moveTo(p(.8f, .22f).x, p(0f, .22f).y); lineTo(p(.34f, 0f).x, p(0f, .5f).y); lineTo(p(.8f, 0f).x, p(0f, .78f).y); close() }; line(p(.2f, .22f), p(.2f, .78f)) }
        Icon.Heart, Icon.HeartFilled -> path(fill = icon == Icon.HeartFilled) {
            moveTo(p(.5f, .82f).x, p(0f, .82f).y)
            cubicTo(p(.1f, .58f).x, p(0f, .58f).y, p(.08f, .26f).x, p(0f, .26f).y, p(.3f, .22f).x, p(0f, .22f).y)
            cubicTo(p(.42f, .2f).x, p(0f, .2f).y, p(.48f, .28f).x, p(0f, .28f).y, p(.5f, .34f).x, p(0f, .34f).y)
            cubicTo(p(.52f, .28f).x, p(0f, .28f).y, p(.58f, .2f).x, p(0f, .2f).y, p(.7f, .22f).x, p(0f, .22f).y)
            cubicTo(p(.92f, .26f).x, p(0f, .26f).y, p(.9f, .58f).x, p(0f, .58f).y, p(.5f, .82f).x, p(0f, .82f).y)
            close()
        }
        Icon.Plus -> { line(p(.5f, .2f), p(.5f, .8f)); line(p(.2f, .5f), p(.8f, .5f)) }
        Icon.Back -> { line(p(.78f, .5f), p(.22f, .5f)); line(p(.22f, .5f), p(.44f, .28f)); line(p(.22f, .5f), p(.44f, .72f)) }
        Icon.Down -> { line(p(.24f, .38f), p(.5f, .64f)); line(p(.5f, .64f), p(.76f, .38f)) }
        Icon.Settings -> { // sliders, like the filter icon in the references
            line(p(.34f, .18f), p(.34f, .82f)); line(p(.66f, .18f), p(.66f, .82f))
            drawCircle(color, w * .09f, p(.34f, .62f), style = s); drawCircle(color, w * .09f, p(.66f, .36f), style = s)
        }
        Icon.Shuffle -> { line(p(.18f, .3f), p(.82f, .7f)); line(p(.18f, .7f), p(.82f, .3f)); line(p(.82f, .3f), p(.66f, .3f)); line(p(.82f, .7f), p(.66f, .7f)) }
        Icon.Repeat -> { drawRoundRect(color, p(.2f, .3f), Size(w * .6f, w * .4f), androidx.compose.ui.geometry.CornerRadius(w * .2f), style = s); line(p(.56f, .2f), p(.66f, .3f)) }
        Icon.Queue -> { line(p(.2f, .3f), p(.8f, .3f)); line(p(.2f, .5f), p(.8f, .5f)); line(p(.2f, .7f), p(.56f, .7f)) }
        Icon.Up -> { line(p(.24f, .62f), p(.5f, .36f)); line(p(.5f, .36f), p(.76f, .62f)) }
        Icon.Close -> { line(p(.26f, .26f), p(.74f, .74f)); line(p(.74f, .26f), p(.26f, .74f)) }
        Icon.More -> listOf(.26f, .5f, .74f).forEach { y -> drawCircle(color, w * .065f, p(.5f, y)) }
        Icon.Check -> { line(p(.22f, .52f), p(.42f, .72f)); line(p(.42f, .72f), p(.8f, .3f)) }
        Icon.PlaylistAdd -> { line(p(.16f, .28f), p(.64f, .28f)); line(p(.16f, .48f), p(.64f, .48f)); line(p(.16f, .68f), p(.44f, .68f)); line(p(.7f, .56f), p(.7f, .86f)); line(p(.55f, .71f), p(.85f, .71f)) }
        Icon.Trash -> { line(p(.2f, .28f), p(.8f, .28f)); line(p(.4f, .28f), p(.42f, .18f)); line(p(.42f, .18f), p(.58f, .18f)); line(p(.58f, .18f), p(.6f, .28f))
            path { moveTo(p(.27f, .28f).x, p(0f, .28f).y); lineTo(p(.32f, 0f).x, p(0f, .84f).y); lineTo(p(.68f, 0f).x, p(0f, .84f).y); lineTo(p(.73f, 0f).x, p(0f, .28f).y) } }
        Icon.Edit -> { path { moveTo(p(.2f, .8f).x, p(0f, .8f).y); lineTo(p(.24f, 0f).x, p(0f, .62f).y); lineTo(p(.66f, 0f).x, p(0f, .2f).y); lineTo(p(.8f, 0f).x, p(0f, .34f).y); lineTo(p(.38f, 0f).x, p(0f, .76f).y); close() } }
        Icon.Radio -> { drawCircle(color, w * .08f, p(.5f, .5f)); drawArc(color, -45f, 90f, false, p(.22f, .22f), Size(w * .56f, w * .56f), style = s); drawArc(color, 135f, 90f, false, p(.22f, .22f), Size(w * .56f, w * .56f), style = s); drawArc(color, -45f, 90f, false, p(.06f, .06f), Size(w * .88f, w * .88f), style = s); drawArc(color, 135f, 90f, false, p(.06f, .06f), Size(w * .88f, w * .88f), style = s) }
        Icon.Lyrics -> { drawRoundRect(color, p(.18f, .2f), Size(w * .64f, w * .5f), androidx.compose.ui.geometry.CornerRadius(w * .12f), style = s); line(p(.34f, .7f), p(.3f, .84f)); line(p(.32f, .38f), p(.68f, .38f)); line(p(.32f, .52f), p(.56f, .52f)) }
        Icon.Timer -> { drawCircle(color, w * .3f, p(.5f, .56f), style = s); line(p(.5f, .56f), p(.5f, .4f)); line(p(.42f, .14f), p(.58f, .14f)) }
        Icon.ChevronRight -> { line(p(.4f, .24f), p(.66f, .5f)); line(p(.66f, .5f), p(.4f, .76f)) }
        Icon.Sparkle -> path(fill = true) { moveTo(p(.5f, .1f).x, p(0f, .1f).y); quadraticTo(p(.56f, .44f).x, p(0f, .44f).y, p(.9f, .5f).x, p(0f, .5f).y); quadraticTo(p(.56f, .56f).x, p(0f, .56f).y, p(.5f, .9f).x, p(0f, .9f).y); quadraticTo(p(.44f, .56f).x, p(0f, .56f).y, p(.1f, .5f).x, p(0f, .5f).y); quadraticTo(p(.44f, .44f).x, p(0f, .44f).y, p(.5f, .1f).x, p(0f, .1f).y); close() }
        Icon.Palette -> { drawCircle(color, w * .34f, p(.5f, .5f), style = s); drawCircle(color, w * .05f, p(.38f, .36f)); drawCircle(color, w * .05f, p(.6f, .34f)); drawCircle(color, w * .05f, p(.68f, .54f)) }
        Icon.Person -> { drawCircle(color, w * .15f, p(.5f, .34f), style = s); drawArc(color, 200f, 140f, false, p(.2f, .58f), Size(w * .6f, w * .5f), style = s) }
        Icon.Share -> { line(p(.5f, .16f), p(.5f, .6f)); line(p(.5f, .16f), p(.34f, .32f)); line(p(.5f, .16f), p(.66f, .32f)); path { moveTo(p(.3f, .46f).x, p(0f, .46f).y); lineTo(p(.22f, 0f).x, p(0f, .46f).y); lineTo(p(.22f, 0f).x, p(0f, .84f).y); lineTo(p(.78f, 0f).x, p(0f, .84f).y); lineTo(p(.78f, 0f).x, p(0f, .46f).y); lineTo(p(.7f, 0f).x, p(0f, .46f).y) } }
        Icon.Send -> path { moveTo(p(.14f, .46f).x, p(0f, .46f).y); lineTo(p(.86f, 0f).x, p(0f, .16f).y); lineTo(p(.58f, 0f).x, p(0f, .86f).y); lineTo(p(.46f, 0f).x, p(0f, .56f).y); close() }
        Icon.Download -> { line(p(.5f, .16f), p(.5f, .64f)); line(p(.5f, .64f), p(.32f, .46f)); line(p(.5f, .64f), p(.68f, .46f)); line(p(.2f, .82f), p(.8f, .82f)) }
        Icon.Equalizer -> { line(p(.25f, .2f), p(.25f, .8f)); line(p(.5f, .2f), p(.5f, .8f)); line(p(.75f, .2f), p(.75f, .8f)); line(p(.17f, .62f), p(.33f, .62f)); line(p(.42f, .36f), p(.58f, .36f)); line(p(.67f, .52f), p(.83f, .52f)) }
        Icon.Album -> { drawCircle(color, w * .34f, p(.5f, .5f), style = s); drawCircle(color, w * .08f, p(.5f, .5f), style = s) }
    }
}
