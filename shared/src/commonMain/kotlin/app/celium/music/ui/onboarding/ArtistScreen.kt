package app.celium.music.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.sources.ytmusic.MusicLanguage
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.components.Artwork
import app.celium.music.ui.components.bloomColors
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space
import kotlinx.coroutines.launch

/**
 * Pick favourite artists (onboarding step 2, also from Settings). Suggestions come from the chosen
 * languages; search adds anyone else (guest search). Picks build the "Made for you" mix.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArtistScreen(
    languages: List<MusicLanguage>,
    initial: List<String>,
    searchArtists: suspend (String) -> List<MusicItem.Artist>,
    onDone: (List<String>) -> Unit,
    onSkip: () -> Unit,
) {
    val picked = remember { mutableStateListOf(*initial.toTypedArray()) }
    val extra = remember { mutableStateListOf<MusicItem.Artist>() }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val suggestions = (initial + languages.flatMap { it.suggested }).distinct()
    fun toggle(name: String) { if (name in picked) picked.remove(name) else picked.add(name) }
    fun search() {
        val q = query.trim(); if (q.isEmpty()) return
        searching = true; message = null
        scope.launch {
            val found = runCatching { searchArtists(q) }.getOrNull()
            searching = false
            when {
                found == null -> message = "Couldn't search right now. Check your connection."
                found.isEmpty() -> message = "No artist found for \"$q\"."
                else -> { found.take(4).forEach { a -> if (extra.none { it.title == a.title }) extra.add(0, a) }; if (found.first().title !in picked) picked.add(found.first().title) }
            }
        }
    }
    Column(
        Modifier.fillMaxSize().background(CeliumColors.Background).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        BasicText("Who do you love?", Modifier.semantics { heading() }, style = CeliumType.Display)
        BasicText("Pick a few artists. Celium makes a daily mix from them. You can change this in Settings.", style = CeliumType.Body.copy(color = CeliumColors.TextSecondary))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Box(
                Modifier.weight(1f).heightIn(min = Size.touchTarget).clip(RoundedCornerShape(50)).background(CeliumColors.SurfaceRaised).padding(horizontal = Space.m),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) BasicText("Search any artist", style = CeliumType.Body.copy(color = CeliumColors.TextSecondary))
                BasicTextField(query, { query = it }, singleLine = true, textStyle = CeliumType.Body, cursorBrush = SolidColor(CeliumColors.TextPrimary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { search() }), modifier = Modifier.fillMaxWidth())
            }
            ActionButton(if (searching) "…" else "Add", enabled = !searching) { search() }
        }
        message?.let { BasicText(it, style = CeliumType.Caption) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            extra.forEach { a -> ArtistChip(a.title, a.thumbnailUrl, a.title in picked) { toggle(a.title) } }
            suggestions.filter { s -> extra.none { it.title == s } }.forEach { name -> ArtistChip(name, null, name in picked) { toggle(name) } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            ActionButton(if (picked.isEmpty()) "Continue" else "Continue with ${picked.size}", primary = picked.isNotEmpty()) { onDone(picked.toList()) }
            ActionButton("Skip", onClick = onSkip)
        }
    }
}

@Composable
private fun ArtistChip(name: String, image: String?, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.clip(shape).background(if (on) CeliumColors.TextPrimary else CeliumColors.SurfaceRaised)
            .border(1.dp, Color.White.copy(alpha = 0.6f), shape)
            .clickable(role = Role.Checkbox, onClick = onClick).semantics { selected = on }
            .heightIn(min = Size.touchTarget).padding(start = Space.xs, end = Space.m, top = Space.xs, bottom = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (image != null) Artwork(image, Modifier.size(36.dp), CircleShape, sizePx = 120)
        else Box(Modifier.size(36.dp).clip(CircleShape).background(Brush.linearGradient(bloomColors(name))), contentAlignment = Alignment.Center) {
            BasicText(name.take(1), style = CeliumType.Body.copy(color = Color.White))
        }
        BasicText(name, Modifier.padding(start = Space.s), style = CeliumType.Body.copy(color = if (on) CeliumColors.Background else CeliumColors.TextPrimary))
    }
}
