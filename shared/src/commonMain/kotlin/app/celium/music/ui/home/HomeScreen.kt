package app.celium.music.ui.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.celium.music.feed.HomeFeed
import app.celium.music.resources.Res
import app.celium.music.resources.px_moon
import app.celium.music.resources.px_planet_blue
import app.celium.music.resources.px_planet_pink
import app.celium.music.resources.px_planet_small
import app.celium.music.resources.px_rocket
import app.celium.music.resources.px_saturn
import app.celium.music.resources.px_cassette
import app.celium.music.resources.px_sparkle
import app.celium.music.sources.ytmusic.FeedKind
import app.celium.music.sources.ytmusic.FeedShelf
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.ui.components.BrandMark
import app.celium.music.ui.components.Chip
import app.celium.music.ui.components.GlassIcon
import app.celium.music.ui.components.GradedArt
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.LimePill
import app.celium.music.ui.components.LineIcon
import app.celium.music.ui.components.SectionHeader
import app.celium.music.ui.components.Sprite
import app.celium.music.ui.components.Tag
import app.celium.music.ui.components.glassCard
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.LocalVisualPrefs
import app.celium.music.ui.theme.Space
import org.jetbrains.compose.resources.DrawableResource
import kotlin.math.cos
import kotlin.math.sin

/** A list of songs to open as its own page (mix cards, "see all"). */
data class SongList(val title: String, val subtitle: String, val songs: List<MusicItem.Song>)

/** Pixel sprites used as mood / mix icons, in a fixed order. */
internal val SPRITES: List<DrawableResource> = listOf(
    Res.drawable.px_planet_blue, Res.drawable.px_moon, Res.drawable.px_planet_pink, Res.drawable.px_saturn,
    Res.drawable.px_rocket, Res.drawable.px_cassette, Res.drawable.px_planet_small, Res.drawable.px_sparkle,
)

/**
 * Home (SPEC §4), reference: Universe. Pixel orbit hero, glass mix cards with a lime Play,
 * a track list with ♡, then carousels and moods. Language chips narrow it to one language.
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
    onShuffleAll: (List<MusicItem.Song>) -> Unit = {},
    onOpenList: (SongList) -> Unit = {},
    likedIds: Set<String> = emptySet(),
    onToggleLike: (MusicItem.Song) -> Unit = {},
    isOnline: () -> Boolean = { true },
    scrollToTop: Int = 0,
) {
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(scrollToTop) { if (scrollToTop > 0) list.animateScrollToItem(0) }
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.onEvent(HomeEvent.Shown) }
    var online by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { while (true) { online = isOnline(); kotlinx.coroutines.delay(3_000) } }
    val langMixes = state.shelves.filter { it.kind == FeedKind.LanguageMix }
    var filter by rememberSaveable { mutableStateOf<String?>(null) } // null = For you, else a language mix id
    val selected = langMixes.firstOrNull { it.id == filter }
    val mixes = if (selected != null) listOf(selected) else state.shelves.filter { it.kind in HomeFeed.MIX_KINDS }
    val others = if (selected != null) emptyList() else state.shelves.filter { it.kind !in HomeFeed.MIX_KINDS }
    val tracks = selected?.items?.filterIsInstance<MusicItem.Song>()
        ?: others.firstOrNull { it.kind == FeedKind.QuickPicks }?.items?.filterIsInstance<MusicItem.Song>().orEmpty()

    LazyColumn(modifier.fillMaxSize(), state = list, contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.l)) {
        item("header") {
            Row(Modifier.fillMaxWidth().padding(horizontal = Space.m), verticalAlignment = Alignment.CenterVertically) {
                BrandMark(Modifier.weight(1f))
                GlassIcon(Icon.Search, "Search", onOpenSearch)
                Spacer(Modifier.width(Space.s))
                GlassIcon(Icon.Settings, "Settings", onOpenSettings)
            }
        }
        if (langMixes.size > 1) item("chips") {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Chip("For you", filter == null) { filter = null }
                langMixes.forEach { m -> Chip(m.title.removeSuffix(" hits"), filter == m.id) { filter = m.id } }
            }
        }
        if (!online) item("offline") { Row(Modifier.padding(horizontal = Space.m)) { Tag("Offline · showing your saved feed") } }
        item("orbit") { OrbitHero() }
        if (state.shelves.isEmpty() && state.loading) item("skeleton") { Skeleton() }
        state.error?.let { msg -> item("error") { ErrorRow(msg) { vm.onEvent(HomeEvent.Retry) } } }
        if (mixes.isNotEmpty()) item("mixes") { MixCards(mixes, onPlayAll, onShuffleAll, onOpenList) }
        if (tracks.isNotEmpty()) {
            item("tracks_h") { SectionHeader(if (selected != null) selected.title else "Quick picks", onSeeAll = { onOpenList(SongList(selected?.title ?: "Quick picks", "${tracks.size} songs", tracks)) }) }
            items(tracks.take(8), key = { "t:" + it.videoId }) { s ->
                Row(Modifier.padding(horizontal = Space.m)) {
                    SongRow(s, onItem, onLongPress = onLongPress, liked = s.videoId in likedIds, onToggleLike = onToggleLike)
                }
            }
        }
        items(others.filter { it.kind != FeedKind.QuickPicks }, key = { it.id }) { shelf ->
            when (shelf.kind) {
                FeedKind.Moods -> Moods(shelf, onItem)
                FeedKind.TopArtists -> Carousel(shelf, onItem, onOpenList, circle = true)
                else -> Carousel(shelf, onItem, onOpenList, onLongPress = onLongPress)
            }
        }
    }
}

/**
 * Pixel planets on slow orbits around a big planet (reference: Universe hero). The angle is read
 * only inside layout/draw lambdas, so the animation never recomposes the screen. Still with Reduce motion.
 */
