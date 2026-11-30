package app.celium.music.ui.onboarding

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.celium.music.sources.ytmusic.Languages
import app.celium.music.sources.ytmusic.MusicLanguage
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.components.ButtonStyle
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.LineIcon
import app.celium.music.ui.components.meshGlow
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Space

/** First-launch language picker (F123): colour tiles in each language's own script. Skip keeps region defaults. */
@Composable
fun LanguageScreen(initial: List<MusicLanguage>, onDone: (List<String>?) -> Unit) {
    val picked = remember { mutableStateListOf(*initial.map { it.code }.toTypedArray()) }
    Box(Modifier.fillMaxSize().background(CeliumColors.Background).safeDrawingPadding()) {
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp),
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Space.l, end = Space.l, top = Space.l, bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.s), modifier = Modifier.padding(bottom = Space.s)) {
                    BasicText("Step 1 of 2", style = CeliumType.Caption)
                    BasicText("What do you listen to?", Modifier.semantics { heading() }, style = CeliumType.Display)
                    BasicText("Pick your languages. Your Home is built from them.", style = CeliumType.Body.copy(color = CeliumColors.TextSecondary))
                }
            }
            items(Languages.ALL, key = { it.code }) { lang ->
                val on = lang.code in picked
                LanguageTile(lang, on) { if (on) picked.remove(lang.code) else picked.add(lang.code) }
            }
        }
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(120.dp)
                .background(Brush.verticalGradient(listOf(CeliumColors.Background.copy(alpha = 0f), CeliumColors.Background))),
        )
        Row(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth().padding(Space.l),
            horizontalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            ActionButton("Skip", style = ButtonStyle.Glass) { onDone(null) }
            ActionButton(if (picked.isEmpty()) "Pick at least one" else "Continue", Modifier.weight(1f), enabled = picked.isNotEmpty(), primary = true) { onDone(picked.toList()) }
        }
    }
}

@Composable
private fun LanguageTile(lang: MusicLanguage, on: Boolean, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (on) 1f else 0.96f, spring(dampingRatio = 0.55f, stiffness = 500f))
    val shape = RoundedCornerShape(Radius.l)
    Box(
        Modifier.graphicsLayer { scaleX = scale; scaleY = scale }.fillMaxWidth().height(112.dp).clip(shape)
            .meshGlow(app.celium.music.ui.components.Glow.entries[Languages.ALL.indexOf(lang).coerceAtLeast(0) % app.celium.music.ui.components.Glow.entries.size])
            .graphicsLayer { alpha = if (on) 1f else 0.62f }
            .then(if (on) Modifier.border(3.dp, CeliumColors.TextPrimary, shape) else Modifier)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics(mergeDescendants = true) { selected = on; contentDescription = lang.label }
            .padding(Space.m),
    ) {
        Column(Modifier.align(Alignment.BottomStart)) {
            BasicText(lang.native, style = CeliumType.Title.copy(color = Color.White, fontSize = 24.sp))
            if (lang.native != lang.label) BasicText(lang.label, style = CeliumType.Caption.copy(color = Color.White.copy(alpha = 0.85f)))
        }
        if (on) Box(Modifier.align(Alignment.TopEnd).size(26.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            LineIcon(Icon.Check, size = 16.dp, color = Color.Black)
        }
    }
}
