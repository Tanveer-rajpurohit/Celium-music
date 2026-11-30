package app.celium.music.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.celium.music.sources.ytmusic.GuestBrowse
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.sources.ytmusic.Shelf
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.components.Artwork
import app.celium.music.ui.components.ButtonStyle
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.LineIcon
import app.celium.music.ui.components.RingPlayButton
import app.celium.music.ui.components.RowIconButton
import app.celium.music.ui.components.meshGlow
import app.celium.music.ui.home.ErrorRow
import app.celium.music.ui.home.SongRow
import app.celium.music.ui.home.displayTitle
import app.celium.music.ui.home.subtitleOf
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Space
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

data class SearchState(
    val query: String = "",
    val suggestions: List<String> = emptyList(),
    val recent: List<String> = emptyList(),
    val submitted: String? = null,
    val shelves: List<Shelf> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

sealed interface SearchEvent {
    data class QueryChanged(val text: String) : SearchEvent
    data object Submit : SearchEvent
    data class Pick(val text: String) : SearchEvent
    data class RemoveRecent(val text: String) : SearchEvent
    data object ClearRecent : SearchEvent
    /** A result was opened: remember the query. */
    data object Opened : SearchEvent
}

/** Guest search (no account). Results update while typing; suggestions F036, recent searches F037. */
class SearchViewModel(private val browse: GuestBrowse, private val settings: app.celium.music.data.SettingsStore) : ViewModel() {
    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state
    private var job: Job? = null
    private var suggestJob: Job? = null

    init { viewModelScope.launch { _state.update { it.copy(recent = settings.recentSearches()) } } }

    fun onEvent(e: SearchEvent) {
        when (e) {
            is SearchEvent.QueryChanged -> {
                _state.update { it.copy(query = e.text, submitted = if (e.text.isBlank()) null else it.submitted, shelves = if (e.text.isBlank()) emptyList() else it.shelves, error = null) }
                suggest(e.text)
                search(e.text.trim(), delayMs = 450, remember = false)
            }
            SearchEvent.Submit -> search(_state.value.query.trim(), delayMs = 0, remember = true)
            is SearchEvent.Pick -> { _state.update { it.copy(query = e.text) }; search(e.text, delayMs = 0, remember = true) }
            is SearchEvent.RemoveRecent -> viewModelScope.launch { settings.removeRecentSearch(e.text); _state.update { it.copy(recent = settings.recentSearches()) } }
            SearchEvent.ClearRecent -> viewModelScope.launch { settings.clearRecentSearches(); _state.update { it.copy(recent = emptyList()) } }
            SearchEvent.Opened -> _state.value.submitted?.let { q -> viewModelScope.launch { settings.addRecentSearch(q); _state.update { it.copy(recent = settings.recentSearches()) } } }
        }
    }

    /** Suggestions after a short pause in typing (F036). A failed request just hides them. */
    private fun suggest(text: String) {
        suggestJob?.cancel()
        if (text.isBlank()) { _state.update { it.copy(suggestions = emptyList()) }; return }
        suggestJob = viewModelScope.launch {
            kotlinx.coroutines.delay(200)
            val s = try { browse.suggestions(text) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
            _state.update { if (it.query == text) it.copy(suggestions = s.filterNot { x -> x.equals(text.trim(), true) }.take(6)) else it }
        }
    }

    /** Runs the search after [delayMs] of no typing. [remember] saves it to recent searches. */
    private fun search(q: String, delayMs: Long, remember: Boolean) {
        job?.cancel()
        if (q.length < 2) { _state.update { it.copy(loading = false) }; return }
        job = viewModelScope.launch {
            if (delayMs > 0) kotlinx.coroutines.delay(delayMs)
            _state.update { it.copy(loading = true, error = null) }
            if (remember) launch { settings.addRecentSearch(q); _state.update { it.copy(recent = settings.recentSearches()) } }
            _state.update {
                try {
                    val shelves = browse.search(q).shelves
                    if (it.query.trim() != q) it else it.copy(submitted = q, shelves = shelves, loading = false)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    it.copy(loading = false, error = "Couldn't search right now. Check your connection and try again.")
                }
            }
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    vm: SearchViewModel,
    onItem: (MusicItem) -> Unit,
    contentPadding: PaddingValues,
    onLongPress: ((MusicItem) -> Unit)? = null,
    browseTiles: List<MusicItem> = emptyList(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (state.query.isEmpty()) focus.requestFocus() }
    val open: (MusicItem) -> Unit = { vm.onEvent(SearchEvent.Opened); onItem(it) }
    val all = state.shelves.flatMap { it.items }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.s)) {
        item("title") { BasicText("Search", Modifier.padding(horizontal = Space.m).semantics { heading() }, style = CeliumType.Display) }
        item("field") { SearchField(state.query, focus, onChange = { vm.onEvent(SearchEvent.QueryChanged(it)) }, onSubmit = { vm.onEvent(SearchEvent.Submit) }) }
        if (state.suggestions.isNotEmpty() && state.query.isNotBlank()) item("suggest") {
            LazyRow(contentPadding = PaddingValues(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                items(state.suggestions, key = { it }) { s -> ActionButton(s, icon = Icon.Search, style = ButtonStyle.Glass) { vm.onEvent(SearchEvent.Pick(s)) } }
            }
        }
        if (state.query.isBlank()) {
            if (state.recent.isNotEmpty()) {
                item("recent_h") {
                    Row(Modifier.fillMaxWidth().padding(start = Space.m, end = Space.s, top = Space.s), verticalAlignment = Alignment.CenterVertically) {
                        BasicText("Recent", Modifier.weight(1f).semantics { heading() }, style = CeliumType.Title)
                        ActionButton("Clear", style = ButtonStyle.Ghost) { vm.onEvent(SearchEvent.ClearRecent) }
                    }
                }
                item("recent") {
                    FlowRow(Modifier.padding(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                        state.recent.forEach { r -> ActionButton(r, icon = Icon.Timer, style = ButtonStyle.Solid) { vm.onEvent(SearchEvent.Pick(r)) } }
                    }
                }
            }
            if (browseTiles.isNotEmpty()) {
                item("browse_h") { BasicText("Browse", Modifier.padding(horizontal = Space.m, vertical = Space.s).semantics { heading() }, style = CeliumType.Title) }
                items(browseTiles.chunked(2)) { pair ->
                    Row(Modifier.padding(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        pair.forEach { m -> BrowseTile(m, Modifier.weight(1f)) { onItem(m) } }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            if (state.recent.isEmpty() && browseTiles.isEmpty()) item {
                BasicText("Find any song, artist or album. No account needed.", Modifier.padding(Space.m), style = CeliumType.Body.copy(color = CeliumColors.TextSecondary))
            }
            return@LazyColumn
        }
        if (state.loading && state.shelves.isEmpty()) item { BasicText("Searching…", Modifier.padding(Space.m), style = CeliumType.Caption) }
        state.error?.let { item { ErrorRow(it) { vm.onEvent(SearchEvent.Submit) } } }
        val submitted = state.submitted
        if (submitted != null && !state.loading && state.error == null && all.isEmpty()) item {
            BasicText("No results for \"$submitted\". Check the spelling or try fewer words.", Modifier.padding(Space.m), style = CeliumType.Body)
        }
        all.firstOrNull()?.let { top -> item("top") { TopResult(top, open) } }
        val songs = all.drop(1).filterIsInstance<MusicItem.Song>().distinctBy { it.videoId }
        val artists = all.drop(1).filterIsInstance<MusicItem.Artist>().distinctBy { it.key }
        val albums = all.drop(1).filter { it is MusicItem.Album || it is MusicItem.Playlist }.distinctBy { it.key }
        if (songs.isNotEmpty()) {
            item("songs_h") { Header("Songs") }
            items(songs.take(8), key = { "s" + it.key }) { s -> Row(Modifier.padding(horizontal = Space.m)) { SongRow(s, open, onLongPress = onLongPress) } }
        }
        if (artists.isNotEmpty()) item("artists") { Rail("Artists", artists, open, circle = true) }
        if (albums.isNotEmpty()) item("albums") { Rail("Albums & playlists", albums, open) }
    }
}

@Composable
private fun Header(text: String) = BasicText(text, Modifier.padding(horizontal = Space.m, vertical = Space.s).semantics { heading() }, style = CeliumType.Title)

/** Search field: magnifier, text, and a clear button once something is typed. */
@Composable
private fun SearchField(query: String, focus: FocusRequester, onChange: (String) -> Unit, onSubmit: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.padding(horizontal = Space.m).fillMaxWidth().heightIn(min = 52.dp).clip(shape).background(CeliumColors.SurfaceRaised)
            .border(1.dp, Color.White.copy(alpha = 0.5f), shape).padding(start = Space.m, end = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineIcon(Icon.Search, size = 20.dp, color = CeliumColors.TextSecondary)
        Box(Modifier.weight(1f).padding(horizontal = Space.s), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) BasicText("Artists, songs, albums", style = CeliumType.Body.copy(color = CeliumColors.TextSecondary), maxLines = 1)
            BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = CeliumType.Body,
                cursorBrush = SolidColor(CeliumColors.TextPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Search artists, songs, albums" },
            )
        }
        if (query.isNotEmpty()) RowIconButton(Icon.Close, "Clear search", { onChange("") })
    }
}

/** First result, shown big (Apple Music "Top result"). */
@Composable
private fun TopResult(item: MusicItem, onItem: (MusicItem) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
    Header("Top result")
    val shape = RoundedCornerShape(Radius.l)
    Row(
        Modifier.padding(horizontal = Space.m).fillMaxWidth().clip(shape).background(CeliumColors.SurfaceRaised)
            .clickable(role = Role.Button) { onItem(item) }.padding(Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(item.thumbnailUrl, Modifier.size(88.dp), if (item is MusicItem.Artist) CircleShape else RoundedCornerShape(Radius.m), sizePx = 300)
        Column(Modifier.padding(start = Space.m).weight(1f)) {
            BasicText(displayTitle(item), style = CeliumType.Title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText(kindLabel(item) + subtitleOf(item).let { if (it.isBlank()) "" else " · $it" }, style = CeliumType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (item is MusicItem.Song) RingPlayButton(false, onClick = { onItem(item) }, size = 48.dp)
    }
}

private fun kindLabel(item: MusicItem) = when (item) {
    is MusicItem.Song -> if (item.isVideo) "Video" else "Song"
    is MusicItem.Artist -> "Artist"
    is MusicItem.Album -> if (item.isSingle) "Single" else "Album"
    is MusicItem.Playlist -> "Playlist"
    is MusicItem.Mood -> "Genre"
}

@Composable
private fun Rail(title: String, items: List<MusicItem>, onItem: (MusicItem) -> Unit, circle: Boolean = false) = Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
    Header(title)
    LazyRow(contentPadding = PaddingValues(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        items(items, key = { it.key }) { item ->
            val w = if (circle) 112.dp else 148.dp
            Column(
                Modifier.width(w).clip(RoundedCornerShape(Radius.m)).clickable(role = Role.Button) { onItem(item) },
                horizontalAlignment = if (circle) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                Artwork(item.thumbnailUrl, Modifier.size(w), if (circle) CircleShape else RoundedCornerShape(Radius.m), sizePx = 400)
                BasicText(displayTitle(item), Modifier.padding(top = Space.s), style = CeliumType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!circle) BasicText(subtitleOf(item), style = CeliumType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun BrowseTile(mood: MusicItem, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(96.dp).clip(RoundedCornerShape(Radius.m)).then(Modifier.meshGlow(app.celium.music.ui.components.glowForSeed(mood.title)))
            .clickable(role = Role.Button, onClick = onClick).padding(Space.m),
        contentAlignment = Alignment.BottomStart,
    ) { BasicText(mood.title, style = CeliumType.Headline.copy(color = Color.White), maxLines = 2, overflow = TextOverflow.Ellipsis) }
}
