package app.celium.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import app.celium.music.sources.ytmusic.BrowseRef
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.ui.browse.BrowseScreen
import app.celium.music.ui.browse.BrowseViewModel
import app.celium.music.ui.diagnostics.DiagnosticsScreen
import app.celium.music.ui.diagnostics.DiagnosticsViewModel
import app.celium.music.ui.home.HomeScreen
import app.celium.music.ui.home.HomeViewModel
import app.celium.music.ui.nowplaying.NowPlayingBar
import app.celium.music.ui.queue.QueueScreen
import app.celium.music.ui.player.PlayerScreen
import app.celium.music.ui.onboarding.LanguageScreen
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import app.celium.music.sources.ytmusic.MusicLanguage
import app.celium.music.ui.components.SongActionsSheet
import app.celium.music.ui.components.Toast
import app.celium.music.ui.components.ToastBar
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.celium.music.ui.search.SearchScreen
import app.celium.music.ui.search.SearchViewModel
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space

private sealed interface Route {
    data object Home : Route
    data object Diagnostics : Route
    data object Search : Route
    data object Queue : Route
    data object Languages : Route
    data object Player : Route
    data class Browse(val ref: BrowseRef, val title: String) : Route
}

/** Root of the app, shared by Android and desktop. Opens on Home. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class) // BackHandler
@Composable
fun App(container: AppContainer) {
    setSingletonImageLoaderFactory { ctx ->
        ImageLoader.Builder(ctx).components { add(KtorNetworkFetcherFactory(httpClient = { container.imageHttp })) }.crossfade(true).build()
    }
    val stack = remember { mutableStateListOf<Route>(Route.Home) }
    var actionsFor by remember { mutableStateOf<MusicItem.Song?>(null) }
    val uiScope = rememberCoroutineScope()
    var toast by remember { mutableStateOf<Toast?>(null) }
    fun showToast(message: String, undo: (() -> Unit)? = null) {
        val t = Toast(message, undo, kotlin.random.Random.nextLong())
        toast = t
        uiScope.launch { kotlinx.coroutines.delay(4_000); if (toast?.id == t.id) toast = null }
    }
    val swipePlayNext: (MusicItem) -> Unit = { item ->
        if (item is MusicItem.Song) { container.playback.playNext(item); showToast("Playing next: ${app.celium.music.ui.home.displayTitle(item)}") }
    }
    var startLangs by remember { mutableStateOf<List<MusicLanguage>?>(null) }
    var homeKey by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        if (!container.settings.onboardingDone()) {
            startLangs = container.settings.languages(container.region)
            stack.add(Route.Languages)
        }
    }
    val longPress: (MusicItem) -> Unit = { if (it is MusicItem.Song) actionsFor = it }
    val nowPlaying by container.playback.nowPlaying.collectAsStateWithLifecycle()
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    val bottomPad = if (nowPlaying != null) Size.nowPlayingBar + Space.l else Space.l
    val content = PaddingValues(top = safe.calculateTopPadding() + Space.m, bottom = safe.calculateBottomPadding() + bottomPad)

    fun open(item: MusicItem) = when (item) {
        is MusicItem.Song -> container.playback.play(item)
        is MusicItem.Album -> stack.add(Route.Browse(item.ref, item.title))
        is MusicItem.Playlist -> stack.add(Route.Browse(item.ref, item.title))
        is MusicItem.Artist -> stack.add(Route.Browse(item.ref, item.title))
        is MusicItem.Mood -> stack.add(Route.Browse(item.ref, item.title))
    }

    Box(Modifier.fillMaxSize().background(CeliumColors.Background)) {
        BackHandler(enabled = stack.size > 1) { stack.removeLast() }
        when (val route = stack.last()) {
            Route.Languages -> LanguageScreen(startLangs ?: emptyList()) { codes ->
                uiScope.launch {
                    codes?.let { container.settings.setLanguages(it) }
                    container.settings.setOnboardingDone()
                    homeKey++ // rebuild the feed with the new languages
                    stack.removeLast()
                }
            }
            Route.Home -> HomeScreen(
                viewModel(key = "home$homeKey") { HomeViewModel(container.defaultFeed) }, onItem = ::open, contentPadding = content,
                onOpenDiagnostics = if (container.isDebug) ({ stack.add(Route.Diagnostics) }) else null,
                onOpenSearch = { stack.add(Route.Search) },
                onLongPress = longPress,
                onSwipePlayNext = swipePlayNext,
            )
            Route.Player -> PlayerScreen(container.playback, onClose = { stack.removeLast() }, onOpenQueue = { stack.add(Route.Queue) })
            Route.Queue -> QueueScreen(container.playback, onBack = { stack.removeLast() }, contentPadding = content, onRemoved = { msg, undo -> showToast(msg, undo) })
            Route.Search -> SearchScreen(viewModel { SearchViewModel(container.guestBrowse) }, onItem = ::open, onBack = { stack.removeLast() }, contentPadding = content, onLongPress = longPress, onSwipePlayNext = swipePlayNext)
            Route.Diagnostics -> DiagnosticsScreen(viewModel { DiagnosticsViewModel(container) }, onBack = { stack.removeLast() })
            is Route.Browse -> BrowseScreen(
                viewModel(key = route.ref.toString()) { BrowseViewModel(container.guestBrowse, route.ref, route.title) },
                onItem = ::open,
                onPlayAll = { songs, start -> container.playback.playAll(songs, start) },
                onBack = { stack.removeLast() },
                contentPadding = content,
                onLongPress = longPress,
                onSwipePlayNext = swipePlayNext,
            )
        }
        actionsFor?.let { song ->
            SongActionsSheet(
                song,
                onPlayNext = { container.playback.playNext(song); actionsFor = null; showToast("Playing next") },
                onAddToQueue = { container.playback.addToQueue(song); actionsFor = null; showToast("Added to queue") },
                onDismiss = { actionsFor = null },
            )
        }
        toast?.let { tst ->
            ToastBar(
                tst,
                onUndo = { tst.undo?.invoke(); toast = null },
                modifier = Modifier.align(Alignment.BottomCenter).padding(WindowInsets.navigationBars.asPaddingValues())
                    .padding(start = Space.s, end = Space.s, bottom = if (nowPlaying != null) Size.nowPlayingBar + Space.l else Space.s),
            )
        }
        if (stack.last() != Route.Player) nowPlaying?.let { np ->
            NowPlayingBar(
                np,
                onOpen = { if (stack.last() != Route.Player) stack.add(Route.Player) },
                onPrevious = container.playback::previous,
                onTogglePause = container.playback::togglePause,
                onNext = container.playback::next,
                modifier = Modifier.align(Alignment.BottomCenter).padding(WindowInsets.navigationBars.asPaddingValues()).padding(Space.s),
            )
        }
    }
}
