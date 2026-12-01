package app.celium.music.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.celium.music.sources.ytmusic.Shelf
import app.celium.music.ui.components.ButtonStyle
import app.celium.music.ui.components.GlassCircleButton
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.ListHeader
import app.celium.music.ui.components.RingPlayButton
import app.celium.music.ui.components.Thumbnails
import app.celium.music.ui.components.TopBar
import app.celium.music.ui.home.SongList
import app.celium.music.ui.home.displayTitle
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.Radius
import coil3.compose.AsyncImage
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
            _state.value.copy(page = if (ref.browseId.startsWith("VL")) browse.browseAll(ref, maxSongs = 1_000) else browse.browse(ref), loading = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value.copy(loading = false, error = "Couldn't load this page. Check your connection.")
        }
    }
}

/** Artist pages are channel ids (UC…); everything else is an album, playlist or mood page. */
private fun isArtist(ref: BrowseRef) = ref.browseId.startsWith("UC")

@Composable
fun BrowseScreen(
    vm: BrowseViewModel,
    ref: BrowseRef,
    onItem: (MusicItem) -> Unit,
    onPlayAll: (List<MusicItem.Song>, Int) -> Unit,
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    onLongPress: ((MusicItem) -> Unit)? = null,
    onSwipePlayNext: ((MusicItem) -> Unit)? = null,
    onShuffle: (List<MusicItem.Song>) -> Unit = {},
    onOpenList: (SongList) -> Unit = {},
    onDownloadAll: (List<MusicItem.Song>) -> Unit = {},
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val page = state.page
    val listSongs = page?.shelves?.filter { it.layout == ShelfLayout.List }?.flatMap { it.items }?.filterIsInstance<MusicItem.Song>().orEmpty()
    if (isArtist(ref)) {
        ArtistPage(state, listSongs, onItem, onPlayAll, onBack, contentPadding, onLongPress, onShuffle, onOpenList) { vm.onEvent(BrowseEvent.Retry) }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        item { TopBar(onBack) }
        item {
            ListHeader(
                page?.title ?: state.title, page?.subtitle, listOfNotNull(page?.thumbnailUrl),
                onPlay = if (listSongs.isEmpty()) null else ({ onPlayAll(listSongs, 0) }),
                onShuffle = if (listSongs.isEmpty()) null else ({ onShuffle(listSongs) }),
                onDownload = if (listSongs.isEmpty()) null else ({ onDownloadAll(listSongs) }),
            )
        }
        if (state.loading) item { BasicText("Loading…", Modifier.padding(Space.m), style = CeliumType.Caption) }
        state.error?.let { item { ErrorRow(it) { vm.onEvent(BrowseEvent.Retry) } } }
        if (page != null && page.shelves.isEmpty()) item { BasicText("Nothing here yet.", Modifier.padding(Space.m), style = CeliumType.Body) }
        page?.shelves?.forEach { shelf ->
            if (shelf.layout == ShelfLayout.List) {
                if (shelf.title.isNotBlank() && page.shelves.size > 1) item { SectionTitle(shelf.title) }
                itemsIndexed(shelf.items) { i, item ->
                    Row(Modifier.padding(horizontal = Space.m)) {
                        SongRow(
                            item,
                            // In an album/playlist, tapping a song plays the list from that song.
                            onItem = { if (item is MusicItem.Song) onPlayAll(listSongs, listSongs.indexOf(item).coerceAtLeast(0)) else onItem(it) },
                            index = if (item is MusicItem.Song) i + 1 else null,
                            onLongPress = onLongPress,
                            onSwipeRight = onSwipePlayNext,
                        )
                    }
                }
            } else item { Rail(shelf, onItem) }
        }
    }
}

@Composable
private fun SectionTitle(text: String) =
    BasicText(text, Modifier.padding(horizontal = Space.m, vertical = Space.s).semantics { heading() }, style = CeliumType.Title.copy(fontWeight = FontWeight.Medium))