@Composable
private fun OrbitHero() {
    val still = LocalVisualPrefs.current.reduceMotion
    val anim = rememberInfiniteTransition().animateFloat(0f, 360f, infiniteRepeatable(tween(60_000, easing = LinearEasing), RepeatMode.Restart))
    val angle = { if (still) 30f else anim.value }
    Box(Modifier.fillMaxWidth().height(250.dp), contentAlignment = Alignment.Center) {
        val ring = CeliumColors.TextPrimary.copy(alpha = 0.10f)
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height / 2)
            drawCircle(ring, radius = 82.dp.toPx(), center = c, style = Stroke(1.dp.toPx()))
            drawCircle(ring, radius = 120.dp.toPx(), center = c, style = Stroke(1.dp.toPx()))
        }
        // Pixel art isn't rotated (it would smear); the planet floats gently instead.
        Sprite(Res.drawable.px_planet_blue, 120.dp, Modifier.graphicsLayer { translationY = if (still) 0f else sin(Math.toRadiansCompat(angle() * 6f)) * 6.dp.toPx() })
        Orbiting(Res.drawable.px_moon, 36.dp, 120.dp) { angle() + 200f }
        Orbiting(Res.drawable.px_planet_small, 28.dp, 82.dp) { -angle() * 1.6f + 20f }
        Orbiting(Res.drawable.px_sparkle, 18.dp, 120.dp) { angle() * 0.8f + 100f }
        Orbiting(Res.drawable.px_sparkle, 12.dp, 82.dp) { -angle() + 250f }
    }
}

@Composable
private fun Orbiting(res: DrawableResource, size: androidx.compose.ui.unit.Dp, radius: androidx.compose.ui.unit.Dp, deg: () -> Float) {
    Sprite(res, size, Modifier.offset {
        val rad = Math.toRadiansCompat(deg())
        IntOffset((radius.toPx() * cos(rad)).toInt(), (radius.toPx() * sin(rad) * 0.9f).toInt())
    })
}

private object Math { fun toRadiansCompat(deg: Float) = deg / 180f * kotlin.math.PI.toFloat() }

