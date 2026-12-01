package app.celium.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.animation.togetherWith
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
import app.celium.music.ui.components.sonaBackground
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
    data object Welcome : Route
    data object Languages : Route
    data object EditLanguages : Route
    data object Artists : Route
    data object Player : Route
    data object Settings : Route
    data class Browse(val ref: BrowseRef, val title: String) : Route
    data class LocalPlaylist(val id: Long) : Route
    data class Songs(val list: app.celium.music.ui.home.SongList) : Route
    data object Stats : Route
    data object Lyrics : Route
}

/** What the shared ⋮ sheet is showing. */
private sealed interface Menu {
    data class Song(val song: MusicItem.Song, val extra: List<app.celium.music.ui.components.SheetAction> = emptyList(), val playlists: Boolean = false) : Menu
    data class Generic(val title: String, val actions: List<app.celium.music.ui.components.SheetAction>) : Menu
}

/** A dialog asking for a playlist name. [onName] receives the entered text. */
private data class Prompt(val title: String, val initial: String, val confirm: String, val onName: (String) -> Unit)

/** Root of the app, shared by Android and desktop. Opens on Home. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class) // BackHandler
@Composable
fun App(container: AppContainer, files: app.celium.music.data.FilePorter? = null) {
    val look by container.appearance.state.collectAsState()
    val np by container.playback.nowPlaying.collectAsState()
    val art = app.celium.music.ui.color.rememberArtColors(np?.song?.thumbnailUrl)
    CeliumTheme(appearance = look, artAccent = art?.let { app.celium.music.ui.components.glowFor(it.primary).mid }) { AppContent(container, files) }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.compose.animation.ExperimentalSharedTransitionApi::class) // BackHandler, bar morph
@Composable
private fun AppContent(container: AppContainer, files: app.celium.music.data.FilePorter?) {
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
    var menu by remember { mutableStateOf<Menu?>(null) }
    val likedSongs by library.liked.collectAsState(emptyList())
    var pairedPcName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(stack.size, tab) { pairedPcName = container.syncClient.paired()?.name }
    val downloadedIds by container.downloads.ids.collectAsState(emptySet())
    val downloadedSongs by container.downloads.downloads.collectAsState(emptyList())
    val downloadingNow by container.downloads.active.collectAsState()
    val downloadAll: (List<MusicItem.Song>) -> Unit = { songs ->
        container.downloads.enqueue(songs)
        showToast("Downloading ${songs.count { it.videoId !in downloadedIds }} songs. See Library > Downloads.")
    }
    val downloadError by container.downloads.lastError.collectAsState()
    LaunchedEffect(downloadError) { downloadError?.let { showToast(it); container.downloads.clearError() } }
    val scrobbleError by container.scrobbleError.collectAsState()
    LaunchedEffect(scrobbleError) { scrobbleError?.let { showToast(it); container.scrobbleError.value = null } }
    val likedIds = remember(likedSongs) { likedSongs.map { it.videoId }.toSet() }
    @Suppress("DEPRECATION") val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current

    val swipePlayNext: (MusicItem) -> Unit = { item ->
        if (item is MusicItem.Song) { container.playback.playNext(item); showToast("Playing next: ${displayTitle(item)}") }
    }
    val longPress: (MusicItem) -> Unit = { if (it is MusicItem.Song) menu = Menu.Song(it) }
    val moreWith: (MusicItem.Song, List<app.celium.music.ui.components.SheetAction>) -> Unit = { song, extra -> menu = Menu.Song(song, extra) }
    val addToPlaylist: (MusicItem.Song) -> Unit = { menu = Menu.Song(it, playlists = true) }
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
    var pickLangs by remember { mutableStateOf<List<MusicLanguage>>(emptyList()) }
    var pickArtists by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(Unit) {
        if (!container.settings.onboardingDone()) {
            startLangs = container.settings.languages(container.region)
            stacks.getValue(Tab.Home).add(Route.Welcome)
        }
    }

    val nowPlaying by container.playback.nowPlaying.collectAsStateWithLifecycle()
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    val route = stack.last()
    val fullScreen = route == Route.Player || route == Route.Lyrics || route == Route.Welcome || route == Route.Languages || route == Route.EditLanguages || route == Route.Artists
    val bottomPad = Size.tabBar + Space.m + (if (nowPlaying != null) Size.nowPlayingBar + Space.s else 0.dp)
    val content = PaddingValues(top = safe.calculateTopPadding() + Space.m, bottom = safe.calculateBottomPadding() + bottomPad)

    fun open(item: MusicItem) = when (item) {
        is MusicItem.Song -> container.playback.startRadio(item) // a single song starts a station
        is MusicItem.Album -> stack.add(Route.Browse(item.ref, item.title))
        is MusicItem.Playlist -> stack.add(Route.Browse(item.ref, item.title))
        is MusicItem.Artist -> stack.add(Route.Browse(item.ref, item.title))
        is MusicItem.Mood -> stack.add(Route.Browse(item.ref, item.title))
    }

    val backdrop = rememberLayerBackdrop()
    // Hide the tabs while scrolling down (focus on content + mini player), show on scroll up.
    var tabsVisible by remember { mutableStateOf(true) }
    /** Bumped when the current tab is tapped again: its page scrolls to the top. */
    var scrollToTop by remember { mutableStateOf(0) }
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
        Box(Modifier.fillMaxSize().sonaBackground().layerBackdrop(backdrop).nestedScroll(scrollWatcher)) {
        // Screen changes: pushed pages slide in from the right, going back reverses, the player rises from the bottom.
        val reduceMotion = app.celium.music.ui.theme.LocalVisualPrefs.current.reduceMotion
        androidx.compose.animation.AnimatedContent(
            targetState = Nav(route, stack.size, tab),
            transitionSpec = { navTransition(initialState, targetState, reduceMotion) },
            contentKey = { it.route },
        ) { nav -> val route = nav.route
        when (route) {
            Route.Welcome -> app.celium.music.ui.onboarding.WelcomeScreen { stack.removeLast(); stack.add(Route.Languages) }
            Route.EditLanguages -> LanguageScreen(startLangs ?: emptyList()) { codes ->
                uiScope.launch {
                    codes?.let { container.settings.setLanguages(it); container.homeFeed.invalidate(); container.homeFeed.refresh(); showToast("Languages saved. Home is refreshing.") }
                    stack.removeLast()
                }
            }
            Route.Languages -> LanguageScreen(startLangs ?: emptyList()) { codes ->
                uiScope.launch {
                    codes?.let { container.settings.setLanguages(it) }
                    container.homeFeed.invalidate()
                    container.homeFeed.refresh() // start building Home while artists are picked
                    pickLangs = container.settings.languages(container.region)
                    pickArtists = container.settings.favouriteArtists()
                    stack.removeLast()
                    stack.add(Route.Artists) // step 2: favourite artists
                }
            }
            Route.Artists -> ArtistScreen(
                languages = pickLangs,
                initial = pickArtists,
                lookup = { name ->
                    container.guestBrowse.search(name).shelves.flatMap { it.items }.filterIsInstance<MusicItem.Artist>()
                        .let { found -> found.firstOrNull { it.title.equals(name, ignoreCase = true) } ?: found.firstOrNull() }
                        ?.also { container.settings.artistIds.put(it.title, it.ref.browseId) }
                },
                related = { name -> container.languageMixes.related(name) },
                searchArtists = { q -> container.guestBrowse.search(q).shelves.flatMap { it.items }.filterIsInstance<MusicItem.Artist>() },
                onDone = { names ->
                    uiScope.launch {
                        container.settings.setFavouriteArtists(names)
                        container.settings.setOnboardingDone()
                        container.homeFeed.refresh() // rebuild with the new picks (artist pages are cached)
                        stack.removeLast()
                    }
                },
                onSkip = { uiScope.launch { container.settings.setOnboardingDone(); container.homeFeed.refresh(); stack.removeLast() } },
            )
            Route.Home -> HomeScreen(
                viewModel { HomeViewModel(container.homeFeed) }, onItem = ::open, contentPadding = content,
                onOpenSearch = { tab = Tab.Search },
                onOpenSettings = { stack.add(Route.Settings) },
                onLongPress = longPress,
                onPlayAll = { songs -> container.playback.playAll(songs, 0, app.celium.music.player.QueueOrigin.Album) },
                onOpenList = { stack.add(Route.Songs(it)) },
                onShuffleAll = shuffle,
                scrollToTop = scrollToTop,
                likedIds = likedIds,
                onToggleLike = { song -> uiScope.launch { library.setLiked(song, song.videoId !in likedIds) } },
                isOnline = container.isOnline,
            )
            Route.Search -> {
                val feedState by container.homeFeed.state.collectAsState()
                SearchScreen(
                    viewModel { SearchViewModel(container.guestBrowse, container.settings) }, onItem = ::open,
                    contentPadding = content, onLongPress = longPress,
                    browseTiles = feedState.shelves.firstOrNull { it.kind == app.celium.music.sources.ytmusic.FeedKind.Moods }?.items.orEmpty().take(16),
                    moodCover = container::moodCover,
                )
            }
            Route.Settings -> SettingsScreen(container, content, onBack = { stack.removeLast() }, onFeedChanged = { container.homeFeed.invalidate(); container.homeFeed.refresh() }, onToast = { showToast(it) },
                onEditArtists = { uiScope.launch { pickLangs = container.settings.languages(container.region); pickArtists = container.settings.favouriteArtists(); stack.add(Route.Artists) } },
                onOpenDiagnostics = if (container.isDebug) ({ stack.add(Route.Diagnostics) }) else null,
                onMenu = { title, actions -> menu = Menu.Generic(title, actions) },
                onPrompt = { title, initial, done -> prompt = Prompt(title, initial, "Save", done) },
                onExportBackup = files?.let { porter -> {
                    uiScope.launch {
                        try {
                            val text = container.backup.export()
                            val where = porter.save("Sona-backup-${app.celium.music.ui.library.civilDate(kotlin.time.Clock.System.now().toEpochMilliseconds() / 86_400_000L)}.json", text)
                            if (where != null) showToast("Backup saved: $where")
                        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { showToast("Couldn't save the backup. Check free storage and try again.") }
                    }
                } },
                onImportBackup = files?.let { porter -> {
                    uiScope.launch {
                        val text = try { porter.open() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { showToast("Couldn't read that file."); null } ?: return@launch
                        fun run(replace: Boolean) = uiScope.launch {
                            try {
                                val r = container.backup.import(text, replace)
                                container.homeFeed.refresh()
                                showToast("Restored ${r.liked} likes, ${r.playlists} playlists and ${r.plays} plays")
                            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: IllegalArgumentException) { showToast(e.message ?: "That file isn't a Sona backup.") }
                        }
                        menu = Menu.Generic("Restore backup", listOf(
                            app.celium.music.ui.components.SheetAction(app.celium.music.ui.components.Icon.Plus, "Merge with what's on this device") { run(false) },
                            app.celium.music.ui.components.SheetAction(app.celium.music.ui.components.Icon.Trash, "Replace everything on this device", destructive = true) { run(true) },
                        ))
                    }
                } },
                onEditLanguages = { uiScope.launch { startLangs = container.settings.languages(container.region); stack.add(Route.EditLanguages) } })
            is Route.Songs -> app.celium.music.ui.home.SongListScreen(
                route.list, content, onBack = { stack.removeLast() }, onPlay = play, onShuffle = shuffle, onMore = longPress, onSwipePlayNext = swipePlayNext,
                onDownloadAll = downloadAll,
            )
            Route.Library -> LibraryScreen(
                library, content, onPlay = play,
                onOpenSettings = { stack.add(Route.Settings) },
                onOpenPlaylist = { stack.add(Route.LocalPlaylist(it.id)) },
                onNewPlaylist = { newPlaylist() },
                onLongPress = longPress,
                onSwipePlayNext = swipePlayNext,
                onUnlike = { s -> uiScope.launch { library.setLiked(s, false) }; showToast("Removed from Liked") { uiScope.launch { library.setLiked(s, true) } } },
                onClearHistory = { uiScope.launch { library.clearHistory() }; showToast("History cleared") },
                onOpenStats = { stack.add(Route.Stats) },
                onImportSpotify = {
                    prompt = Prompt("Paste a Spotify playlist or album link", "", "Import") { link ->
                        showToast("Reading the Spotify playlist…")
                        uiScope.launch {
                            try {
                                val (name, found, total) = container.importSpotify(link)
                                showToast("Imported \"$name\" · found $found of $total songs on YouTube Music")
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: IllegalArgumentException) {
                                showToast(e.message ?: "That isn't a Spotify playlist link.")
                            } catch (e: IllegalStateException) {
                                showToast(e.message ?: "Couldn't import that playlist.")
                            } catch (e: Exception) {
                                showToast("Couldn't reach Spotify. Check your connection and try again.")
                            }
                        }
                    }
                },
                downloads = downloadedSongs,
                downloading = downloadingNow.values.toList(),
                onRemoveDownload = { s -> uiScope.launch { container.downloads.remove(s.videoId) }; showToast("Download deleted") },
                onImport = {
                    prompt = Prompt("Paste a YouTube Music or YouTube playlist link", "", "Import") { link ->
                        showToast("Importing…")
                        uiScope.launch {
                            try {
                                val (name, n) = container.importPlaylist(link)
                                showToast("Imported \"$name\" · $n songs")
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: IllegalArgumentException) {
                                showToast(e.message ?: "That isn't a playlist link.")
                            } catch (e: IllegalStateException) {
                                showToast(e.message ?: "No songs found in that playlist.")
                            } catch (e: Exception) {
                                showToast("Couldn't import. Check your connection and try again.")
                            }
                        }
                    }
                },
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
                onMore = moreWith,
                onMenu = { title, actions -> menu = Menu.Generic(title, actions) },
                onSwipePlayNext = swipePlayNext,
                onShuffle = shuffle,
                onDownloadAll = downloadAll,
            )
            Route.Player -> PlayerScreen(container.playback, library, onClose = { stack.removeLast() }, onOpenQueue = { stack.add(Route.Queue) },
                onAddToPlaylist = addToPlaylist,
                onMore = { song ->
                    // Handoff between this phone and the paired PC (Wi-Fi sync).
                    val handoff = if (container.syncHost != null || pairedPcName == null) emptyList() else listOf(
                        app.celium.music.ui.components.SheetAction(app.celium.music.ui.components.Icon.Send, "Continue on $pairedPcName") {
                            uiScope.launch {
                                val q = container.playback.queue
                                try {
                                    container.syncClient.sendHandoff(app.celium.music.sync.Handoff(q.entries.map { it.song }, q.index.coerceAtLeast(0), container.audioPlayer.state.value.positionMs))
                                    // The PC takes over: pause here if this phone was playing.
                                    if (container.audioPlayer.state.value.status == app.celium.music.player.PlaybackStatus.Playing) container.playback.togglePause()
                                    showToast("Playing on $pairedPcName")
                                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { showToast("Couldn't reach $pairedPcName. Is Sona open there?") }
                            }
                        },
                        app.celium.music.ui.components.SheetAction(app.celium.music.ui.components.Icon.Down, "Bring from $pairedPcName") {
                            uiScope.launch {
                                try {
                                    val h = container.syncClient.fetchHandoff()
                                    if (h == null) showToast("Nothing is playing on $pairedPcName")
                                    else { container.playback.playAll(h.songs, h.index); kotlinx.coroutines.delay(2_500); container.playback.seekTo(h.positionMs) }
                                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { showToast("Couldn't reach $pairedPcName. Is Sona open there?") }
                            }
                        },
                    )
                    menu = Menu.Song(song, extra = handoff)
                },
                onOpenArtist = { song -> song.artists.firstOrNull { it.id != null }?.let { a -> stack.add(Route.Browse(BrowseRef(a.id!!), a.name)) } },
                lyrics = { song, pos -> app.celium.music.ui.player.LyricsCard(container.lyrics, song, pos, container.playback::seekTo, onFullScreen = { stack.add(Route.Lyrics) }) })
            Route.Lyrics -> app.celium.music.ui.player.LyricsScreen(container.lyrics, container.playback, onClose = { stack.removeLast() })
            Route.Queue -> {
                val cur = nowPlaying?.song
                val liked by (cur?.let { library.isLiked(it.videoId) } ?: kotlinx.coroutines.flow.flowOf(false)).collectAsState(false)
                QueueScreen(
                    container.playback, onBack = { stack.removeLast() }, contentPadding = content, liked = liked,
                    onToggleLike = { s -> uiScope.launch { library.setLiked(s, !liked) }; showToast(if (liked) "Removed from Liked" else "Added to Liked") },
                    onAddToPlaylist = addToPlaylist, onMore = moreWith, onRemoved = { msg, undo -> showToast(msg, undo) },
                )
            }
            Route.Stats -> app.celium.music.ui.library.StatsScreen(library, content, onBack = { stack.removeLast() }, onPlay = play)
            Route.Diagnostics -> DiagnosticsScreen(viewModel { DiagnosticsViewModel(container) }, onBack = { stack.removeLast() })
            is Route.Browse -> BrowseScreen(
                viewModel(key = route.ref.toString()) { BrowseViewModel(container.guestBrowse, route.ref, route.title) }, route.ref,
                onItem = ::open, onPlayAll = play, onBack = { stack.removeLast() },
                contentPadding = content, onLongPress = longPress, onSwipePlayNext = swipePlayNext,
                onShuffle = shuffle, onOpenList = { stack.add(Route.Songs(it)) },
                onDownloadAll = downloadAll,
            )
        }
        }
        }

        // Fade under the status bar so scrolled content doesn't collide with the clock and icons.
        if (!fullScreen && route !is Route.Browse) Box(
            Modifier.fillMaxWidth().height(safe.calculateTopPadding() + Space.s)
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(CeliumColors.Background, CeliumColors.Background.copy(alpha = 0.85f), CeliumColors.Background.copy(alpha = 0f)))),
        )
        if (!fullScreen) CompositionLocalProvider(LocalBackdrop provides backdrop) { Column(
            Modifier.align(Alignment.BottomCenter).padding(WindowInsets.navigationBars.asPaddingValues()),
        ) {
            toast?.let { tst -> ToastBar(tst, onUndo = { tst.undo?.invoke(); toast = null }, modifier = Modifier.padding(horizontal = Space.s, vertical = Space.xs)) }
            // Scrolling down folds the tab bar into one circle and slides the mini player beside it
            // (one row); scrolling up or tapping the circle opens both again.
            val merged = !tabsVisible && nowPlaying != null
            val npLiked by (nowPlaying?.song?.let { library.isLiked(it.videoId) } ?: kotlinx.coroutines.flow.flowOf(false)).collectAsState(false)
            val selectTab: (Tab) -> Unit = { t ->
                tabsVisible = true
                if (t == tab) { stacks.getValue(t).let { st -> while (st.size > 1) st.removeLast() }; scrollToTop++ } else tab = t
            }
            // Shared-element morph: the active tab's lime dot flies into the folded circle and the
            // mini player stretches between its two places (springs; plain fade with Reduce motion).
            val still = app.celium.music.ui.theme.LocalVisualPrefs.current.reduceMotion
            androidx.compose.animation.SharedTransitionLayout {
                val shared = this
                androidx.compose.animation.AnimatedContent(
                    targetState = merged,
                    transitionSpec = {
                        androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(if (still) 150 else 260, delayMillis = if (still) 0 else 60))
                            .togetherWith(androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)))
                            .using(androidx.compose.animation.SizeTransform(clip = false))
                    },
                ) { isMerged ->
                    val springy = androidx.compose.animation.BoundsTransform { _, _ -> androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 360f) }
                    val dot = if (still) Modifier else with(shared) { Modifier.sharedElement(rememberSharedContentState("tab-dot"), this@AnimatedContent, boundsTransform = springy) }
                    val mini = if (still) Modifier else with(shared) { Modifier.sharedBounds(rememberSharedContentState("mini-player"), this@AnimatedContent, boundsTransform = springy, resizeMode = androidx.compose.animation.SharedTransitionScope.ResizeMode.RemeasureToBounds) }
                    val np = nowPlaying
                    if (isMerged && np != null) {
                        androidx.compose.foundation.layout.Row(
                            Modifier.padding(horizontal = Space.s, vertical = Space.s),
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.s),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            app.celium.music.ui.components.CompactTab(tab, onExpand = { tabsVisible = true }, dot = dot)
                            NowPlayingBar(
                                np, npLiked, modifier = mini.weight(1f), compact = true,
                                onOpen = { stack.add(Route.Player) },
                                onToggleLike = { uiScope.launch { library.setLiked(np.song, !npLiked) } },
                                onTogglePause = container.playback::togglePause,
                                onNext = container.playback::next,
                            )
                        }
                    } else Column {
                        if (np != null) NowPlayingBar(
                            np, npLiked, modifier = mini,
                            onOpen = { stack.add(Route.Player) },
                            onToggleLike = { uiScope.launch { library.setLiked(np.song, !npLiked) } },
                            onTogglePause = container.playback::togglePause,
                            onNext = container.playback::next,
                        )
                        TabBar(tab, onSelect = selectTab, activeDot = dot)
                    }
                }
            }
        } }

        when (val m = menu) {
            is Menu.Song -> {
                val song = m.song
                val liked by library.isLiked(song.videoId).collectAsState(false)
                val playlists by library.playlists.collectAsState(emptyList())
                val close = { menu = null }
                SongActionsSheet(
                    song, liked, playlists,
                    onPlayNext = { container.playback.playNext(song); close(); showToast("Playing next") },
                    onAddToQueue = { container.playback.addToQueue(song); close(); showToast("Added to queue") },
                    onToggleLike = { uiScope.launch { library.setLiked(song, !liked) }; close(); showToast(if (liked) "Removed from Liked" else "Added to Liked") },
                    onAddToPlaylist = { id -> uiScope.launch { library.addToPlaylist(id, song) }; close(); showToast("Added to ${playlists.firstOrNull { it.id == id }?.title ?: "playlist"}") },
                    onNewPlaylist = { close(); newPlaylist(thenAdd = song) },
                    onDismiss = close,
                    onStartRadio = { close(); container.playback.playAll(listOf(song), 0); showToast("Starting radio from ${displayTitle(song)}") },
                    onOpenArtist = song.artists.firstOrNull { it.id != null }?.let { a -> { close(); stack.add(Route.Browse(BrowseRef(a.id!!), a.name)) } },
                    onOpenAlbum = song.album?.let { al -> { close(); stack.add(Route.Browse(al, song.albumTitle ?: "Album")) } },
                    extra = m.extra.map { x -> x.copy(onClick = { close(); x.onClick() }) },
                    startOnPlaylists = m.playlists,
                    downloaded = song.videoId in downloadedIds,
                    onDownload = {
                        close()
                        if (song.videoId in downloadedIds) { uiScope.launch { container.downloads.remove(song.videoId) }; showToast("Download removed") }
                        else { container.downloads.enqueue(listOf(song)); showToast("Downloading ${displayTitle(song)}") }
                    },
                    onShare = { clipboard.setText(androidx.compose.ui.text.AnnotatedString("https://song.link/y/${song.videoId}")); close(); showToast("Link copied: song.link opens it in any music app") },
                    onNotInterested = { whole -> close(); uiScope.launch { container.notInterested(song, whole) }; showToast(if (whole) "You won't get suggestions from ${song.artists.firstOrNull()?.name}" else "Got it. We won't suggest this song.") },
                )
            }
            is Menu.Generic -> app.celium.music.ui.components.ActionSheet(
                onDismiss = { menu = null },
                header = { androidx.compose.foundation.text.BasicText(m.title, style = app.celium.music.ui.theme.CeliumType.Title) },
                actions = m.actions.map { x -> x.copy(onClick = { menu = null; x.onClick() }) },
            )
            null -> Unit
        }
        prompt?.let { p -> TextPrompt(p.title, p.initial, p.confirm, onConfirm = { p.onName(it); prompt = null }, onDismiss = { prompt = null }) }
    }
}

/** What's on screen, for picking the transition direction. */
private data class Nav(val route: Route, val depth: Int, val tab: Tab)

private fun navTransition(from: Nav, to: Nav, still: Boolean): androidx.compose.animation.ContentTransform {
    fun fade() = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160))
    if (still || from.tab != to.tab) return fade()
    val spring = androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.9f, stiffness = 420f)
    return when {
        to.route == Route.Player || to.route == Route.Lyrics -> androidx.compose.animation.slideInVertically(spring) { it } togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200))
        from.route == Route.Player || from.route == Route.Lyrics -> androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)) togetherWith androidx.compose.animation.slideOutVertically(spring) { it }
        to.depth > from.depth -> (androidx.compose.animation.slideInHorizontally(spring) { it / 3 } + androidx.compose.animation.fadeIn()) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150))
        to.depth < from.depth -> androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)) togetherWith (androidx.compose.animation.slideOutHorizontally(spring) { it / 3 } + androidx.compose.animation.fadeOut())
        else -> fade()
    }
}

private fun rootOf(tab: Tab): Route = when (tab) {
    Tab.Home -> Route.Home
    Tab.Search -> Route.Search
    Tab.Library -> Route.Library
}
