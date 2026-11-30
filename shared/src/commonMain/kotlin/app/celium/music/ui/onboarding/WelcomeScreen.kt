package app.celium.music.ui.onboarding

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.celium.music.resources.Res
import app.celium.music.resources.px_planet_pink
import app.celium.music.resources.px_saturn
import app.celium.music.resources.px_sparkle
import app.celium.music.ui.components.APP_NAME
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.LineIcon
import app.celium.music.ui.components.Sprite
import app.celium.music.ui.components.glassCard
import app.celium.music.ui.components.sonaBackground
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.LocalVisualPrefs
import app.celium.music.ui.theme.Space

/**
 * Welcome (reference: Mira): a pink pixel planet with a blue halo coming in from the top right,
 * a ringed planet drifting at the left, sparkles, a big pixel "Welcome to Sona" and a glass
 * "Get started" capsule with a lime send button.
 */
@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    val still = LocalVisualPrefs.current.reduceMotion
    val t by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = FastOutSlowInEasing), RepeatMode.Reverse))
    val drift = if (still) 0.5f else t
    Box(Modifier.fillMaxSize().sonaBackground()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth
            val planet = w * 0.95f
            // Blue halo and rim light around the big planet.
            val sprite = planet * 0.55f
            val topY = maxHeight * 0.06f
            Canvas(Modifier.fillMaxSize()) {
                // Centre of the pink planet sprite (placed TopEnd, pushed right by 18% of `planet`).
                val c = Offset(size.width + planet.toPx() * 0.18f - sprite.toPx() / 2, topY.toPx() + sprite.toPx() / 2)
                val r = sprite.toPx() * 0.62f
                drawCircle(Brush.radialGradient(listOf(Color(0xFF6E8FD8).copy(alpha = 0.55f), Color(0xFF3B5A9A).copy(alpha = 0.22f), Color.Transparent), center = c, radius = r * 2.6f), radius = r * 2.6f, center = c)
                drawArc(
                    Brush.sweepGradient(listOf(Color.Transparent, Color(0xFFB8CCF5).copy(alpha = 0.8f), Color.Transparent), center = c),
                    startAngle = 80f, sweepAngle = 130f, useCenter = false,
                    topLeft = Offset(c.x - r * 1.5f, c.y - r * 1.5f), size = Size(r * 3f, r * 3f), style = Stroke(1.5.dp.toPx()),
                )
            }
            Sprite(Res.drawable.px_planet_pink, sprite, Modifier.align(Alignment.TopEnd).offset(x = planet * 0.18f, y = topY + (drift * 6).dp))
            Sprite(Res.drawable.px_saturn, w * 0.55f, Modifier.align(Alignment.CenterStart).offset(x = -w * 0.12f, y = -maxHeight * 0.02f - (drift * 8).dp))
            Sprite(Res.drawable.px_sparkle, 28.dp, Modifier.offset(x = w * 0.62f, y = maxHeight * 0.52f).graphicsLayer { val s = 0.8f + drift * 0.3f; scaleX = s; scaleY = s })
            Sprite(Res.drawable.px_sparkle, 18.dp, Modifier.offset(x = w * 0.50f, y = maxHeight * 0.10f).graphicsLayer { alpha = 0.6f + (1 - drift) * 0.4f })
        }
        Column(
            Modifier.align(Alignment.BottomStart).widthIn(max = 560.dp).fillMaxWidth().safeDrawingPadding().padding(Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            BasicText(
                "Welcome\nto $APP_NAME", Modifier.semantics { heading() },
                style = CeliumType.Pixel.copy(color = CeliumColors.TextPrimary, fontSize = 64.sp, lineHeight = 58.sp),
            )
            BasicText("Step into your own universe of sound, mood and discovery.", style = CeliumType.Body.copy(color = CeliumColors.TextPrimary.copy(alpha = 0.85f)))
            Box(Modifier.height(Space.l))
            Row(
                Modifier.align(Alignment.CenterHorizontally).widthIn(max = 320.dp).fillMaxWidth().height(64.dp)
                    .glassCard(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onStart)
                    .semantics(mergeDescendants = true) { contentDescription = "Get started" }.padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(CeliumColors.Accent), contentAlignment = Alignment.Center) {
                    LineIcon(Icon.Send, size = 22.dp, color = CeliumColors.OnAccent)
                }
                BasicText("Get started", Modifier.weight(1f), style = CeliumType.Body.copy(fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center))
                LineIcon(Icon.ChevronRight, Modifier.padding(end = Space.m), size = 20.dp)
            }
        }
    }
}
