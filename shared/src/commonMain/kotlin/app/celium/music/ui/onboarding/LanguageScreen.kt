package app.celium.music.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.celium.music.sources.ytmusic.Languages
import app.celium.music.sources.ytmusic.MusicLanguage
import app.celium.music.ui.components.APP_NAME
import app.celium.music.ui.components.CtaButton
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.LineIcon
import app.celium.music.ui.components.OnboardingTitle
import app.celium.music.ui.components.ProgressDashes
import app.celium.music.ui.components.sonaBackground
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Space

/** Onboarding step 1 (reference: Sona): outlined language cards with native script; lime when picked. */
@Composable
fun LanguageScreen(initial: List<MusicLanguage>, onDone: (List<String>?) -> Unit) {
    val picked = remember { mutableStateListOf(*initial.map { it.code }.toTypedArray()) }
    Box(Modifier.fillMaxSize().sonaBackground().safeDrawingPadding()) {
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp),
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Space.l, end = Space.l, top = Space.l, bottom = 130.dp),
            horizontalArrangement = Arrangement.spacedBy(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.m), modifier = Modifier.padding(bottom = Space.s)) {
                    OnbHeader(1, onSkip = { onDone(null) })
                    OnboardingTitle("Which languages do you listen to?", size = 44)
                    BasicText("Pick one or more. We'll tune your feed with the music you love.", style = CeliumType.Body.copy(color = CeliumColors.TextPrimary.copy(alpha = 0.85f)))
                }
            }
            items(Languages.ALL, key = { it.code }) { lang ->
                val on = lang.code in picked
                LanguageCard(lang, on) { if (on) picked.remove(lang.code) else picked.add(lang.code) }
            }
        }
        BottomCta(if (picked.isEmpty()) "Pick at least one" else "Continue", enabled = picked.isNotEmpty()) { onDone(picked.toList()) }
    }
}

/** "Sona" on the left, progress dashes and Skip on the right. */
@Composable
internal fun OnbHeader(step: Int, onSkip: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    BasicText(APP_NAME, Modifier.weight(1f), style = CeliumType.Headline.copy(fontSize = 22.sp, fontWeight = FontWeight.SemiBold))
    ProgressDashes(step)
    BasicText("Skip", Modifier.padding(start = Space.m).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onSkip).padding(horizontal = Space.s, vertical = Space.xs), style = CeliumType.Caption)
}

/** Lime CTA pinned to the bottom over a fade. */
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.BottomCta(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(130.dp).background(Brush.verticalGradient(listOf(CeliumColors.Background.copy(alpha = 0f), CeliumColors.Background))))
    Box(Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth().padding(Space.l)) { CtaButton(text, enabled = enabled, onClick = onClick) }
}

@Composable
private fun LanguageCard(lang: MusicLanguage, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier.fillMaxWidth().height(92.dp).clip(shape).background(CeliumColors.Surface)
            .border(if (on) 2.dp else 1.dp, if (on) CeliumColors.Accent else CeliumColors.Outline, shape)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics(mergeDescendants = true) { selected = on; contentDescription = lang.label }
            .padding(Space.m),
    ) {
        Column(Modifier.align(Alignment.CenterStart)) {
            BasicText(lang.label, style = CeliumType.Headline.copy(fontSize = 19.sp))
            if (lang.native != lang.label) BasicText(lang.native, style = CeliumType.Body.copy(color = CeliumColors.TextSecondary))
        }
        Box(
            Modifier.align(Alignment.TopEnd).size(24.dp).clip(CircleShape)
                .then(if (on) Modifier.background(CeliumColors.Accent) else Modifier.border(1.5.dp, CeliumColors.TextSecondary, CircleShape)),
            contentAlignment = Alignment.Center,
        ) { if (on) LineIcon(Icon.Check, size = 15.dp, color = CeliumColors.OnAccent) }
    }
}