/** Glass mix cards (reference: "My vibes songs · 56 Tracks · ▷ Play · shuffle"), side by side. */
@Composable
private fun MixCards(mixes: List<FeedShelf>, onPlayAll: (List<MusicItem.Song>) -> Unit, onShuffleAll: (List<MusicItem.Song>) -> Unit, onOpenList: (SongList) -> Unit) =
    BoxWithConstraints {
        val w = minOf(maxWidth - Space.xl * 2, 360.dp)
        LazyRow(contentPadding = PaddingValues(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            items(mixes, key = { it.id }) { mix ->
                val songs = mix.items.filterIsInstance<MusicItem.Song>()
                val artists = songs.mapNotNull { it.artists.firstOrNull()?.name }.distinct().take(3).joinToString(", ")
                Row(
                    Modifier.width(w).glassCard().clickable(role = Role.Button) { onOpenList(SongList(mix.title, artists, songs)) }
                        .semantics(mergeDescendants = true) { contentDescription = "${mix.title}, ${songs.size} tracks. Open" }
                        .padding(Space.m),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        BasicText(mix.title, style = CeliumType.Headline.copy(fontSize = 19.sp, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(mix.subtitle?.let { "$it · ${songs.size} tracks" } ?: "${songs.size} Tracks", style = CeliumType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    LimePill("Play") { onPlayAll(songs) }
                    Spacer(Modifier.width(Space.s))
                    GlassIcon(Icon.Shuffle, "Shuffle ${mix.title}", { onShuffleAll(songs) }, size = 38.dp)
                }
            }
        }
    }

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Carousel(shelf: FeedShelf, onItem: (MusicItem) -> Unit, onOpenList: (SongList) -> Unit, circle: Boolean = false, onLongPress: ((MusicItem) -> Unit)? = null) = Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
    val songs = shelf.items.filterIsInstance<MusicItem.Song>()
    SectionHeader(shelf.title, onSeeAll = if (songs.size >= 4) ({ onOpenList(SongList(shelf.title, "${songs.size} songs", songs)) }) else null)
    LazyRow(contentPadding = PaddingValues(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        items(shelf.items, key = { it.key }) { item ->
            val wide = item is MusicItem.Song && item.isVideo && shelf.kind == FeedKind.MusicVideos
            val w = when { circle -> 116.dp; wide -> 240.dp; else -> 148.dp }
            Column(
                Modifier.width(w).clip(RoundedCornerShape(16.dp))
                    .combinedClickable(role = Role.Button, onLongClick = onLongPress?.let { { it(item) } }) { onItem(item) }
                    .semantics(mergeDescendants = true) { contentDescription = "${displayTitle(item)}, ${subtitleOf(item)}" },
            ) {
                GradedArt(item.thumbnailUrl, Modifier.width(w).aspectRatio(if (wide) 16f / 9f else 1f), RoundedCornerShape(if (circle) 18.dp else 16.dp), sizePx = 400)
                BasicText(displayTitle(item), Modifier.padding(top = Space.s), style = CeliumType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(if (circle) "Artist" else subtitleOf(item), style = CeliumType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Moods as glass rows with a pixel sprite (reference: Mira "How do you want to feel right now?"). */
@Composable
private fun Moods(shelf: FeedShelf, onItem: (MusicItem) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
    SectionHeader(shelf.title)
    LazyRow(contentPadding = PaddingValues(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        items(shelf.items.withIndex().toList().chunked(3)) { col ->
            Column(Modifier.width(240.dp), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                col.forEach { (i, mood) ->
                    Row(
                        Modifier.fillMaxWidth().height(56.dp).glassCard(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { onItem(mood) }.padding(horizontal = Space.m),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Sprite(SPRITES[i % SPRITES.size], 26.dp)
                        BasicText(mood.title, Modifier.padding(start = Space.m).weight(1f), style = CeliumType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        LineIcon(Icon.ChevronRight, size = 16.dp, color = CeliumColors.TextSecondary)
                    }
                }
            }
        }
    }
}

/** Placeholder while the first feed is built: the rocket and soft glass blocks. */
@Composable
private fun Skeleton() {
    val a by rememberInfiniteTransition().animateFloat(0.4f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse))
    Column(Modifier.padding(horizontal = Space.m).graphicsLayer { alpha = a }, verticalArrangement = Arrangement.spacedBy(Space.m)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Sprite(Res.drawable.px_rocket, 28.dp)
            BasicText("Building your Home…", Modifier.padding(start = Space.s), style = CeliumType.Caption)
        }
        Box(Modifier.fillMaxWidth().height(76.dp).glassCard())
        repeat(4) { Box(Modifier.fillMaxWidth().height(56.dp).glassCard(RoundedCornerShape(14.dp))) }
    }
}
