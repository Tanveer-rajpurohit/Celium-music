package app.celium.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.celium.music.sources.ytmusic.BrowseRef
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.sources.ytmusic.MusicLanguage
import app.celium.music.ui.browse.BrowseScreen
import app.celium.music.ui.browse.BrowseViewModel
import app.celium.music.ui.components.SongActionsSheet
import app.celium.music.ui.components.TabBar
import app.celium.music.ui.components.TextPrompt
import app.celium.music.ui.components.Toast
import app.celium.music.ui.components.ToastBar
import app.celium.music.ui.diagnostics.DiagnosticsScreen
import app.celium.music.ui.diagnostics.DiagnosticsViewModel
import app.celium.music.ui.home.HomeScreen
import app.celium.music.ui.home.HomeViewModel
import app.celium.music.ui.home.displayTitle
import app.celium.music.ui.library.LibraryScreen
import app.celium.music.ui.library.PlaylistScreen
import app.celium.music.ui.nowplaying.NowPlayingBar
import app.celium.music.ui.onboarding.LanguageScreen
import app.celium.music.ui.onboarding.ArtistScreen
import app.celium.music.ui.player.PlayerScreen
import app.celium.music.ui.queue.QueueScreen
import app.celium.music.ui.search.SearchScreen
import app.celium.music.ui.settings.SettingsScreen
import app.celium.music.ui.search.SearchViewModel
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space
import androidx.compose.runtime.CompositionLocalProvider
import app.celium.music.ui.components.LocalBackdrop
import app.celium.music.ui.theme.CeliumTheme
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The three main sections (F052). Each keeps its own back stack. */
enum class Tab(val label: String) { Home("Home"), Search("Search"), Library("Library") }

private sealed interface Route {
    data object Home : Route
    data object Search : Route
    data object Library : Route
    data object Diagnostics : Route
    data object Queue : Route
    data object Languages : Route
    data object Artists : Route
    data object Player : Route
    data object Settings : Route
    data class Browse(val ref: BrowseRef, val title: String) : Route
    data class LocalPlaylist(val id: Long) : Route
}

/** A dialog asking for a playlist name. [onName] receives the entered text. */
private data class Prompt(val title: String, val initial: String, val confirm: String, val onName: (String) -> Unit)

