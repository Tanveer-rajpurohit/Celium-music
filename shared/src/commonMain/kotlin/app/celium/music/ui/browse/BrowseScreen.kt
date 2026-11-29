package app.celium.music.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.celium.music.sources.ytmusic.BrowsePage
import app.celium.music.sources.ytmusic.BrowseRef
import app.celium.music.sources.ytmusic.GuestBrowse
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.sources.ytmusic.ShelfLayout
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.components.Artwork
import app.celium.music.ui.home.ErrorRow
import app.celium.music.ui.home.SongRow
import app.celium.music.ui.home.subtitleOf
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

data class BrowseState(val title: String, val page: BrowsePage? = null, val loading: Boolean = true, val error: String? = null)

sealed interface BrowseEvent { data object Retry : BrowseEvent }

/** Album, playlist, artist or mood page, all from guest browse. */
class BrowseViewModel(private val browse: GuestBrowse, private val ref: BrowseRef, title: String) : ViewModel() {
    private val _state = MutableStateFlow(BrowseState(title))
    val state: StateFlow<BrowseState> = _state

    init { load() }

    fun onEvent(e: BrowseEvent) = when (e) { BrowseEvent.Retry -> load() }

    private fun load() = viewModelScope.launch {
        _state.value = _state.value.copy(loading = true, error = null)
        _state.value = try {
            _state.value.copy(page = browse.browse(ref), loading = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value.copy(loading = false, error = "Couldn't load this page. Check your connection.")
        }
    }
}

@Composable
fun BrowseScreen(
    vm: BrowseViewModel,
    onItem: (MusicItem) -> Unit,
    onPlayAll: (List<MusicItem.Song>, Int) -> Unit,
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    onLongPress: ((MusicItem) -> Unit)? = null,
    onSwipePlayNext: ((MusicItem) -> Unit)? = null,
    onShuffle: (List<MusicItem.Song>) -> Unit = {},
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val page = state.page
    val songs = page?.shelves?.filter { it.layout == ShelfLayout.List }?.flatMap { it.items }?.filterIsInstance<MusicItem.Song>().orEmpty()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.s)) {
        item { Row(Modifier.padding(horizontal = Space.m)) { ActionButton("‹ Back", onClick = onBack) } }
        item {
            Row(Modifier.fillMaxWidth().padding(Space.m), verticalAlignment = Alignment.CenterVertically) {
                page?.thumbnailUrl?.let { Artwork(it, Modifier.size(Size.card), sizePx = 544) }
                Column(Modifier.padding(start = if (page?.thumbnailUrl != null) Space.m else Space.xs)) {
                    BasicText(page?.title ?: state.title, Modifier.semantics { heading() }, style = CeliumType.Title, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    page?.subtitle?.let { BasicText(it, style = CeliumType.Caption, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    if (songs.isNotEmpty()) Row(Modifier.padding(top = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        ActionButton("Play") { onPlayAll(songs, 0) }
                        ActionButton("Shuffle") { onShuffle(songs) }
                    }
                }
            }
        }
        if (state.loading) item { BasicText("Loading…", Modifier.padding(Space.m), style = CeliumType.Body) }
        state.error?.let { item { ErrorRow(it) { vm.onEvent(BrowseEvent.Retry) } } }
        if (page != null && page.shelves.isEmpty()) item { BasicText("Nothing here yet.", Modifier.padding(Space.m), style = CeliumType.Body) }
        page?.shelves?.forEach { shelf ->
            if (shelf.title.isNotBlank()) item { BasicText(shelf.title, Modifier.padding(horizontal = Space.m, vertical = Space.s).semantics { heading() }, style = CeliumType.Headline) }
            itemsIndexed(shelf.items) { i, item ->
                Row(Modifier.padding(horizontal = Space.m)) {
                    val inList = shelf.layout == ShelfLayout.List && item is MusicItem.Song
                    SongRow(
                        item,
                        // In an album/playlist, tapping a song plays the list from that song.
                        onItem = { if (inList) onPlayAll(songs, songs.indexOf(item).coerceAtLeast(0)) else onItem(it) },
                        index = if (inList) i + 1 else null,
                        onLongPress = onLongPress,
                        onSwipeRight = onSwipePlayNext,
                    )
                }
            }
        }
    }
}
