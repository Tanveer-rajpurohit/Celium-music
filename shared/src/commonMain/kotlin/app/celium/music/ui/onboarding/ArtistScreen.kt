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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.sources.ytmusic.MusicLanguage
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.components.Artwork
import app.celium.music.ui.components.ButtonStyle
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.LineIcon
import app.celium.music.ui.components.RowIconButton
import app.celium.music.ui.components.bloomColors
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Space
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** An artist bubble. [image] is null until the real artist is found on YouTube Music. */
private data class ArtistCard(val name: String, val image: String? = null, val resolved: Boolean = false)

/**
 * Pick favourite artists (onboarding step 2, also from Settings). Suggestions for the chosen
 * languages are looked up on YouTube Music so each shows the real photo; picking one brings in
 * related artists right after it. Search finds anyone else. Picks build "Made for you".
 */
@Composable
fun ArtistScreen(
    languages: List<MusicLanguage>,
    initial: List<String>,
    lookup: suspend (String) -> MusicItem.Artist?,
    related: suspend (String) -> List<MusicItem.Artist>,
    searchArtists: suspend (String) -> List<MusicItem.Artist>,
    onDone: (List<String>) -> Unit,
    onSkip: () -> Unit,
) {
    val picked = remember { mutableStateListOf(*initial.toTypedArray()) }
    val cards = remember { mutableStateListOf(*(initial + languages.flatMap { it.suggested }).distinct().map { ArtistCard(it) }.toTypedArray()) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<MusicItem.Artist>>(emptyList()) }
    var searchError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // Look up every suggestion (6 at a time) so the grid fills with real photos.
    LaunchedEffect(Unit) {
        cards.map { it.name }.chunked(6).forEach { batch ->
            val found = coroutineScope { batch.map { n -> async { n to runCatching { lookup(n) }.getOrNull() } }.awaitAll() }
            found.forEach { (name, artist) ->
                val i = cards.indexOfFirst { it.name == name }
                if (i < 0) return@forEach
                when {
                    artist != null -> cards[i] = ArtistCard(name, artist.thumbnailUrl, resolved = true)
                    name !in picked -> cards.removeAt(i) // not on YouTube Music under this name
                    else -> cards[i] = cards[i].copy(resolved = true)
                }
            }
        }
    }
    // Live artist search while typing.
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) { results = emptyList(); searchError = null; return@LaunchedEffect }
        delay(400)
        val found = runCatching { searchArtists(q) }
        results = found.getOrDefault(emptyList()).take(10)
        searchError = when {
            found.isFailure -> "Couldn't search right now. Check your connection."
            results.isEmpty() -> "No artist found for \"$q\"."
            else -> null
        }
    }

    fun toggle(card: ArtistCard) {
        if (card.name in picked) { picked.remove(card.name); return }
        picked.add(card.name)
        scope.launch {
            val more = runCatching { related(card.name) }.getOrDefault(emptyList())
                .filter { a -> cards.none { it.name.equals(a.title, ignoreCase = true) } }.take(3)
            val at = cards.indexOfFirst { it.name == card.name }
            if (at >= 0) cards.addAll(at + 1, more.map { ArtistCard(it.title, it.thumbnailUrl, resolved = true) })
        }
    }
    fun addFromSearch(a: MusicItem.Artist) {
        if (cards.none { it.name.equals(a.title, true) }) cards.add(0, ArtistCard(a.title, a.thumbnailUrl, resolved = true))
        if (a.title !in picked) toggle(ArtistCard(a.title, a.thumbnailUrl, true))
        query = ""
    }

    Box(Modifier.fillMaxSize().background(CeliumColors.Background).safeDrawingPadding()) {
        LazyVerticalGrid(
            GridCells.Adaptive(104.dp),
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Space.l, end = Space.l, top = Space.l, bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.l),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    BasicText("Step 2 of 2", style = CeliumType.Caption)
                    BasicText("Who do you love?", Modifier.semantics { heading() }, style = CeliumType.Display)
                    BasicText("Tap a few artists. Similar artists appear as you pick.", style = CeliumType.Body.copy(color = CeliumColors.TextSecondary))
                    SearchBox(query) { query = it }
                    searchError?.let { BasicText(it, style = CeliumType.Caption) }
                }
            }
            if (results.isNotEmpty()) {
                items(results, key = { "r:" + it.ref.browseId }) { a ->
                    Bubble(ArtistCard(a.title, a.thumbnailUrl, true), a.title in picked) { addFromSearch(a) }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { BasicText("Suggestions", Modifier.padding(top = Space.s), style = CeliumType.Headline) }
            }
            items(cards, key = { "c:" + it.name }) { card -> Bubble(card, card.name in picked) { toggle(card) } }
        }
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(120.dp)
                .background(Brush.verticalGradient(listOf(CeliumColors.Background.copy(alpha = 0f), CeliumColors.Background))),
        )
        Row(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth().padding(Space.l),
            horizontalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            ActionButton("Skip", style = ButtonStyle.Glass, onClick = onSkip)
            ActionButton(if (picked.isEmpty()) "Pick a few artists" else "Done · ${picked.size}", Modifier.weight(1f), enabled = picked.isNotEmpty(), primary = true) { onDone(picked.toList()) }
        }
    }
}

