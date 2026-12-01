package app.celium.music.account

import app.celium.music.data.LibraryRepository
import app.celium.music.data.RemotePlaylist
import app.celium.music.data.SPOTIFY
import app.celium.music.data.SettingsStore
import app.celium.music.data.YTMUSIC
import app.celium.music.sources.spotify.SpotifyApi
import app.celium.music.sources.spotify.SpotifyAuth
import app.celium.music.sources.spotify.SpotifyConfig
import app.celium.music.sources.spotify.SpotifyError
import app.celium.music.sources.spotify.SpotifyTokens
import app.celium.music.sources.spotify.SpotifyTrackFull
import app.celium.music.sources.ytmusic.AccountClient
import app.celium.music.sources.ytmusic.AccountSignedOut
import app.celium.music.sources.ytmusic.FeedKind
import app.celium.music.sources.ytmusic.FeedShelf
import app.celium.music.sources.ytmusic.MusicItem
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/** What Settings shows for one account. */
data class AccountStatus(
    val connected: Boolean = false,
    val name: String? = null,
    val avatarUrl: String? = null,
    /** Non-null while a sync runs, e.g. "Matching songs 120 of 480". */
    val progress: String? = null,
    val lastSyncAt: Long = 0,
    /** Result of the last sync, e.g. "12 playlists · 340 liked songs". */
    val summary: String? = null,
    val error: String? = null,
)

data class AccountsState(val youtube: AccountStatus = AccountStatus(), val spotify: AccountStatus = AccountStatus())

/**
 * The platform side of signing in: Android shows a login page (YouTube) and the browser (Spotify);
 * desktop opens the browser and catches Spotify's reply on a local port.
 */
interface AuthBridge {
    /** False on desktop: there is no login page there, so YouTube sign-in happens on the phone. */
    val canSignInYouTube: Boolean
    /** Shows the YouTube Music login page; returns the music.youtube.com cookie, or null if cancelled. */
    suspend fun signInYouTube(): String?
    /** Clears login-page cookies after sign-out. */
    suspend fun clearYouTubeLogin()
    val spotifyRedirect: String
    /** Opens [url] in the browser and waits for the redirect to [spotifyRedirect]; returns the full redirect URL. */
    suspend fun authorize(url: String): String?
}

/**
 * Keeps your YouTube Music and Spotify libraries in Sona without links: playlists, liked songs
 * and taste (top artists, personal YouTube home). Read-only on Spotify. On YouTube, likes you
 * make in Sona are sent back. Playback never uses either account (SPEC §5).
 */
