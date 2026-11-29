package app.celium.music.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.celium.music.sources.ytmusic.FeedKind
import app.celium.music.sources.ytmusic.FeedShelf
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.sources.ytmusic.TitleCleaner
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.components.Artwork
import app.celium.music.ui.components.SwipeRow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.celium.music.ui.components.GlassCircleButton
import app.celium.music.ui.components.GlowCard
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.LimeTag
import app.celium.music.ui.components.PillSurface
import app.celium.music.ui.components.RingPlayButton
import app.celium.music.ui.components.bloomColors
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space

/** Home: the default Celium feed (SPEC §4), no account needed. Reference-style glass + glow design. */
@Composable
fun HomeScreen(
    vm: HomeViewModel,
    onItem: (MusicItem) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onOpenDiagnostics: (() -> Unit)? = null,
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onLongPress: ((MusicItem) -> Unit)? = null,
    onSwipePlayNext: ((MusicItem) -> Unit)? = null,
    onPlayAll: (List<MusicItem.Song>) -> Unit = {},
    isOnline: () -> Boolean = { true },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var online by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { while (true) { online = isOnline(); kotlinx.coroutines.delay(3_000) } }
    LazyColumn(modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.l)) {
        item("header") {
            Row(Modifier.fillMaxWidth().padding(horizontal = Space.m), verticalAlignment = Alignment.CenterVertically) {
                BasicText("Celium", Modifier.semantics { heading() }, style = CeliumType.Dots.copy(fontSize = 34.sp))
                Spacer(Modifier.weight(1f))
                onOpenDiagnostics?.let { BasicText("Diagnostics", Modifier.clip(RoundedCornerShape(Radius.l)).clickable(role = Role.Button, onClick = it).padding(Space.s), style = CeliumType.Caption) }
                GlassCircleButton(Icon.Search, "Search", onOpenSearch)
                Spacer(Modifier.width(Space.s))
                GlassCircleButton(Icon.Settings, "Settings", onOpenSettings)
            }
        }
        if (!online) item("offline") {
            Row(Modifier.padding(horizontal = Space.m)) { LimeTag("Offline · showing saved feed. Downloaded and cached songs still play.") }
        }
        if (state.shelves.isEmpty() && state.loading) item("skeleton") { Skeleton() }
        if (state.failed.isNotEmpty()) item("error") {
            ErrorRow(if (state.shelves.isEmpty()) "Couldn't load your feed. Check your connection." else "Some shelves couldn't load.") { vm.onEvent(HomeEvent.Retry) }
        }
        items(state.shelves, key = { it.id }) { shelf ->
            when (shelf.kind) {
                FeedKind.Hero -> Hero(shelf.items.first(), onItem)
                FeedKind.QuickPicks -> QuickPicks(shelf, onItem, onLongPress, onSwipePlayNext)
                FeedKind.LanguageMix, FeedKind.ForYou -> MixCard(shelf, onPlayAll)
                FeedKind.TopSongs, FeedKind.OnRepeat -> Ranked(shelf, onItem, onLongPress)
                FeedKind.Moods -> Moods(shelf, onItem)
                FeedKind.TopArtists -> Carousel(shelf, onItem, circle = true)
                else -> Carousel(shelf, onItem)
            }
        }
    }
}

@Composable
private fun ShelfTitle(title: String, trailing: String? = null) = Row(Modifier.fillMaxWidth().padding(horizontal = Space.m), verticalAlignment = Alignment.Bottom) {
    BasicText(title, Modifier.weight(1f).semantics { heading() }, style = CeliumType.Title)
    trailing?.let { BasicText(it, style = CeliumType.Caption) }
}

