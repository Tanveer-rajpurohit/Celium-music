package app.celium.music.ui.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.celium.music.feed.HomeFeed
import app.celium.music.sources.ytmusic.FeedKind
import app.celium.music.sources.ytmusic.FeedShelf
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.sources.ytmusic.TitleCleaner
import app.celium.music.ui.color.rememberArtColors
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.components.Artwork
import app.celium.music.ui.components.GlassCircleButton
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.Tag
import app.celium.music.ui.components.glowFor
import app.celium.music.ui.components.glowForSeed
import app.celium.music.ui.components.meshGlow
import app.celium.music.ui.components.LineIcon
import app.celium.music.ui.components.PillSurface
import app.celium.music.ui.components.RingPlayButton
import app.celium.music.ui.components.RowIconButton
import app.celium.music.ui.components.SwipeRow
import app.celium.music.ui.components.bloomColors
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space

/** A list of songs to open as its own page (mix cards, "see all"). */
data class SongList(val title: String, val subtitle: String, val songs: List<MusicItem.Song>)

/**
 * Home (SPEC §4): Apple-Music-style feed built by [HomeFeed]. Top picks as big collage cards,
 * then recently played, quick picks, releases, charts and moods. Works with no account.
 */
@Composable
fun HomeScreen(
    vm: HomeViewModel,
    onItem: (MusicItem) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onLongPress: ((MusicItem) -> Unit)? = null,
    onPlayAll: (List<MusicItem.Song>) -> Unit = {},
    onOpenList: (SongList) -> Unit = {},
    isOnline: () -> Boolean = { true },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var online by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { while (true) { online = isOnline(); kotlinx.coroutines.delay(3_000) } }
    val mixes = state.shelves.filter { it.kind in HomeFeed.MIX_KINDS }
    val others = state.shelves.filter { it.kind !in HomeFeed.MIX_KINDS }
    LazyColumn(modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.l + Space.xs)) {
        item("header") {
            Row(Modifier.fillMaxWidth().padding(horizontal = Space.m), verticalAlignment = Alignment.CenterVertically) {
                val dots = app.celium.music.ui.theme.LocalAppearance.current.dotLogo
                BasicText("Celium", Modifier.weight(1f).semantics { heading() }, style = if (dots) CeliumType.Dots.copy(fontSize = 34.sp) else CeliumType.Display.copy(fontWeight = FontWeight.Medium))
                GlassCircleButton(Icon.Search, "Search", onOpenSearch)
                Spacer(Modifier.width(Space.s))
                GlassCircleButton(Icon.Settings, "Settings", onOpenSettings)
            }
        }
        if (!online) item("offline") {
            Row(Modifier.padding(horizontal = Space.m)) { Tag("Offline · showing your saved feed") }
        }
        if (state.shelves.isEmpty() && state.loading) item("skeleton") { Skeleton() }
        state.error?.let { msg -> item("error") { ErrorRow(msg) { vm.onEvent(HomeEvent.Retry) } } }
        if (mixes.isNotEmpty()) item("top_picks") { TopPicks(mixes, onPlayAll, onOpenList) }
        items(others, key = { it.id }) { shelf ->
            when (shelf.kind) {
                FeedKind.QuickPicks -> SongPages(shelf, onItem, onLongPress, onPlayAll, onOpenList)
                FeedKind.TopSongs, FeedKind.OnRepeat -> SongPages(shelf, onItem, onLongPress, onPlayAll, onOpenList, ranked = true)
                FeedKind.Moods -> Moods(shelf, onItem)
                FeedKind.TopArtists -> Carousel(shelf, onItem, circle = true)
                FeedKind.RecentlyPlayed, FeedKind.Rediscover -> Carousel(shelf, onItem, small = true, onLongPress = onLongPress)
                else -> Carousel(shelf, onItem, onLongPress = onLongPress)
            }
        }
    }
}