/** Artist: full-bleed photo fading into the page, name over it, then songs, releases, related artists. */
@Composable
private fun ArtistPage(
    state: BrowseState,
    songs: List<MusicItem.Song>,
    onItem: (MusicItem) -> Unit,
    onPlayAll: (List<MusicItem.Song>, Int) -> Unit,
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    onLongPress: ((MusicItem) -> Unit)?,
    onShuffle: (List<MusicItem.Song>) -> Unit,
    onOpenList: (SongList) -> Unit,
    onRetry: () -> Unit,
) {
    val page = state.page
    val dir = LocalLayoutDirection.current
    val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val name = page?.title ?: state.title
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = contentPadding.calculateStartPadding(dir), end = contentPadding.calculateEndPadding(dir), bottom = contentPadding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        item("hero") {
            val bg = CeliumColors.Background
            Box(Modifier.fillMaxWidth().height(380.dp)) {
                AsyncImage(
                    model = page?.thumbnailUrl?.let { Thumbnails.sized(it, 1080) }, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize().background(CeliumColors.Placeholder),
                )
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.25f), 0.45f to Color.Transparent, 1f to bg)))
                GlassCircleButton(Icon.Back, "Back", onBack, Modifier.padding(start = Space.m, top = top + Space.s), tint = Color.White, glassTint = Color.White.copy(alpha = 0.18f))
                Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = Space.m), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        BasicText(name, Modifier.semantics { heading() }, style = CeliumType.Display.copy(fontSize = 40.sp, fontWeight = FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        page?.subtitle?.let { BasicText(it, style = CeliumType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    if (songs.isNotEmpty()) RingPlayButton(false, onClick = { onPlayAll(songs, 0) }, size = 56.dp)
                }
            }
        }
        if (songs.isNotEmpty()) item("actions") {
            Row(Modifier.padding(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                ActionButton("Play", Modifier.weight(1f), icon = Icon.Play, primary = true) { onPlayAll(songs, 0) }
                ActionButton("Shuffle", Modifier.weight(1f), icon = Icon.Shuffle) { onShuffle(songs) }
            }
        }
        if (state.loading) item { BasicText("Loading…", Modifier.padding(Space.m), style = CeliumType.Caption) }
        state.error?.let { item { ErrorRow(it, onRetry) } }
        page?.shelves?.forEach { shelf ->
            if (shelf.layout == ShelfLayout.List) {
                val list = shelf.items.filterIsInstance<MusicItem.Song>()
                item {
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpenList(SongList("$name · ${shelf.title.ifBlank { "Songs" }}", "${list.size} songs", list)) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionTitle(shelf.title.ifBlank { "Top songs" })
                        app.celium.music.ui.components.LineIcon(Icon.ChevronRight, size = 20.dp, color = CeliumColors.TextSecondary)
                    }
                }
                itemsIndexed(list.take(5)) { i, s ->
                    Row(Modifier.padding(horizontal = Space.m)) { SongRow(s, { onPlayAll(list, i) }, onLongPress = onLongPress) }
                }
            } else item { Rail(shelf, onItem) }
        }
    }
}

/** A sideways shelf: artists as circles, videos wide, everything else square. */
@Composable
private fun Rail(shelf: Shelf, onItem: (MusicItem) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
    if (shelf.title.isNotBlank()) SectionTitle(shelf.title)
    LazyRow(contentPadding = PaddingValues(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        items(shelf.items, key = { it.key }) { item ->
            val circle = item is MusicItem.Artist
            val wide = item is MusicItem.Song && item.isVideo
            val w = when { circle -> 112.dp; wide -> 220.dp; else -> 148.dp }
            Column(
                Modifier.width(w).clip(RoundedCornerShape(Radius.m)).clickable(role = Role.Button) { onItem(item) },
                horizontalAlignment = if (circle) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                Artwork(item.thumbnailUrl, Modifier.width(w).aspectRatio(if (wide) 16f / 9f else 1f), if (circle) CircleShape else RoundedCornerShape(Radius.m), sizePx = 400)
                BasicText(displayTitle(item), Modifier.padding(top = Space.s), style = CeliumType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!circle) BasicText(subtitleOf(item), style = CeliumType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