/** Root of the app, shared by Android and desktop. Opens on Home. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class) // BackHandler
@Composable
fun App(container: AppContainer) {
    CeliumTheme { AppContent(container) }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class) // BackHandler
@Composable
private fun AppContent(container: AppContainer) {
    setSingletonImageLoaderFactory { ctx ->
        ImageLoader.Builder(ctx).components { add(KtorNetworkFetcherFactory(httpClient = { container.imageHttp })) }.crossfade(true).build()
    }
    val stacks = remember { Tab.entries.associateWith { tab -> mutableStateListOf(rootOf(tab)) } }
    var tab by remember { mutableStateOf(Tab.Home) }
    val stack = stacks.getValue(tab)
    val library = container.library
    val uiScope = rememberCoroutineScope()

    var toast by remember { mutableStateOf<Toast?>(null) }
    fun showToast(message: String, undo: (() -> Unit)? = null) {
        val t = Toast(message, undo, kotlin.random.Random.nextLong())
        toast = t
        uiScope.launch { delay(4_000); if (toast?.id == t.id) toast = null }
    }
    var prompt by remember { mutableStateOf<Prompt?>(null) }
    var actionsFor by remember { mutableStateOf<MusicItem.Song?>(null) }

    val swipePlayNext: (MusicItem) -> Unit = { item ->
        if (item is MusicItem.Song) { container.playback.playNext(item); showToast("Playing next: ${displayTitle(item)}") }
    }
    val longPress: (MusicItem) -> Unit = { if (it is MusicItem.Song) actionsFor = it }
    val play: (List<MusicItem.Song>, Int) -> Unit = { songs, start -> container.playback.playAll(songs, start) }
    val shuffle: (List<MusicItem.Song>) -> Unit = { songs -> container.playback.playShuffled(songs) }
    fun newPlaylist(thenAdd: MusicItem.Song? = null) {
        prompt = Prompt("New playlist", "", "Create") { name ->
            uiScope.launch {
                val id = library.createPlaylist(name)
                thenAdd?.let { library.addToPlaylist(id, it) }
                showToast(if (thenAdd != null) "Added to $name" else "Created $name")
            }
        }
    }

    var startLangs by remember { mutableStateOf<List<MusicLanguage>?>(null) }
    var homeKey by remember { mutableStateOf(0) }
    var pickLangs by remember { mutableStateOf<List<MusicLanguage>>(emptyList()) }
    var pickArtists by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(Unit) {
        if (!container.settings.onboardingDone()) {
            startLangs = container.settings.languages(container.region)
            stacks.getValue(Tab.Home).add(Route.Languages)
        }
    }

    val nowPlaying by container.playback.nowPlaying.collectAsStateWithLifecycle()
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    val route = stack.last()
    val fullScreen = route == Route.Player || route == Route.Languages || route == Route.Artists
    val bottomPad = Size.tabBar + Space.m + (if (nowPlaying != null) Size.nowPlayingBar + Space.s else 0.dp)
    val content = PaddingValues(top = safe.calculateTopPadding() + Space.m, bottom = safe.calculateBottomPadding() + bottomPad)

    fun open(item: MusicItem) = when (item) {
        is MusicItem.Song -> container.playback.play(item)
        is MusicItem.Album -> stack.add(Route.Browse(item.ref, item.title))
        is MusicItem.Playlist -> stack.add(Route.Browse(item.ref, item.title))
        is MusicItem.Artist -> stack.add(Route.Browse(item.ref, item.title))
        is MusicItem.Mood -> stack.add(Route.Browse(item.ref, item.title))
    }

    val backdrop = rememberLayerBackdrop()
    // Hide the tabs while scrolling down (focus on content + mini player), show on scroll up.
    var tabsVisible by remember { mutableStateOf(true) }
    val scrollWatcher = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (available.y < -8f) tabsVisible = false else if (available.y > 8f) tabsVisible = true
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    Box(Modifier.fillMaxSize().background(CeliumColors.Background)) {
        BackHandler(enabled = stack.size > 1 || tab != Tab.Home) { if (stack.size > 1) stack.removeLast() else tab = Tab.Home }
        // Screen content is the backdrop the floating glass controls refract.
        Box(Modifier.fillMaxSize().background(CeliumColors.Background).layerBackdrop(backdrop).nestedScroll(scrollWatcher)) {
        when (route) {
            Route.Languages -> LanguageScreen(startLangs ?: emptyList()) { codes ->
                uiScope.launch {
                    codes?.let { container.settings.setLanguages(it) }
                    pickLangs = container.settings.languages(container.region)
                    pickArtists = container.settings.favouriteArtists()
                    stack.removeLast()
                    stack.add(Route.Artists) // step 2: favourite artists
                }
            }
            Route.Artists -> ArtistScreen(
                languages = pickLangs,
                initial = pickArtists,
                searchArtists = { q -> container.guestBrowse.search(q).shelves.flatMap { it.items }.filterIsInstance<MusicItem.Artist>() },
                onDone = { names ->
                    uiScope.launch {
                        container.settings.setFavouriteArtists(names)
                        container.settings.setOnboardingDone()
                        homeKey++ // rebuild the feed with the new picks
                        stack.removeLast()
                    }
                },
                onSkip = { uiScope.launch { container.settings.setOnboardingDone(); homeKey++; stack.removeLast() } },
            )
            Route.Home -> HomeScreen(
                viewModel(key = "home$homeKey") { HomeViewModel(container.defaultFeed) { shelves -> container.personalShelves(shelves) } }, onItem = ::open, contentPadding = content,
                onOpenDiagnostics = if (container.isDebug) ({ stack.add(Route.Diagnostics) }) else null,
                onOpenSearch = { tab = Tab.Search },
                onOpenSettings = { stack.add(Route.Settings) },
                onLongPress = longPress,
                onSwipePlayNext = swipePlayNext,
                onPlayAll = { songs -> container.playback.playAll(songs, 0, app.celium.music.player.QueueOrigin.Album) },
                isOnline = container.isOnline,
            )
            Route.Search -> SearchScreen(
                viewModel { SearchViewModel(container.guestBrowse, container.settings) }, onItem = ::open, onBack = { tab = Tab.Home },
                contentPadding = content, onLongPress = longPress, onSwipePlayNext = swipePlayNext,
            )
            Route.Settings -> SettingsScreen(container, content, onBack = { stack.removeLast() }, onFeedChanged = { homeKey++ }, onToast = { showToast(it) },
                onEditArtists = { uiScope.launch { pickLangs = container.settings.languages(container.region); pickArtists = container.settings.favouriteArtists(); stack.add(Route.Artists) } })
            Route.Library -> LibraryScreen(
                library, content, onPlay = play,
                onOpenSettings = { stack.add(Route.Settings) },
                onOpenPlaylist = { stack.add(Route.LocalPlaylist(it.id)) },
                onNewPlaylist = { newPlaylist() },
                onLongPress = longPress,
                onSwipePlayNext = swipePlayNext,
                onUnlike = { s -> uiScope.launch { library.setLiked(s, false) }; showToast("Removed from Liked") { uiScope.launch { library.setLiked(s, true) } } },
                onClearHistory = { uiScope.launch { library.clearHistory() }; showToast("History cleared") },
                onShuffle = shuffle,
            )
            is Route.LocalPlaylist -> PlaylistScreen(
                library, route.id, content,
                onBack = { stack.removeLast() },
                onPlay = play,
                onRename = { current -> prompt = Prompt("Rename playlist", current, "Save") { name -> uiScope.launch { library.rename(route.id, name) } } },
                onDelete = { uiScope.launch { library.delete(route.id) }; stack.removeLast(); showToast("Playlist deleted") },
                onRemoveTrack = { tracks, i ->
                    uiScope.launch { library.setTracks(route.id, tracks.filterIndexed { j, _ -> j != i }) }
                    showToast("Removed from playlist") { uiScope.launch { library.setTracks(route.id, tracks) } }
                },
                onLongPress = longPress,
                onSwipePlayNext = swipePlayNext,
                onShuffle = shuffle,
            )
            Route.Player -> PlayerScreen(container.playback, library, onClose = { stack.removeLast() }, onOpenQueue = { stack.add(Route.Queue) },
                lyrics = { song, pos -> app.celium.music.ui.player.LyricsCard(container.lyrics, song, pos, container.playback::seekTo) })
            Route.Queue -> QueueScreen(container.playback, onBack = { stack.removeLast() }, contentPadding = content, onRemoved = { msg, undo -> showToast(msg, undo) })
            Route.Diagnostics -> DiagnosticsScreen(viewModel { DiagnosticsViewModel(container) }, onBack = { stack.removeLast() })
            is Route.Browse -> BrowseScreen(
                viewModel(key = route.ref.toString()) { BrowseViewModel(container.guestBrowse, route.ref, route.title) },
                onItem = ::open, onPlayAll = play, onBack = { stack.removeLast() },
                contentPadding = content, onLongPress = longPress, onSwipePlayNext = swipePlayNext,
                onShuffle = shuffle,
            )
        }
        }

        if (!fullScreen) CompositionLocalProvider(LocalBackdrop provides backdrop) { Column(
            Modifier.align(Alignment.BottomCenter).padding(WindowInsets.navigationBars.asPaddingValues()),
        ) {
            toast?.let { tst -> ToastBar(tst, onUndo = { tst.undo?.invoke(); toast = null }, modifier = Modifier.padding(horizontal = Space.s, vertical = Space.xs)) }
            nowPlaying?.let { np ->
                NowPlayingBar(
                    np,
                    onOpen = { stack.add(Route.Player) },
                    onPrevious = container.playback::previous,
                    onTogglePause = container.playback::togglePause,
                    onNext = container.playback::next,
                )
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = tabsVisible || nowPlaying == null,
                enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.slideOutVertically { it } + androidx.compose.animation.fadeOut(),
            ) {
                TabBar(tab, onSelect = { t -> tabsVisible = true; if (t == tab) stacks.getValue(t).let { s -> while (s.size > 1) s.removeLast() } else tab = t })
            }
        } }

        actionsFor?.let { song ->
            val liked by library.isLiked(song.videoId).collectAsState(false)
            val playlists by library.playlists.collectAsState(emptyList())
            SongActionsSheet(
                song, liked, playlists,
                onPlayNext = { container.playback.playNext(song); actionsFor = null; showToast("Playing next") },
                onAddToQueue = { container.playback.addToQueue(song); actionsFor = null; showToast("Added to queue") },
                onToggleLike = { uiScope.launch { library.setLiked(song, !liked) }; actionsFor = null; showToast(if (liked) "Removed from Liked" else "Added to Liked") },
                onAddToPlaylist = { id -> uiScope.launch { library.addToPlaylist(id, song) }; actionsFor = null; showToast("Added to playlist") },
                onNewPlaylist = { actionsFor = null; newPlaylist(thenAdd = song) },
                onDismiss = { actionsFor = null },
            )
        }
        prompt?.let { p -> TextPrompt(p.title, p.initial, p.confirm, onConfirm = { p.onName(it); prompt = null }, onDismiss = { prompt = null }) }
    }
}

private fun rootOf(tab: Tab): Route = when (tab) {
    Tab.Home -> Route.Home
    Tab.Search -> Route.Search
    Tab.Library -> Route.Library
}
