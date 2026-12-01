package app.celium.music

import app.celium.music.data.LibraryRepository
import app.celium.music.data.QueueStore
import app.celium.music.data.SettingsStore
import app.celium.music.data.SqlGuestSessionStore
import app.celium.music.sources.ytmusic.LanguageMixes
import app.celium.music.db.CeliumDatabase
import app.celium.music.player.AudioPlayer
import app.celium.music.player.PlaybackController
import app.celium.music.sources.ytmusic.DefaultFeed
import app.celium.music.sources.ytmusic.GuestBrowse
import io.ktor.client.HttpClient
import app.celium.music.sources.ytmusic.StreamResolver
import app.celium.music.sources.ytmusic.GuestSessionManager
import app.celium.music.sources.ytmusic.NetworkLog
import app.celium.music.sources.ytmusic.NetworkLogEntry
import app.celium.music.sources.ytmusic.VisitorData
import app.celium.music.sources.ytmusic.createGuestHttpClient
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Clock

/**
 * Wires the app together (manual constructor injection). Platforms pass in what differs:
 * the database, the HTTP engine and the IO dispatcher.
 */
class AppContainer(
    val database: CeliumDatabase,
    httpEngine: HttpClientEngine,
    io: CoroutineDispatcher,
    val audioPlayer: AudioPlayer,
    /** Debug builds show the Diagnostics screen. */
    val isDebug: Boolean,
    /** True on mobile data (or any metered network); picks the mobile quality setting. */
    private val isMetered: () -> Boolean = { false },
    /** False when the device has no network (F039). */
    val isOnline: () -> Boolean = { true },
    val appVersion: String = "dev",
    /** Device region, used unless the user picks one in Settings. */
    private val deviceRegion: String = "US",
    debugNetworkLog: ((NetworkLogEntry) -> Unit)? = null,
    /** Folder for offline downloads (app-private storage). */
    downloadsDir: String = "downloads",
    /** Encrypted credential storage (YouTube cookie, Spotify tokens). */
    secrets: app.celium.music.account.SecretStore = app.celium.music.account.MemorySecretStore(),
) {
    val scope = CoroutineScope(SupervisorJob() + io)
    val networkLog = NetworkLog(onEntry = debugNetworkLog)

    /** Playback lane. Has no cookie store and refuses credentials (SPEC §5). */
    val guestHttp = createGuestHttpClient(httpEngine, networkLog)

    val guestSessionStore = SqlGuestSessionStore(database, io)
    val guestSessions = GuestSessionManager(
        store = guestSessionStore,
        fetchVisitorData = { VisitorData.fetch(guestHttp) },
        now = { Clock.System.now().toEpochMilliseconds() },
    )

    val streamResolver = StreamResolver(
        http = guestHttp,
        sessions = guestSessions,
        now = { Clock.System.now().toEpochMilliseconds() },
        maxKbps = { settings.quality(isMetered()).maxKbps },
    )

    /** Guest browse/search (no account) for the feed, search and album/playlist pages. */
    val guestBrowse = GuestBrowse(guestHttp, guestSessions, gl = { region })

    /** Region for charts: Settings > Region, else the device's (F033). */
    var region: String = deviceRegion

    suspend fun applyRegion() {
        region = settings.regionOverride()?.takeIf { it.isNotBlank() } ?: deviceRegion
    }

    val settings = SettingsStore(database, io)

    /** Look and feel choices (Settings > Appearance). */
    val appearance = app.celium.music.data.AppearanceStore(settings, scope)

    /** Artist-page based mixes; caches artist pages for the session (feed + onboarding share it). */
    val languageMixes = LanguageMixes(
        browse = { ref -> guestBrowse.browse(ref) },
        search = { q -> guestBrowse.search(q) },
        ids = settings.artistIds,
        daySeed = { (Clock.System.now().toEpochMilliseconds() / 86_400_000L).toInt() },
    )

    val defaultFeed = DefaultFeed(
        browse = { ref -> guestBrowse.browse(ref) },
        mixes = languageMixes,
        languages = { settings.languages(region) },
        favouriteArtists = { settings.favouriteArtists() },
    )

    val playback = PlaybackController(
        // Downloaded songs play from the file (works offline); everything else streams as a guest.
        resolve = { id -> downloads.localStream(id)?.let { app.celium.music.sources.ytmusic.ResolveResult.Success(it, emptyList()) } ?: streamResolver.resolve(id) },
        radio = { id -> guestBrowse.radio(id) },
        fallback = { defaultFeed.lastSongs },
        player = audioPlayer,
        scope = scope,
        now = { Clock.System.now().toEpochMilliseconds() },
    )

    val queueStore = QueueStore(database, settings, io)

    /** Synced lyrics from LRCLIB (plain client, no YouTube headers or cookies). */
    val lyrics by lazy {
        app.celium.music.sources.lyrics.LyricsRepository(app.celium.music.sources.lyrics.LrcLib(imageHttp)) { videoId ->
            guestBrowse.lyrics(videoId)?.let { (text, credit) ->
                app.celium.music.sources.lyrics.Lyrics.Plain(text, listOfNotNull("YouTube Music", credit?.removePrefix("Source: ")).joinToString(" · "))
            }
        }
    }

    /** Offline downloads (F102): guest lane only, stored in [downloadsDir]. */
    val downloads by lazy {
        app.celium.music.data.DownloadRepository(database, io, downloadsDir, guestHttp, { id -> streamResolver.resolve(id) }, scope) { Clock.System.now().toEpochMilliseconds() }
    }

    /** Last scrobble failure, shown once as a toast. */
    val scrobbleError = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** Optional ListenBrainz scrobbling with the user's own token. */
    val listenBrainz by lazy { app.celium.music.data.ListenBrainz(imageHttp) { settings.listenBrainzToken() } }

    /** Set on desktop: this PC accepts phones over Wi-Fi (pairing code, sync, handoff). */
    var syncHost: app.celium.music.sync.SyncHost? = null

    /** Phone side of Wi-Fi sync with a paired PC. */
    val syncClient by lazy { app.celium.music.sync.SyncClient(imageHttp, settings, backup, "Sona phone") }

    /** Backup / restore of library and settings to a JSON file. */
    val backup by lazy { app.celium.music.data.BackupManager(library, settings) { Clock.System.now().toEpochMilliseconds() } }

    /** Likes, local playlists and play history (no account needed). */
    val library = LibraryRepository(database, io) { Clock.System.now().toEpochMilliseconds() }

    /** Plain client for album art (image CDNs need no YouTube headers and get no cookies). */
    val imageHttp = HttpClient(httpEngine)

    /** Home feed: built once in the background, ranked on the device, saved for instant start. */
    /** Account lane (SPEC §5): library, playlists, likes. Never used for playback. */
    val accountClient = app.celium.music.sources.ytmusic.AccountClient(
        engine = httpEngine,
        cookie = { secrets.get("yt_cookie") },
        sha1Hex = { app.celium.music.account.sha1Hex(it) },
        nowSeconds = { Clock.System.now().epochSeconds },
        networkLog = networkLog,
        gl = { region },
    )

    /** YouTube Music and Spotify account sync (playlists, likes, taste) without links. */
    val accounts: app.celium.music.account.AccountSync by lazy {
        app.celium.music.account.AccountSync(
            settings = settings, library = library, secrets = secrets, youtube = accountClient, spotifyHttp = imageHttp,
            match = { title, artist, ms -> matchOnYouTubeMusic(title, artist, ms) },
            scope = scope, now = { Clock.System.now().toEpochMilliseconds() },
            onLibraryChanged = { homeFeed.refreshAfterListening() },
        )
    }

    val homeFeed by lazy {
        app.celium.music.feed.HomeFeed(
            accountShelves = { accounts.youtubeHomeShelves() },
            defaultFeed = defaultFeed,
            mixes = languageMixes,
            settings = settings,
            library = library,
            radio = { id -> guestBrowse.radio(id) },
            scope = scope,
            now = { Clock.System.now().toEpochMilliseconds() },
        )
    }

    /** Taste profile for autoplay ranking, refreshed at most every few minutes. */
    private var profileCache: Pair<Long, app.celium.music.recommend.FeedRanker.Profile>? = null

    private suspend fun profile(): app.celium.music.recommend.FeedRanker.Profile {
        val now = Clock.System.now().toEpochMilliseconds()
        profileCache?.takeIf { now - it.first < 5 * 60_000 }?.let { return it.second }
        val p = app.celium.music.recommend.FeedRanker.Profile.build(
            library.playsSince(now - 400L * 86_400_000L), library.liked.first(), settings.favouriteArtists(), now, settings.notInterested(),
        )
        profileCache = now to p
        return p
    }

    /**
     * Imports a YouTube or YouTube Music playlist from its link (no account: guest browse) into a
     * new local playlist. Returns the playlist name and song count.
     */
    suspend fun importPlaylist(link: String): Pair<String, Int> {
        val id = playlistIdFrom(link) ?: throw IllegalArgumentException("That doesn't look like a playlist link. Copy the link from Share on a YouTube Music or YouTube playlist.")
        val page = guestBrowse.browseAll(app.celium.music.sources.ytmusic.BrowseRef(if (id.startsWith("VL")) id else "VL$id"))
        val songs = page.shelves.flatMap { it.items }.filterIsInstance<app.celium.music.sources.ytmusic.MusicItem.Song>().distinctBy { it.videoId }
        if (songs.isEmpty()) throw IllegalStateException("No songs found. The playlist may be private or empty.")
        val name = page.title?.takeIf { it.isNotBlank() } ?: "Imported playlist"
        val pl = library.createPlaylist(name)
        library.setTracks(pl, songs)
        return name to songs.size
    }

    /**
     * Imports a public Spotify playlist or album (metadata from Spotify's embed page, no login) by
     * finding each track on YouTube Music as a guest. Returns the name, matched and total counts.
     */
    suspend fun importSpotify(link: String, onProgress: (Int, Int) -> Unit = { _, _ -> }): Triple<String, Int, Int> {
        val (kind, id) = app.celium.music.sources.spotify.SpotifyImport.parseLink(link)
            ?: throw IllegalArgumentException("That doesn't look like a Spotify playlist or album link.")
        val list = app.celium.music.sources.spotify.SpotifyImport.fetch(imageHttp, kind, id)
        val matched = mutableListOf<app.celium.music.sources.ytmusic.MusicItem.Song>()
        list.tracks.forEachIndexed { i, t ->
            matchOnYouTubeMusic(t.title, t.artist, t.durationMs)?.let { matched += it }
            onProgress(i + 1, list.tracks.size)
        }
        if (matched.isEmpty()) throw IllegalStateException("None of those songs were found on YouTube Music.")
        val pl = library.createPlaylist(list.name)
        library.setTracks(pl, matched.distinctBy { it.videoId })
        return Triple(list.name, matched.size, list.tracks.size)
    }

    /** Best YouTube Music song for a title + artist: same lead artist and a close duration win. */
    private suspend fun matchOnYouTubeMusic(title: String, artist: String, durationMs: Long?): app.celium.music.sources.ytmusic.MusicItem.Song? {
        val songs = try { guestBrowse.search("$title $artist").shelves.flatMap { it.items }.filterIsInstance<app.celium.music.sources.ytmusic.MusicItem.Song>() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { return null }
        val lead = artist.substringBefore(',').trim().lowercase()
        return songs.take(8).maxByOrNull { s ->
            var score = 0
            if (s.artists.any { it.name.lowercase() == lead }) score += 4
            if (s.title.lowercase().contains(title.lowercase().substringBefore(" (").substringBefore(" -"))) score += 3
            if (!s.isVideo) score += 1
            val d = s.durationSec?.times(1000L); if (d != null && durationMs != null && kotlin.math.abs(d - durationMs) < 5_000) score += 2
            score
        }?.takeIf { s -> s.artists.any { it.name.lowercase() == lead } || s.title.lowercase().contains(title.lowercase().take(12)) }
    }

    /**
     * The audio-track (ATV) version of a music video: same lead artist, title that matches once
     * "(Official Video)" and the like are removed, not a video, length within 20 s.
     */
    private suspend fun audioTrackFor(song: app.celium.music.sources.ytmusic.MusicItem.Song): String? {
        val title = app.celium.music.sources.ytmusic.TitleCleaner.clean(song.title).lowercase()
        val lead = song.artists.firstOrNull()?.name?.lowercase() ?: return null
        val results = guestBrowse.search("$title $lead").shelves.flatMap { it.items }.filterIsInstance<app.celium.music.sources.ytmusic.MusicItem.Song>()
        return results.firstOrNull { r ->
            !r.isVideo && r.videoId != song.videoId &&
                r.artists.any { it.name.lowercase() == lead } &&
                app.celium.music.sources.ytmusic.TitleCleaner.clean(r.title).lowercase().let { it == title || it.startsWith(title) || title.startsWith(it) } &&
                (song.durationSec?.let { a -> r.durationSec?.let { b -> kotlin.math.abs(a - b) <= 20 } } ?: true)
        }?.videoId
    }

    private val moodCovers = mutableMapOf<String, String?>()

    /** Cover for a genre/mood tile: the art of the first playlist in that genre (cached for the session). */
    suspend fun moodCover(mood: app.celium.music.sources.ytmusic.MusicItem.Mood): String? {
        if (mood.key in moodCovers) return moodCovers[mood.key]
        val url = try {
            guestBrowse.browse(mood.ref).shelves.flatMap { it.items }.firstNotNullOfOrNull { it.thumbnailUrl }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
        if (url != null) moodCovers[mood.key] = url
        return url
    }

    /**
     * "Not interested" (F086): never recommend this song (or this artist) again. Drops it from
     * upcoming suggestions and refreshes Home.
     */
    suspend fun notInterested(song: app.celium.music.sources.ytmusic.MusicItem.Song, wholeArtist: Boolean) {
        val artist = song.artists.firstOrNull()?.name
        settings.addNotInterested(if (wholeArtist && artist != null) "artist:${artist.lowercase()}" else "song:${song.videoId}")
        profileCache = null
        playback.dropSuggestions { s -> s.videoId == song.videoId || (wholeArtist && s.artists.any { it.name.equals(artist, true) }) }
        homeFeed.refreshAfterListening()
    }

    /** The app came back to the foreground: refresh Home if it's a few minutes old. */
    fun onResume() { homeFeed.refreshIfStale(); syncQuietly(); accounts.syncIfStale() }

    /** Phone: when paired with a PC, merge libraries in the background (no message if the PC is away). */
    fun syncQuietly() {
        if (syncHost != null) return
        scope.launch {
            if (syncClient.paired() == null) return@launch
            try { kotlinx.coroutines.withTimeout(8_000) { syncClient.syncNow() } }
            catch (e: kotlinx.coroutines.CancellationException) { if (e is kotlinx.coroutines.TimeoutCancellationException) Unit else throw e }
            catch (e: Exception) { Unit } // PC not on this Wi-Fi right now: try again next time the app opens
        }
    }

    /** Work started once at launch, in the background so the first frame isn't delayed. */
    fun onAppStart(onError: (Throwable) -> Unit) {
        scope.launch {
            runCatching { guestSessions.current() }.onFailure(onError)
        }
        // Restore the last queue (shown paused), then keep the saved copy up to date (F026).
        scope.launch {
            applyRegion()
            accounts.load()
            accounts.syncIfStale()
            // Start building Home before the first screen is drawn, so the feed is often ready on arrival.
            if (settings.onboardingDone() && homeFeed.state.value.shelves.isEmpty()) homeFeed.refreshAfterListening()
            appearance.load()
            homeFeed.startAutoRefresh()
            syncQuietly()
            playback.autoplay = settings.autoplay()
            playback.findAudioVersion = { song -> audioTrackFor(song) }
            playback.rankAutoplay = { _, candidates -> app.celium.music.recommend.FeedRanker.rankRadio(candidates, profile()) }
            playback.normalize = settings.normalize()
            audioPlayer.setSpeed(settings.speed())
            audioPlayer.setSkipSilence(settings.skipSilence())
            audioPlayer.setEqualizer(settings.equalizer())
            playback.fadeMs = settings.fadeMs()
            audioPlayer.setBassBoost(settings.bassBoost())
            runCatching { queueStore.load() }.getOrNull()?.let { playback.restore(it.queue, it.positionMs) }
            playback.onPersist = { q, pos -> scope.launch { runCatching { queueStore.save(q, pos) } } }
            playback.onClear = { scope.launch { runCatching { queueStore.clear() } } }
            var finished = 0
            playback.onPlayFinished = { song, startedAt, ms, completed, reason ->
                if (ms > 0) scope.launch {
                    runCatching { library.recordPlay(song, startedAt, ms, completed, reason) }
                    if (listenBrainz.counts(ms, song.durationSec, completed)) {
                        val err = try { listenBrainz.submit(song, startedAt) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { "Couldn't reach ListenBrainz; this listen wasn't sent." }
                        err?.let { scrobbleError.value = it }
                    }
                    // Every few songs, refresh Home quietly so it follows what you listen to.
                    if (completed) { finished++; profileCache = null; homeFeed.refreshIfStale() }
                }
            }
        }
    }
}

/** Playlist id from a YouTube / YouTube Music link (`list=…`) or a bare id. */
fun playlistIdFrom(link: String): String? {
    val t = link.trim()
    Regex("""[?&]list=([A-Za-z0-9_-]+)""").find(t)?.let { return it.groupValues[1] }
    return t.takeIf { Regex("""^(VL)?(PL|OLAK5uy_|RDCLAK5uy|LM|UU)[A-Za-z0-9_-]+$""").matches(it) }
}