@Composable
private fun SearchBox(query: String, onChange: (String) -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.padding(top = Space.s).fillMaxWidth().heightIn(min = 52.dp).clip(shape).background(CeliumColors.SurfaceRaised)
            .border(1.dp, Color.White.copy(alpha = 0.5f), shape).padding(start = Space.m, end = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineIcon(Icon.Search, size = 20.dp, color = CeliumColors.TextSecondary)
        Box(Modifier.weight(1f).padding(horizontal = Space.s), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) BasicText("Search any artist", style = CeliumType.Body.copy(color = CeliumColors.TextSecondary))
            BasicTextField(query, onChange, singleLine = true, textStyle = CeliumType.Body, cursorBrush = SolidColor(CeliumColors.TextPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Search any artist" })
        }
        if (query.isNotEmpty()) RowIconButton(Icon.Close, "Clear search", { onChange("") })
    }
}

/** Round artist photo with name; picked ones get a lime ring and check, with a springy pop. */
@Composable
private fun Bubble(card: ArtistCard, on: Boolean, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (on) 1.06f else 1f, spring(dampingRatio = 0.45f, stiffness = 500f))
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Checkbox, onClick = onClick)
            .semantics(mergeDescendants = true) { selected = on; contentDescription = card.name },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).graphicsLayer { scaleX = scale; scaleY = scale }) {
            val ring = if (on) Modifier.border(3.dp, CeliumColors.Accent, CircleShape).padding(5.dp) else Modifier
            when {
                card.image != null -> Artwork(card.image, Modifier.matchParentSize().then(ring), CircleShape, sizePx = 300)
                card.resolved -> Box(Modifier.matchParentSize().then(ring).clip(CircleShape).background(Brush.linearGradient(bloomColors(card.name))), contentAlignment = Alignment.Center) {
                    BasicText(card.name.take(1), style = CeliumType.Title.copy(color = Color.White))
                }
                else -> Box(Modifier.matchParentSize().clip(CircleShape).background(CeliumColors.Placeholder))
            }
            if (on) Box(Modifier.align(Alignment.BottomEnd).size(28.dp).clip(CircleShape).background(CeliumColors.Accent), contentAlignment = Alignment.Center) {
                LineIcon(Icon.Check, size = 16.dp, color = CeliumColors.OnAccent)
            }
        }
        BasicText(card.name, Modifier.padding(top = Space.s), style = CeliumType.Caption.copy(color = CeliumColors.TextPrimary, textAlign = TextAlign.Center), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
