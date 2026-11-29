package app.celium.music.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.celium.music.sources.ytmusic.GuestBrowse
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.sources.ytmusic.Shelf
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.home.ErrorRow
import app.celium.music.ui.home.SongRow
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Size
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
}

/** Guest search (no account). Live suggestions are F036, recent searches F037. */
class SearchViewModel(private val browse: GuestBrowse, private val settings: app.celium.music.data.SettingsStore) : ViewModel() {
    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state
    private var job: Job? = null
    private var suggestJob: Job? = null

    init { viewModelScope.launch { _state.update { it.copy(recent = settings.recentSearches()) } } }

    fun onEvent(e: SearchEvent) {
        when (e) {
            is SearchEvent.QueryChanged -> { _state.update { it.copy(query = e.text, submitted = if (e.text.isBlank()) null else it.submitted) }; suggest(e.text) }
            SearchEvent.Submit -> submit()
            is SearchEvent.Pick -> { _state.update { it.copy(query = e.text) }; submit() }
            is SearchEvent.RemoveRecent -> viewModelScope.launch { settings.removeRecentSearch(e.text); _state.update { it.copy(recent = settings.recentSearches()) } }
            SearchEvent.ClearRecent -> viewModelScope.launch { settings.clearRecentSearches(); _state.update { it.copy(recent = emptyList()) } }
        }
    }

    /** Suggestions after a short pause in typing (F036). Failures just hide them. */
    private fun suggest(text: String) {
        suggestJob?.cancel()
        if (text.isBlank()) { _state.update { it.copy(suggestions = emptyList()) }; return }
        suggestJob = viewModelScope.launch {
            kotlinx.coroutines.delay(250)
            val s = try { browse.suggestions(text) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
            _state.update { if (it.query == text) it.copy(suggestions = s.take(8)) else it }
        }
    }

    private fun submit() {
        val q = _state.value.query.trim()
        if (q.isEmpty()) return
        job?.cancel(); suggestJob?.cancel()
        _state.update { it.copy(submitted = q, loading = true, error = null, suggestions = emptyList()) }
        viewModelScope.launch { settings.addRecentSearch(q); _state.update { it.copy(recent = settings.recentSearches()) } }
        job = viewModelScope.launch {
            _state.update {
                try {
                    it.copy(shelves = browse.search(q).shelves, loading = false)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    it.copy(loading = false, error = "Couldn't search right now. Check your connection.")
                }
            }
        }
    }
}

@Composable
fun SearchScreen(
    vm: SearchViewModel,
    onItem: (MusicItem) -> Unit,
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    onLongPress: ((MusicItem) -> Unit)? = null,
    onSwipePlayNext: ((MusicItem) -> Unit)? = null,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.s)) {
        item {
            Row(Modifier.padding(horizontal = Space.m), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                ActionButton("‹", onClick = onBack)
                Box(
                    Modifier.weight(1f).heightIn(min = Size.touchTarget).clip(RoundedCornerShape(Radius.m)).background(CeliumColors.Surface).padding(horizontal = Space.m),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (state.query.isEmpty()) BasicText("Songs, artists, albums", style = CeliumType.Body.copy(color = CeliumColors.TextSecondary))
                    BasicTextField(
                        value = state.query,
                        onValueChange = { vm.onEvent(SearchEvent.QueryChanged(it)) },
                        singleLine = true,
                        textStyle = CeliumType.Body,
                        cursorBrush = SolidColor(CeliumColors.Accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { vm.onEvent(SearchEvent.Submit) }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Search songs, artists, albums" },
                    )
                }
                ActionButton("Search") { vm.onEvent(SearchEvent.Submit) }
            }
        }
        val showSuggest = state.suggestions.isNotEmpty() && state.submitted != state.query.trim()
        if (showSuggest) items(state.suggestions, key = { "s:$it" }) { s ->
            BasicText(s, Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Button) { vm.onEvent(SearchEvent.Pick(s)) }.padding(horizontal = Space.l, vertical = Space.m), style = CeliumType.Body)
        }
        if (state.query.isBlank() && state.recent.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = Space.m), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("Recent searches", Modifier.weight(1f).semantics { heading() }, style = CeliumType.Headline)
                    ActionButton("Clear all") { vm.onEvent(SearchEvent.ClearRecent) }
                }
            }
            items(state.recent, key = { "r:$it" }) { r ->
                Row(Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Button) { vm.onEvent(SearchEvent.Pick(r)) }.padding(start = Space.l, end = Space.s), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(r, Modifier.weight(1f).padding(vertical = Space.m), style = CeliumType.Body)
                    app.celium.music.ui.components.GlassCircleButton(app.celium.music.ui.components.Icon.Close, "Remove $r from recent searches", { vm.onEvent(SearchEvent.RemoveRecent(r)) }, size = 36.dp)
                }
            }
        }
        if (state.query.isBlank() && state.recent.isEmpty() && state.submitted == null) item {
            BasicText("Search for any song, artist or album. No account needed.", Modifier.padding(Space.m), style = CeliumType.Body.copy(color = CeliumColors.TextSecondary))
        }
        if (state.loading) item { BasicText("Searching…", Modifier.padding(Space.m), style = CeliumType.Body) }
        state.error?.let { item { ErrorRow(it) { vm.onEvent(SearchEvent.Submit) } } }
        val submitted = state.submitted
        if (submitted != null && !state.loading && state.error == null && state.shelves.isEmpty()) item {
            BasicText("No results for \"$submitted\". Check the spelling or try fewer words.", Modifier.padding(Space.m), style = CeliumType.Body)
        }
        state.shelves.forEach { shelf ->
            if (shelf.title.isNotBlank()) item { BasicText(shelf.title, Modifier.padding(horizontal = Space.m, vertical = Space.s).semantics { heading() }, style = CeliumType.Headline) }
            items(shelf.items, key = { shelf.title + it.key }) { Row(Modifier.padding(horizontal = Space.m)) { SongRow(it, onItem, onLongPress = onLongPress, onSwipeRight = onSwipePlayNext) } }
        }
    }
}