class AccountSync(
    private val settings: SettingsStore,
    private val library: LibraryRepository,
    private val secrets: SecretStore,
    private val youtube: AccountClient,
    private val spotifyHttp: HttpClient,
    /** Finds the YouTube Music song for a Spotify track (guest search). */
    private val match: suspend (title: String, artist: String, durationMs: Long?) -> MusicItem.Song?,
    private val scope: CoroutineScope,
    private val now: () -> Long,
    /** Called when synced data changed (Home rebuilds with the new taste). */
    private val onLibraryChanged: () -> Unit = {},
) {
    var auth: AuthBridge? = null

    private val _state = MutableStateFlow(AccountsState())
    val state: StateFlow<AccountsState> = _state
    private val ytLock = Mutex()
    private val spLock = Mutex()
    private var ytJob: Job? = null
    private var spJob: Job? = null

    /** Reads saved status at launch and sends likes made in Sona back to YouTube Music. */
    suspend fun load() {
        val yt = secrets.get(YT_COOKIE) != null
        val sp = secrets.get(SP_TOKENS) != null
        _state.value = AccountsState(
            youtube = AccountStatus(yt, text(YT_NAME), text(YT_AVATAR), lastSyncAt = text(YT_SYNCED)?.toLongOrNull() ?: 0, summary = text(YT_SUMMARY)),
            spotify = AccountStatus(sp, text(SP_NAME), lastSyncAt = text(SP_SYNCED)?.toLongOrNull() ?: 0, summary = text(SP_SUMMARY)),
        )
        library.onLikeChanged = { song, liked -> if (_state.value.youtube.connected) scope.launch { sendLike(song, liked) } }
    }

    private suspend fun text(key: String) = settings.get(key)?.takeIf { it.isNotBlank() }

    /** Quiet background sync on open, at most every [STALE_MS] per account. */
    fun syncIfStale() {
        val s = _state.value
        if (s.youtube.connected && now() - s.youtube.lastSyncAt > STALE_MS) syncYouTube()
        if (s.spotify.connected && now() - s.spotify.lastSyncAt > STALE_MS) syncSpotify()
    }

    // ---------------- YouTube Music ----------------

    suspend fun signInYouTube(): Boolean {
        val bridge = auth ?: return false
        val cookie = bridge.signInYouTube() ?: return false
        if (AccountClient.sapisidOf(cookie) == null) {
            setYt { it.copy(error = "Sign-in didn't finish. Log in until YouTube Music opens, then try again.") }
            return false
        }
        secrets.put(YT_COOKIE, cookie)
        return try {
            val info = youtube.accountInfo()
            settings.put(YT_NAME, info.name)
            info.avatarUrl?.let { settings.put(YT_AVATAR, it) }
            setYt { AccountStatus(connected = true, name = info.name, avatarUrl = info.avatarUrl) }
            syncYouTube()
            true
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            secrets.remove(YT_COOKIE)
            setYt { AccountStatus(error = "Couldn't read your YouTube Music account: ${e.message}") }
            false
        }
    }

    fun syncYouTube() {
        if (ytJob?.isActive == true) return
        ytJob = scope.launch { ytLock.withLock { runYouTubeSync() } }
    }

    private suspend fun runYouTubeSync() {
        setYt { it.copy(progress = "Reading your liked songs", error = null) }
        try {
            val liked = youtube.likedSongs()
            library.syncLikes(YTMUSIC, liked)
            setYt { it.copy(progress = "Reading your playlists") }
            val lists = youtube.libraryPlaylists()
            val gate = Semaphore(3)
            var done = 0
            val remote = coroutineScope {
                lists.map { p ->
                    async {
                        gate.withPermit {
                            val songs = youtube.playlistSongs(p.ref.browseId)
                            setYt { it.copy(progress = "Playlists ${++done} of ${lists.size}") }
                            RemotePlaylist(p.ref.browseId, p.title, null, songs)
                        }
                    }
                }.awaitAll()
            }
            library.syncPlaylists(YTMUSIC, remote)
            homeCache = null
            val summary = "${lists.size} playlists · ${liked.size} liked songs"
            val t = now()
            settings.put(YT_SYNCED, t.toString()); settings.put(YT_SUMMARY, summary)
            setYt { it.copy(progress = null, lastSyncAt = t, summary = summary) }
            onLibraryChanged()
        } catch (e: CancellationException) { throw e } catch (e: AccountSignedOut) {
            setYt { it.copy(progress = null, error = e.message) }
        } catch (e: Exception) {
            setYt { it.copy(progress = null, error = "YouTube Music sync failed: ${e.message}. Your saved library is unchanged.") }
        }
    }

    private var homeCache: Pair<Long, List<FeedShelf>>? = null

    /** Shelves from your personal YouTube Music home, refreshed at most every 6 h (F069). */
    suspend fun youtubeHomeShelves(): List<FeedShelf> {
        if (!_state.value.youtube.connected) return emptyList()
        homeCache?.takeIf { now() - it.first < STALE_MS }?.let { return it.second }
        val shelves = try { youtube.home().shelves } catch (e: CancellationException) { throw e } catch (e: Exception) {
            return homeCache?.second.orEmpty() // keep the last good shelves; Home still works as a guest
        }
        val out = shelves.filter { s -> s.items.size >= 4 && s.items.count { it is MusicItem.Song || it is MusicItem.Playlist || it is MusicItem.Album } >= 4 }
            .take(3).mapIndexed { i, s -> FeedShelf(FeedKind.YourYouTube, s.title.ifBlank { "Your YouTube Music" }, s.items.take(20), s.more, id = "yt_home_$i", subtitle = "From your YouTube Music") }
        homeCache = now() to out
        return out
    }

    private suspend fun sendLike(song: MusicItem.Song, liked: Boolean) {
        try { if (liked) youtube.like(song.videoId) else youtube.removeLike(song.videoId) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { setYt { it.copy(error = "Couldn't send that like to YouTube Music: ${e.message}. It's saved in Sona.") } }
    }

    suspend fun signOutYouTube() {
        ytJob?.cancel()
        secrets.remove(YT_COOKIE)
        listOf(YT_NAME, YT_AVATAR, YT_SYNCED, YT_SUMMARY).forEach { settings.put(it, "") }
        library.removeAccountData(YTMUSIC)
        auth?.clearYouTubeLogin()
        homeCache = null
        _state.update { it.copy(youtube = AccountStatus()) }
        onLibraryChanged()
    }

    // ---------------- Spotify ----------------

    suspend fun spotifyClientId(): String = settings.get(SP_CLIENT)?.trim()?.takeIf { it.isNotEmpty() } ?: SpotifyConfig.CLIENT_ID

    suspend fun setSpotifyClientId(id: String) = settings.put(SP_CLIENT, id.trim())

    suspend fun connectSpotify(): Boolean {
        val bridge = auth ?: return false
        val clientId = spotifyClientId()
        if (clientId.isBlank()) { setSp { it.copy(error = "Add your Spotify client ID first (from developer.spotify.com).") }; return false }
        val verifier = SpotifyAuth.verifier(secureRandomBytes(64))
        val state = SpotifyAuth.verifier(secureRandomBytes(16))
        val url = SpotifyAuth.authorizeUrl(clientId, bridge.spotifyRedirect, SpotifyAuth.challenge(verifier, ::sha256), state)
        setSp { it.copy(progress = "Waiting for Spotify login in your browser", error = null) }
        return try {
            val reply = bridge.authorize(url) ?: run { setSp { it.copy(progress = null) }; return false }
            val code = SpotifyAuth.codeFrom(reply, state)
            val tokens = SpotifyAuth.exchange(spotifyHttp, clientId, code, verifier, bridge.spotifyRedirect, now())
            saveTokens(tokens)
            val me = SpotifyApi(spotifyHttp, ::spotifyToken).me()
            settings.put(SP_NAME, me.name)
            setSp { AccountStatus(connected = true, name = me.name) }
            syncSpotify()
            true
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            secrets.remove(SP_TOKENS)
            setSp { AccountStatus(error = e.message ?: "Spotify connect failed. Try again.") }
            false
        }
    }

    fun syncSpotify() {
        if (spJob?.isActive == true) return
        spJob = scope.launch { spLock.withLock { runSpotifySync() } }
    }

    private suspend fun runSpotifySync() {
        setSp { it.copy(progress = "Reading your Spotify library", error = null) }
        try {
            val api = SpotifyApi(spotifyHttp, ::spotifyToken)
            val me = api.me()
            // Since Feb 2026 Spotify returns songs only for playlists you own.
            val playlists = api.myPlaylists().filter { it.ownerId == me.id }
            val liked = api.likedTracks(MAX_LIKED)
            val revs = library.remoteRevisions(SPOTIFY)
            val changed = playlists.filter { p -> p.snapshot == null || revs[p.id] != p.snapshot || p.id !in revs }
            val tracksById = changed.associate { it.id to api.playlistTracks(it.id) }
            // Taste: your Spotify top artists join your favourites, so Home's mixes follow them.
            val top = try { api.topArtists() } catch (e: SpotifyError) { emptyList() } // optional scope: a sync without it is still complete
            mergeFavourites(top)

            val all = (liked + tracksById.values.flatten()).distinctBy { it.id }
            val matched = matchAll(all)
            val songsFor = { list: List<SpotifyTrackFull> -> list.mapNotNull { matched[it.id] } }
            library.syncLikes(SPOTIFY, songsFor(liked))
            library.syncPlaylists(SPOTIFY, playlists.map { p ->
                RemotePlaylist(p.id, p.name, p.snapshot, tracksById[p.id]?.let(songsFor))
            })
            val found = all.count { matched[it.id] != null }
            val summary = "${playlists.size} playlists · ${songsFor(liked).size} liked songs" +
                if (all.isNotEmpty() && found < all.size) " · ${all.size - found} songs not on YouTube Music" else ""
            val t = now()
            settings.put(SP_SYNCED, t.toString()); settings.put(SP_SUMMARY, summary)
            setSp { it.copy(progress = null, lastSyncAt = t, summary = summary, name = me.name) }
            onLibraryChanged()
        } catch (e: CancellationException) { throw e } catch (e: SpotifyError) {
            setSp { it.copy(progress = null, error = e.message) }
        } catch (e: Exception) {
            setSp { it.copy(progress = null, error = "Spotify sync failed: ${e.message}. Your saved playlists are unchanged.") }
        }
    }

    /** Matches tracks on YouTube Music, 4 at a time, reusing saved matches (misses retried after 30 days). */
    private suspend fun matchAll(tracks: List<SpotifyTrackFull>): Map<String, MusicItem.Song> = coroutineScope {
        val gate = Semaphore(4)
        var done = 0
        tracks.map { t ->
            async {
                gate.withPermit {
                    val cached = library.mapping(SPOTIFY, t.id, MISS_RETRY_MS)
                    val song = if (cached != null) cached.getOrNull() else match(t.title, t.artist, t.durationMs).also { library.putMapping(SPOTIFY, t.id, it) }
                    done++
                    if (done % 10 == 0 || done == tracks.size) setSp { it.copy(progress = "Matching songs $done of ${tracks.size}") }
                    song?.let { t.id to it }
                }
            }
        }.awaitAll().filterNotNull().toMap()
    }

    private suspend fun mergeFavourites(top: List<String>) {
        if (top.isEmpty()) return
        val mine = settings.favouriteArtists()
        val merged = (mine + top.take(10)).distinctBy { it.lowercase() }.take(MAX_FAVOURITES)
        if (merged != mine) settings.setFavouriteArtists(merged)
    }

    private val tokenLock = Mutex()

    /** A valid access token, refreshed silently when it has expired (F101). */
    private suspend fun spotifyToken(): String = tokenLock.withLock {
        val saved = secrets.get(SP_TOKENS)?.split('\n') ?: throw SpotifyError("Spotify isn't connected.", reconnect = true)
        val tokens = SpotifyTokens(saved[0], saved[1], saved[2].toLong())
        if (now() < tokens.expiresAtMs) return tokens.access
        val fresh = SpotifyAuth.refresh(spotifyHttp, spotifyClientId(), tokens.refresh, now())
        saveTokens(fresh)
        fresh.access
    }

    private suspend fun saveTokens(t: SpotifyTokens) = secrets.put(SP_TOKENS, "${t.access}\n${t.refresh}\n${t.expiresAtMs}")

    suspend fun disconnectSpotify() {
        spJob?.cancel()
        secrets.remove(SP_TOKENS)
        listOf(SP_NAME, SP_SYNCED, SP_SUMMARY).forEach { settings.put(it, "") }
        library.removeAccountData(SPOTIFY)
        _state.update { it.copy(spotify = AccountStatus()) }
        onLibraryChanged()
    }

    private fun setYt(f: (AccountStatus) -> AccountStatus) = _state.update { it.copy(youtube = f(it.youtube)) }
    private fun setSp(f: (AccountStatus) -> AccountStatus) = _state.update { it.copy(spotify = f(it.spotify)) }

    private companion object {
        const val YT_COOKIE = "yt_cookie"
        const val SP_TOKENS = "spotify_tokens"
        const val YT_NAME = "yt_name"
        const val YT_AVATAR = "yt_avatar"
        const val YT_SYNCED = "yt_synced_at"
        const val YT_SUMMARY = "yt_summary"
        const val SP_NAME = "spotify_name"
        const val SP_SYNCED = "spotify_synced_at"
        const val SP_SUMMARY = "spotify_summary"
        const val SP_CLIENT = "spotify_client_id"
        const val STALE_MS = 6 * 3_600_000L
        const val MISS_RETRY_MS = 30 * 86_400_000L
        const val MAX_LIKED = 1_000
        const val MAX_FAVOURITES = 16
    }
}
