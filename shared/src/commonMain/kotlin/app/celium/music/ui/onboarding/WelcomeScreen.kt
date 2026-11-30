package app.celium.music.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.celium.music.resources.Res
import app.celium.music.resources.art_dance
import app.celium.music.resources.art_rain
import app.celium.music.resources.art_train
import app.celium.music.resources.art_vinyl
import app.celium.music.ui.components.APP_NAME
import app.celium.music.ui.components.ArtGrade
import app.celium.music.ui.components.CtaButton
import app.celium.music.ui.components.OnboardingTitle
import app.celium.music.ui.components.grain
import app.celium.music.ui.components.sonaBackground
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Space
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** First screen of onboarding (reference: Sona welcome): title, a scrapbook of photos, Get started. */
@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    Box(Modifier.fillMaxSize().sonaBackground().safeDrawingPadding()) {
        Column(Modifier.fillMaxSize().padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            BasicText(APP_NAME, style = CeliumType.Headline.copy(fontSize = 22.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold))
            OnboardingTitle("Welcome to $APP_NAME", Modifier.padding(top = Space.l))
            BasicText("Music for your every mood, language and corner of culture.", style = CeliumType.Body.copy(color = CeliumColors.TextPrimary.copy(alpha = 0.85f)))
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val s = minOf(maxWidth, maxHeight)
                Photo(Res.drawable.art_rain, s * 0.42f, -4f, Modifier.offset(x = s * 0.30f, y = -s * 0.26f))
                Photo(Res.drawable.art_dance, s * 0.40f, 7f, Modifier.offset(x = -s * 0.32f, y = s * 0.22f))
                Photo(Res.drawable.art_train, s * 0.62f, -6f, Modifier)
                Photo(Res.drawable.art_vinyl, s * 0.34f, 9f, Modifier.offset(x = s * 0.30f, y = s * 0.30f))
            }
            Box(Modifier.widthIn(max = 560.dp).fillMaxWidth().align(Alignment.CenterHorizontally)) { CtaButton("Get started", onClick = onStart) }
        }
    }
}

/** A printed photo with a white border, tilted. */
@Composable
private fun Photo(res: DrawableResource, size: Dp, tilt: Float, modifier: Modifier) =
    Image(
        painterResource(res), contentDescription = null, contentScale = ContentScale.Crop, colorFilter = ArtGrade,
        modifier = modifier.size(size).rotate(tilt).shadow(16.dp, RoundedCornerShape(6.dp)).clip(RoundedCornerShape(6.dp))
            .border(5.dp, Color(0xFFEDEAE3), RoundedCornerShape(6.dp)).grain(),
    )