@Composable
private fun ShelfTitle(title: String, onMore: (() -> Unit)? = null, onPlay: (() -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().padding(horizontal = Space.m)
        .then(if (onMore != null) Modifier.clip(RoundedCornerShape(Radius.s)).clickable(role = Role.Button, onClick = onMore) else Modifier),
    verticalAlignment = Alignment.CenterVertically,
) {
    BasicText(title, Modifier.semantics { heading() }, style = CeliumType.Title.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (onMore != null) LineIcon(Icon.ChevronRight, Modifier.padding(start = Space.xs), size = 20.dp, color = CeliumColors.TextSecondary)
    Spacer(Modifier.weight(1f))
    if (onPlay != null) ActionButton("Play", icon = Icon.Play, onClick = onPlay)
}

/** "Top picks for you": big cards with a 2×2 album collage over a band in the art's colours. */
@Composable
private fun TopPicks(mixes: List<FeedShelf>, onPlayAll: (List<MusicItem.Song>) -> Unit, onOpenList: (SongList) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
    ShelfTitle("Top picks for you")
    LazyRow(contentPadding = PaddingValues(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        items(mixes, key = { it.id }) { mix ->
            val songs = mix.items.filterIsInstance<MusicItem.Song>()
            val subtitle = songs.map { it.artists.firstOrNull()?.name.orEmpty() }.filter { it.isNotBlank() }.distinct().take(3).joinToString(", ")
            MixCard(mix.title, kicker(mix.kind), subtitle, songs, onOpen = { onOpenList(SongList(mix.title, subtitle, songs)) }, onPlay = { onPlayAll(songs) })
        }
    }
}

private fun kicker(kind: FeedKind) = when (kind) {
    FeedKind.ForYou -> "From your artists"
    FeedKind.DailyMix -> "From your listening"
    FeedKind.BecauseYouLike -> "Similar artists"
    else -> "Today's hits"
}

@Composable
private fun MixCard(title: String, kicker: String, subtitle: String, songs: List<MusicItem.Song>, onOpen: () -> Unit, onPlay: () -> Unit) {
    val w = 236.dp
    val shape = RoundedCornerShape(Radius.l)
    val colors = rememberArtColors(songs.firstOrNull()?.thumbnailUrl)
    val glow = glowFor(colors?.primary, title)
    Column(
        Modifier.width(w).shadow(16.dp, shape, ambientColor = glow.mid, spotColor = glow.mid).clip(shape)
            .meshGlow(glow)
            .clickable(role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) { contentDescription = "$title, ${songs.size} songs. Open" },
    ) {
        Collage(songs.mapNotNull { it.thumbnailUrl }.distinct().take(4), w)
        Row(Modifier.fillMaxWidth().padding(Space.m), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(kicker.uppercase(), style = CeliumType.Caption.copy(color = Color.White.copy(alpha = 0.75f), fontSize = 10.sp, letterSpacing = 0.8.sp))
                BasicText(title, style = CeliumType.Headline.copy(color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(subtitle, style = CeliumType.Caption.copy(color = Color.White.copy(alpha = 0.8f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            RingPlayButton(false, onClick = onPlay, size = 44.dp)
        }
    }
}

/** Four covers in a square grid (one cover fills it when there are fewer). */
@Composable
private fun Collage(urls: List<String>, size: Dp) {
    if (urls.size < 4) { Artwork(urls.firstOrNull(), Modifier.size(size), RoundedCornerShape(0.dp), sizePx = 600); return }
    Column {
        urls.chunked(2).forEach { row ->
            Row { row.forEach { Artwork(it, Modifier.size(size / 2), RoundedCornerShape(0.dp), sizePx = 300) } }
        }
    }
}

/** Songs as pages of four rows that scroll sideways (Quick picks, charts). */
@Composable
private fun SongPages(
    shelf: FeedShelf,
    onItem: (MusicItem) -> Unit,
    onLongPress: ((MusicItem) -> Unit)?,
    onPlayAll: (List<MusicItem.Song>) -> Unit,
    onOpenList: (SongList) -> Unit,
    ranked: Boolean = false,
) = Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
    val songs = shelf.items.filterIsInstance<MusicItem.Song>()
    ShelfTitle(shelf.title, onMore = { onOpenList(SongList(shelf.title, "${songs.size} songs", songs)) }, onPlay = { onPlayAll(songs) })
    BoxWithConstraints {
        val pageW = minOf(maxWidth - Space.xl - Space.m, 420.dp)
        LazyRow(contentPadding = PaddingValues(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            items(shelf.items.withIndex().toList().chunked(4)) { page ->
                Column(Modifier.width(pageW)) {
                    page.forEach { (i, item) -> PageRow(item, if (ranked) i + 1 else null, onItem, onLongPress) }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PageRow(item: MusicItem, rank: Int?, onItem: (MusicItem) -> Unit, onLongPress: ((MusicItem) -> Unit)?) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.s))
        .combinedClickable(role = Role.Button, onLongClick = onLongPress?.let { { it(item) } }) { onItem(item) }
        .padding(vertical = Space.xs + 2.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Row(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "Play ${displayTitle(item)}, ${subtitleOf(item)}" }, verticalAlignment = Alignment.CenterVertically) {
        Artwork(item.thumbnailUrl, Modifier.size(52.dp), RoundedCornerShape(Radius.s), sizePx = 144)
        rank?.let { BasicText("$it", Modifier.padding(start = Space.m).widthIn(min = 20.dp), style = CeliumType.Headline.copy(color = CeliumColors.TextSecondary)) }
        Column(Modifier.padding(start = Space.m).weight(1f)) {
            BasicText(displayTitle(item), style = CeliumType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(subtitleOf(item), style = CeliumType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    if (onLongPress != null && item is MusicItem.Song) RowIconButton(Icon.More, "More for ${displayTitle(item)}", { onLongPress(item) })
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Carousel(shelf: FeedShelf, onItem: (MusicItem) -> Unit, circle: Boolean = false, small: Boolean = false, onLongPress: ((MusicItem) -> Unit)? = null) = Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
    ShelfTitle(shelf.title)
    LazyRow(contentPadding = PaddingValues(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        items(shelf.items, key = { it.key }) { item ->
            val wide = item is MusicItem.Song && item.isVideo && shelf.kind == FeedKind.MusicVideos
            val w = when { circle -> Size.artist; small -> 136.dp; wide -> 240.dp; else -> Size.card }
            Column(
                Modifier.width(w).clip(RoundedCornerShape(Radius.m))
                    .combinedClickable(role = Role.Button, onLongClick = onLongPress?.let { { it(item) } }) { onItem(item) }
                    .semantics(mergeDescendants = true) { contentDescription = "${displayTitle(item)}, ${subtitleOf(item)}" },
                horizontalAlignment = if (circle) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                Artwork(item.thumbnailUrl, Modifier.width(w).aspectRatio(if (wide) 16f / 9f else 1f), if (circle) CircleShape else RoundedCornerShape(Radius.m), sizePx = 400)
                BasicText(displayTitle(item), Modifier.padding(top = Space.s), style = CeliumType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!circle) BasicText(subtitleOf(item), style = CeliumType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Moods & genres: colour tiles in two rows (YouTube's own stripe colour when it gives one). */
@Composable
private fun Moods(shelf: FeedShelf, onItem: (MusicItem) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
    ShelfTitle(shelf.title)
    LazyRow(contentPadding = PaddingValues(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        items(shelf.items.chunked(2)) { pair ->
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                pair.forEach { mood ->
                    Box(
                        Modifier.width(168.dp).height(84.dp).clip(RoundedCornerShape(Radius.m))
                            .meshGlow(glowForSeed(mood.title))
                            .clickable(role = Role.Button) { onItem(mood) }.padding(Space.m),
                        contentAlignment = Alignment.BottomStart,
                    ) { BasicText(mood.title, style = CeliumType.Headline.copy(color = Color.White), maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }
}

/** Placeholder while the first feed is built; gently pulses. */
@Composable
private fun Skeleton() {
    val a by rememberInfiniteTransition().animateFloat(0.45f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse))
    Column(Modifier.graphicsLayer { alpha = a }, verticalArrangement = Arrangement.spacedBy(Space.m)) {
        BasicText("Building your Home…", Modifier.padding(horizontal = Space.m), style = CeliumType.Caption)
        Row(Modifier.padding(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            repeat(2) { Box(Modifier.width(236.dp).height(316.dp).clip(RoundedCornerShape(Radius.l)).background(CeliumColors.Placeholder)) }
        }
        repeat(4) {
            Row(Modifier.padding(horizontal = Space.m), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(Radius.s)).background(CeliumColors.Placeholder))
                Box(Modifier.padding(start = Space.m).width(180.dp).height(14.dp).clip(RoundedCornerShape(Radius.s)).background(CeliumColors.Placeholder))
            }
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
    trailing: (@Composable () -> Unit)? = null,
) {
    SwipeRow(
        onSwipeRight = if (item is MusicItem.Song) onSwipeRight?.let { { it(item) } } else null,
        onSwipeLeft = onSwipeLeft,
        leftLabel = leftLabel,
    ) { SongRowContent(item, onItem, index, onLongPress, trailing) }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SongRowContent(item: MusicItem, onItem: (MusicItem) -> Unit, index: Int?, onLongPress: ((MusicItem) -> Unit)?, trailing: (@Composable () -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.s))
            .combinedClickable(role = Role.Button, onLongClick = onLongPress?.let { { it(item) } }) { onItem(item) }
            .padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "Play ${displayTitle(item)}, ${subtitleOf(item)}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            index?.let { BasicText("$it", Modifier.widthIn(min = Space.l + Space.xs), style = CeliumType.Body.copy(color = CeliumColors.TextSecondary)) }
            Artwork(item.thumbnailUrl, Modifier.size(Size.thumbSmall), if (item is MusicItem.Artist) CircleShape else RoundedCornerShape(Radius.s), sizePx = 144)
            Column(Modifier.padding(start = Space.m).weight(1f)) {
                BasicText(displayTitle(item), style = CeliumType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(subtitleOf(item), style = CeliumType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing?.invoke()
        if (item is MusicItem.Song && onLongPress != null) RowIconButton(Icon.More, "More for ${displayTitle(item)}", { onLongPress(item) })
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