@Composable
private fun Hero(item: MusicItem, onItem: (MusicItem) -> Unit) {
    GlowCard(
        item.thumbnailUrl, item.key,
        Modifier.padding(horizontal = Space.m).fillMaxWidth().height(Size.hero + Space.xl * 2),
        onClick = { onItem(item) },
        description = "Today's pick: ${displayTitle(item)}",
    ) {
        Column(Modifier.align(Alignment.TopStart).padding(Space.l)) {
            LimeTag("Today's pick")
        }
        Column(Modifier.align(Alignment.BottomStart).padding(Space.l).padding(end = Size.glassButton + Space.xl)) {
            BasicText(displayTitle(item), style = CeliumType.Display.copy(color = Color.White, fontSize = 30.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText(subtitleOf(item), style = CeliumType.Body.copy(color = Color.White.copy(alpha = 0.8f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        RingPlayButton(false, onClick = { onItem(item) }, modifier = Modifier.align(Alignment.BottomEnd).padding(Space.l), size = 58.dp)
    }
}

/** Language mix: one glowing card that plays the whole mix (reference: gradient score cards). */
@Composable
private fun MixCard(shelf: FeedShelf, onPlayAll: (List<MusicItem.Song>) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
    val songs = shelf.items.filterIsInstance<MusicItem.Song>()
    val first = songs.firstOrNull()
    GlowCard(
        first?.thumbnailUrl, shelf.id,
        Modifier.padding(horizontal = Space.m).fillMaxWidth().height(Size.mixCard),
        onClick = { onPlayAll(songs) },
        description = "${shelf.title}, ${songs.size} songs. Play",
    ) {
        Column(Modifier.align(Alignment.TopStart).padding(Space.l)) {
            BasicText(shelf.title, style = CeliumType.Title.copy(color = Color.White))
            BasicText(songs.take(3).joinToString(" · ") { it.artists.firstOrNull()?.name.orEmpty() }, style = CeliumType.Caption.copy(color = Color.White.copy(alpha = 0.8f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.align(Alignment.BottomStart).padding(Space.l), verticalAlignment = Alignment.Bottom) {
            BasicText("${songs.size}", style = CeliumType.Dots.copy(color = Color.White, fontSize = 44.sp))
            BasicText(" songs", Modifier.padding(bottom = Space.s), style = CeliumType.Caption.copy(color = Color.White.copy(alpha = 0.8f)))
        }
        RingPlayButton(false, onClick = { onPlayAll(songs) }, modifier = Modifier.align(Alignment.BottomEnd).padding(Space.l), size = 52.dp)
    }
}

/** Quick picks as white pills in columns of 4 (reference: contact pills). */
@Composable
private fun QuickPicks(shelf: FeedShelf, onItem: (MusicItem) -> Unit, onLongPress: ((MusicItem) -> Unit)?, onSwipe: ((MusicItem) -> Unit)?) = Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
    ShelfTitle(shelf.title)
    LazyRow(contentPadding = PaddingValues(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        items(shelf.items.chunked(4)) { column ->
            Column(Modifier.width(Size.cardWide), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                column.forEach { item ->
                    // No swipe here: this shelf scrolls sideways. Long-press offers Play next.
                    PillSurface(Modifier.fillMaxWidth().height(Size.pill)) { PillRow(item, onItem, onLongPress) }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PillRow(item: MusicItem, onItem: (MusicItem) -> Unit, onLongPress: ((MusicItem) -> Unit)?) = Row(
    Modifier.fillMaxSize().combinedClickable(role = Role.Button, onLongClick = onLongPress?.let { { it(item) } }) { onItem(item) }
        .padding(start = Space.m, end = Space.s)
        .semantics(mergeDescendants = true) { contentDescription = "Play ${displayTitle(item)}, ${subtitleOf(item)}" },
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        BasicText(displayTitle(item), style = CeliumType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(subtitleOf(item), style = CeliumType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Artwork(item.thumbnailUrl, Modifier.size(Size.thumbSmall), CircleShape, sizePx = 144)
}

/** Chart list with dot-matrix rank numbers. */
@Composable
private fun Ranked(shelf: FeedShelf, onItem: (MusicItem) -> Unit, onLongPress: ((MusicItem) -> Unit)?) = Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
    ShelfTitle(shelf.title, "Top ${shelf.items.size}")
    LazyRow(contentPadding = PaddingValues(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        items(shelf.items.withIndex().toList().chunked(4)) { column ->
            Column(Modifier.width(Size.cardWide), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                column.forEach { (i, item) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText("${i + 1}".padStart(2, '0'), Modifier.width(Space.xl + Space.s), style = CeliumType.Dots.copy(fontSize = 20.sp, color = CeliumColors.TextSecondary))
                        SongRow(item, onItem, onLongPress = onLongPress)
                    }
                }
            }
        }
    }
}

@Composable
private fun Carousel(shelf: FeedShelf, onItem: (MusicItem) -> Unit, circle: Boolean = false) = Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
    ShelfTitle(shelf.title)
    LazyRow(contentPadding = PaddingValues(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        items(shelf.items, key = { it.key }) { item ->
            val w = if (circle) Size.artist else Size.card
            Column(
                Modifier.width(w).clip(RoundedCornerShape(Radius.m)).clickable(role = Role.Button) { onItem(item) }
                    .semantics(mergeDescendants = true) { contentDescription = "${displayTitle(item)}, ${subtitleOf(item)}" },
            ) {
                val wide = item is MusicItem.Song && item.isVideo
                Artwork(item.thumbnailUrl, Modifier.width(w).aspectRatio(if (wide) 16f / 9f else 1f), if (circle) CircleShape else RoundedCornerShape(Radius.l), sizePx = 400)
                BasicText(displayTitle(item), Modifier.padding(top = Space.s), style = CeliumType.Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                BasicText(subtitleOf(item), style = CeliumType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Moods as gradient pills (reference: coloured pill tags). */
@Composable
private fun Moods(shelf: FeedShelf, onItem: (MusicItem) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
    ShelfTitle(shelf.title)
    LazyRow(contentPadding = PaddingValues(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        items(shelf.items.chunked(2)) { pair ->
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                pair.forEach { mood ->
                    Box(
                        Modifier.width(Size.card).height(Size.moodTile).clip(RoundedCornerShape(Radius.l))
                            .background(Brush.horizontalGradient(bloomColors(mood.title)))
                            .clickable(role = Role.Button) { onItem(mood) }.padding(horizontal = Space.m),
                        contentAlignment = Alignment.CenterStart,
                    ) { BasicText(mood.title, style = CeliumType.Body.copy(color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }
}

@Composable
private fun Skeleton() = Column(Modifier.padding(horizontal = Space.m), verticalArrangement = Arrangement.spacedBy(Space.m)) {
    Box(Modifier.fillMaxWidth().height(Size.hero + Space.xl * 2).clip(RoundedCornerShape(Radius.xl)).background(CeliumColors.Placeholder))
    repeat(2) {
        Box(Modifier.width(Size.card).height(Space.l).clip(RoundedCornerShape(Radius.s)).background(CeliumColors.Placeholder))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            repeat(3) { Box(Modifier.size(Size.card).clip(RoundedCornerShape(Radius.l)).background(CeliumColors.Surface)) }
        }
    }
}

@Composable
fun ErrorRow(message: String, onRetry: () -> Unit) = PillSurface(Modifier.padding(horizontal = Space.m).fillMaxWidth()) {
    Row(Modifier.padding(Space.s), verticalAlignment = Alignment.CenterVertically) {
        BasicText(message, Modifier.weight(1f).padding(start = Space.s), style = CeliumType.Body)
        ActionButton("Retry", onClick = onRetry)
    }
}

@Composable
fun SongRow(
    item: MusicItem,
    onItem: (MusicItem) -> Unit,
    index: Int? = null,
    onLongPress: ((MusicItem) -> Unit)? = null,
    onSwipeRight: ((MusicItem) -> Unit)? = null,
    onSwipeLeft: (() -> Unit)? = null,
    leftLabel: String = "Remove",
) {
    SwipeRow(
        onSwipeRight = if (item is MusicItem.Song) onSwipeRight?.let { { it(item) } } else null,
        onSwipeLeft = onSwipeLeft,
        leftLabel = leftLabel,
    ) { SongRowContent(item, onItem, index, onLongPress) }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SongRowContent(item: MusicItem, onItem: (MusicItem) -> Unit, index: Int?, onLongPress: ((MusicItem) -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.s))
            .combinedClickable(role = Role.Button, onLongClick = onLongPress?.let { { it(item) } }) { onItem(item) }
            .semantics(mergeDescendants = true) { contentDescription = "Play ${displayTitle(item)}, ${subtitleOf(item)}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        index?.let { BasicText("$it", Modifier.widthIn(min = Space.l), style = CeliumType.Headline.copy(color = CeliumColors.TextSecondary)) }
        Artwork(item.thumbnailUrl, Modifier.size(Size.thumbSmall), sizePx = 144)
        Column(Modifier.padding(start = Space.s).weight(1f)) {
            BasicText(displayTitle(item), style = CeliumType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(subtitleOf(item), style = CeliumType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Title for display: music-video noise removed (F-quality: research §3.3). */
fun displayTitle(item: MusicItem): String = if (item is MusicItem.Song) TitleCleaner.clean(item.title) else item.title

fun subtitleOf(item: MusicItem): String = when (item) {
    is MusicItem.Song -> listOfNotNull(item.artistLine.ifBlank { null }, item.albumTitle).joinToString(" · ")
    is MusicItem.Album -> item.subtitle
    is MusicItem.Playlist -> item.subtitle
    is MusicItem.Artist -> item.subtitle
    is MusicItem.Mood -> "Mood"
}
