package app.celium.music.player

import app.celium.music.sources.ytmusic.DefaultFeed
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.sources.ytmusic.RadioParser
import app.celium.music.sources.ytmusic.ResolveResult
import app.celium.music.sources.ytmusic.ResolvedStream
import app.celium.music.sources.ytmusic.TitleCleaner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** [endsAtMs] null with [endOfSong] = stop when the current song ends. */
data class SleepTimer(val endsAtMs: Long?, val endOfSong: Boolean)

/** What the now-playing bar and player screen show. */
data class NowPlaying(
    val song: MusicItem.Song,
    val resolving: Boolean,
    val player: PlayerState,
    val error: String? = null,
    val queue: PlayQueue,
    /** Restored after a restart and not started yet: show it paused at the saved position. */
    val restored: Boolean = false,
    val restoredPositionMs: Long = 0,
)

private data class Session(
    val queue: PlayQueue = PlayQueue(),
    val resolving: Boolean = false,
    val error: String? = null,
    /** Restored from a previous run and not started yet. */
    val restored: Boolean = false,
)

/**
 * Owns the queue and drives the platform player (F019–F022):
 * resolves each song as a guest (cached, F014), looks up the next one early (F015), moves on when a
 * song ends or can't play (F013), and keeps playing radio when the queue runs out (F021).
 */
class PlaybackController(
    private val resolve: suspend (String) -> ResolveResult,
    private val radio: suspend (String) -> List<MusicItem.Song>,
    /** Songs to continue with when a radio has no official music (e.g. the feed's mixes). */
    private val fallback: suspend () -> List<MusicItem.Song> = { emptyList() },
    private val player: AudioPlayer,
    private val scope: CoroutineScope,
    now: () -> Long,
    /** Pause before skipping a song that can't play, so the message can be read. */
    private val skipDelayMs: Long = 2_500,
) : PlayerListener {
    private val session = MutableStateFlow(Session())
    private val cache = StreamCache(now)
    private var playJob: Job? = null
    /** Position to seek to when a restored song is first played (F026). */
    private var pendingSeekMs: Long = 0
    /** Called when the queue changes or every few seconds while playing, so it can be saved (F026). */
    var onPersist: ((PlayQueue, Long) -> Unit)? = null
    private var radioJob: Job? = null

    /** Finds the official audio-track id for a music video (set by the app; null = play as is). */
    var findAudioVersion: (suspend (MusicItem.Song) -> String?)? = null
    private val audioVersions = mutableMapOf<String, String>()

    private suspend fun audioVersionOf(song: MusicItem.Song): String {
        audioVersions[song.videoId]?.let { return it }
        val found = try { findAudioVersion?.invoke(song) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
        return (found ?: song.videoId).also { audioVersions[song.videoId] = it }
    }

    /** Re-orders autoplay candidates for the listener (set by the app; null = radio order). */
    var rankAutoplay: (suspend (seed: MusicItem.Song, candidates: List<MusicItem.Song>) -> List<MusicItem.Song>)? = null
    var autoplay: Boolean = true
    /** Even out loudness between songs using YouTube's loudnessDb (F025). */
    var normalize: Boolean = true

    /**
     * Fade between songs (ms, 0 = off): the end of a song fades out and the next fades in, so
     * transitions are soft. Not an overlap (that would need a second player).
     */
    var fadeMs: Long = 0
        set(v) { field = v; if (v <= 0 && _sleep.value == null) player.setVolume(1f) }

    init {
        player.setListener(this)
        // Song-transition fades follow the play position.
        scope.launch {
            var last = 1f
            player.state.collect { p ->
                val f = fadeMs
                if (f <= 0 || _sleep.value != null || p.status != PlaybackStatus.Playing || p.durationMs <= 0) return@collect
                val out = (p.durationMs - p.positionMs).let { if (it < f) it.toFloat() / f else 1f }
                val inn = p.positionMs.let { if (it < f / 2) it.toFloat() / (f / 2) else 1f }
                val v = minOf(out, inn).coerceIn(0.05f, 1f)
                if (kotlin.math.abs(v - last) > 0.02f || (v == 1f && last != 1f)) { player.setVolume(v); last = v }
            }
        }
        // Save the queue whenever it changes.
        scope.launch { session.collect { s -> if (!s.queue.isEmpty) onPersist?.invoke(s.queue, player.state.value.positionMs) } }
        // Save the position every ~5 s of playback and on pause.
        scope.launch {
            var lastSaved = 0L
            player.state.collect { p ->
                val q = session.value.queue
                if (q.isEmpty) return@collect
                if (p.status == PlaybackStatus.Paused || kotlin.math.abs(p.positionMs - lastSaved) >= 5_000) {
                    lastSaved = p.positionMs
                    onPersist?.invoke(q, p.positionMs)
                }
            }
        }
    }

    /** Shows a saved queue without playing; the first Play resumes at [positionMs] (F026). */
    fun restore(queue: PlayQueue, positionMs: Long) {
        if (queue.isEmpty || !session.value.queue.isEmpty) return
        pendingSeekMs = positionMs
        session.value = Session(queue = queue, restored = true)
    }

    val nowPlaying: StateFlow<NowPlaying?> = combine(session, player.state) { s, p ->
        s.queue.current?.let {
            NowPlaying(it.song, s.resolving, p, s.error ?: p.error?.let { "Couldn't play this song. Try another one." }, s.queue, s.restored, pendingSeekMs)
        }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    val queue: PlayQueue get() = session.value.queue

    // --- Commands ---

    fun play(song: MusicItem.Song) = playAll(listOf(song), 0)

    /**
     * A station from one song (tapping a song in the feed or search): plays it, then keeps about
     * [STATION_SIZE] related songs queued, adding one for each song played.
     */
    fun startRadio(song: MusicItem.Song) {
        radioJob?.cancel()
        pool.clear(); poolSeeds.clear()
        session.update { it.copy(queue = it.queue.start(listOf(song), 0, QueueOrigin.Radio)) }
        startCurrent()
    }

    fun playAll(songs: List<MusicItem.Song>, start: Int = 0, origin: QueueOrigin = QueueOrigin.User) {
        if (songs.isEmpty()) return
        radioJob?.cancel()
        pool.clear(); poolSeeds.clear()
        session.update { it.copy(queue = it.queue.start(songs, start, origin)) }
        startCurrent()
    }

    /** Play [songs] in shuffle mode (random start, shuffle switched on). */
    fun playShuffled(songs: List<MusicItem.Song>, origin: QueueOrigin = QueueOrigin.Album) {
        if (songs.isEmpty()) return
        radioJob?.cancel()
        pool.clear(); poolSeeds.clear()
        val start = kotlin.random.Random.nextInt(songs.size)
        session.update { it.copy(queue = it.queue.start(songs, start, origin).setShuffle(true)) }
        startCurrent()
    }

    fun playNext(song: MusicItem.Song) {
        val wasEmpty = queue.isEmpty
        session.update { it.copy(queue = it.queue.playNext(song)) }
        if (wasEmpty) startCurrent()
    }

    fun addToQueue(song: MusicItem.Song) {
        val wasEmpty = queue.isEmpty
        session.update { it.copy(queue = it.queue.add(listOf(song))) }
        if (wasEmpty) startCurrent()
    }

    fun next() = advance(userAction = true)

    /** Restarts the song if more than 3 s played, otherwise goes to the previous one (F019). */
    fun previous() {
        if (player.state.value.positionMs > PlayQueue.RESTART_THRESHOLD_MS) { player.seekTo(0); return }
        val prev = queue.previous() ?: run { player.seekTo(0); return }
        session.update { it.copy(queue = prev) }
        startCurrent()
    }

    fun jumpTo(entryId: Long) {
        session.update { it.copy(queue = it.queue.jumpTo(entryId)) }
        startCurrent()
    }

    /** Removes an upcoming song and returns an undo action, or null if nothing was removed. */
    fun remove(entryId: Long): (() -> Unit)? {
        val q = queue
        val at = q.entries.indexOfFirst { it.id == entryId }
        if (at < 0 || at == q.index) return null
        val entry = q.entries[at]
        session.update { it.copy(queue = it.queue.remove(entryId)) }
        return { session.update { it.copy(queue = it.queue.restoreEntry(entry, at)) } }
    }
    /** Removes upcoming suggestions (not songs you queued yourself) that match [predicate]. */
    fun dropSuggestions(predicate: (MusicItem.Song) -> Boolean) {
        val ids = queue.upNext.filter { it.origin != QueueOrigin.User && it.origin != QueueOrigin.Album && predicate(it.song) }.map { it.id }
        if (ids.isEmpty()) return
        session.update { s -> s.copy(queue = ids.fold(s.queue) { q, id -> q.remove(id) }) }
        pool.removeAll(predicate)
        topUp()
    }

    fun move(entryId: Long, to: Int) = session.update { it.copy(queue = it.queue.move(entryId, to)) }
    fun setRepeat(mode: RepeatMode) = session.update { it.copy(queue = it.queue.withRepeat(mode)) }
    /**
     * Shuffle. In a station (or autoplay) this fetches fresh related songs and shuffles them in,
     * so you hear something new; in a playlist or album it reorders that list.
     */
    fun setShuffle(on: Boolean) {
        val cur = queue.current
        if (!on || cur == null || cur.origin !in STATION_ORIGINS) { session.update { it.copy(queue = it.queue.setShuffle(on)) }; return }
        session.update { it.copy(queue = it.queue.setShuffleFlag()) }
        val mixedNow = interleaveFresh(cur.origin)
        // Refill in the background; if nothing new was ready, mix the new songs in when they arrive.
        radioJob?.cancel()
        radioJob = scope.launch { refillPool(); if (!mixedNow && queue.shuffled) interleaveFresh(cur.origin) }
    }

    /**
     * Station shuffle: keeps the original suggestions in order and slots new related songs from the
     * pool between them (original, new, original, new…). Returns false if there was nothing new.
     */
    private fun interleaveFresh(origin: QueueOrigin): Boolean {
        val originals = queue.upNext.filter { it.origin != QueueOrigin.User }.map { it.song }
        val known = queue.entries.map { it.song.videoId }.toSet()
        val fresh = pool.filter { it.videoId !in known }.shuffled()
        if (fresh.isEmpty()) return false
        pool.removeAll { p -> fresh.any { it.videoId == p.videoId } }
        val mixed = buildList {
            val o = originals.iterator(); val f = fresh.iterator()
            while (o.hasNext() || f.hasNext()) { if (o.hasNext()) add(o.next()); if (f.hasNext()) add(f.next()) }
        }.distinctBy { it.videoId }
        session.update { it.copy(queue = it.queue.replaceUpcoming(mixed.take(STATION_SIZE * 2), origin).setShuffleFlag()) }
        return true
    }
    fun seekTo(ms: Long) = player.seekTo(ms)

    fun togglePause() {
        val s = session.value
        when {
            s.restored -> startCurrent() // first play after a restart resumes at the saved spot
            s.error != null && s.queue.current != null -> startCurrent() // retry
            player.state.value.status == PlaybackStatus.Playing -> player.pause()
            player.state.value.status == PlaybackStatus.Ended -> player.seekTo(0).also { player.resume() }
            else -> player.resume()
        }
    }

    fun retry() = startCurrent()

    fun stop() {
        finishCurrentPlay(endedNaturally = false)
        playJob?.cancel(); radioJob?.cancel()
        player.stop()
        pendingSeekMs = 0
        session.value = Session()
        onClear?.invoke()
    }

    // --- Sleep timer (F111) ---
    private val _sleep = MutableStateFlow<SleepTimer?>(null)
    /** Active sleep timer, if any. */
    val sleep: StateFlow<SleepTimer?> = _sleep

    private val _stream = MutableStateFlow<ResolvedStream?>(null)
    /** The stream now playing (format, bitrate, or a downloaded file), for the player's info line. */
    val stream: StateFlow<ResolvedStream?> = _stream
    private var sleepJob: Job? = null

    /** Stop after [minutes], or at the end of the current song when [endOfSong] is true. Fades out the last 10 s. */
    fun startSleepTimer(minutes: Int?, endOfSong: Boolean = false) {
        sleepJob?.cancel()
        val endsAt = minutes?.let { clock() + it * 60_000L }
        _sleep.value = SleepTimer(endsAt, endOfSong)
        if (endsAt == null) return
        sleepJob = scope.launch {
            while (true) {
                val left = endsAt - clock()
                if (left <= 0) break
                if (left <= FADE_MS) player.setVolume((left.toFloat() / FADE_MS).coerceIn(0f, 1f))
                delay(if (left <= FADE_MS) 250 else minOf(left - FADE_MS, 30_000))
            }
            player.pause(); player.setVolume(1f); _sleep.value = null
        }
    }

    fun cancelSleepTimer() { sleepJob?.cancel(); player.setVolume(1f); _sleep.value = null }

    /** Called when the queue is cleared, so the saved copy is removed too. */
    var onClear: (() -> Unit)? = null

    /** Called when a song stops playing (ended, skipped or replaced), for history (F082/F084). */
    var onPlayFinished: ((song: MusicItem.Song, startedAt: Long, msPlayed: Long, completed: Boolean, reason: String) -> Unit)? = null
    private var playing: Triple<MusicItem.Song, Long, String>? = null
    private val clock = now

    private fun finishCurrentPlay(endedNaturally: Boolean) {
        val (song, startedAt, reason) = playing ?: return
        playing = null
        val p = player.state.value
        val duration = p.durationMs.takeIf { it > 0 } ?: ((song.durationSec ?: 0) * 1000L)
        val played = if (endedNaturally && duration > 0) duration else p.positionMs
        val completed = endedNaturally || (duration > 0 && played >= duration - 5_000)
        onPlayFinished?.invoke(song, startedAt, played, completed, reason)
    }

    // --- Player events (also from notification / lock screen buttons) ---

    override fun onEnded() {
        finishCurrentPlay(endedNaturally = true)
        if (_sleep.value?.endOfSong == true) { _sleep.value = null; return } // sleep timer: stop here
        advance(userAction = false)
    }
    override fun onNext() = next()
    override fun onPrevious() = previous()

    // --- Internals ---

    private fun advance(userAction: Boolean) {
        val next = queue.next(userAction)
        if (next != null) {
            session.update { it.copy(queue = next) }
            startCurrent()
            return
        }
        if (!autoplay || queue.isEmpty) return
        // End of queue: fetch radio for the last song and continue (F021).
        val seed = queue.current?.song ?: return
        session.update { it.copy(resolving = true, error = null) }
        radioJob?.cancel()
        radioJob = scope.launch {
            appendRadio(seed)
            val after = queue.next(userAction = true)
            if (after != null) {
                session.update { it.copy(queue = after) }
                startCurrent()
            } else {
                session.update { it.copy(resolving = false, error = "Couldn't find more songs to play.") }
            }
        }
    }

    private suspend fun appendRadio(seed: MusicItem.Song) {
        val known = queue.entries.map { it.song.videoId }.toSet()
        val songs = try { radio(seed.videoId) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
        var good = songs.filter { it.videoId !in known && RadioParser.isAutoplayable(it) }.distinctBy { it.videoId }
        if (good.size < MIN_RADIO) {
            good = good + fallback().filter { it.videoId !in known && RadioParser.isAutoplayable(it) && good.none { g -> g.videoId == it.videoId } }.shuffled()
        }
        // Personal re-ranking (taste, skips, recently played) when the app provides it.
        rankAutoplay?.let { rank -> good = try { rank(seed, good) } catch (e: CancellationException) { throw e } catch (e: Exception) { good } }
        val fresh = DefaultFeed.limitArtistRuns(good).take(RADIO_BATCH)
        if (fresh.isNotEmpty()) session.update { it.copy(queue = it.queue.add(fresh, QueueOrigin.Autoplay)) }
    }

    private fun startCurrent() {
        val entry = queue.current ?: return
        finishCurrentPlay(endedNaturally = false)
        playJob?.cancel()
        player.stop()
        val seekTo = if (session.value.restored) pendingSeekMs else 0L
        pendingSeekMs = 0
        session.update { it.copy(resolving = true, error = null, restored = false) }
        playJob = scope.launch {
            // Music-video versions: play the official audio track instead when one exists (F024).
            val streamId = if (entry.song.isVideo) audioVersionOf(entry.song) else entry.song.videoId
            val stream = cache.get(streamId) ?: when (val r = safeResolve(streamId)) {
                is Resolved.Ok -> r.stream.also(cache::put)
                is Resolved.Failed -> {
                    session.update { it.copy(resolving = false, error = r.message) }
                    // Move on so one bad song doesn't stop the music (F013).
                    if (queue.upNext.isNotEmpty() || autoplay) { delay(skipDelayMs); if (queue.current?.id == entry.id) advance(userAction = true) }
                    return@launch
                }
            }
            if (!player.isAvailable) {
                session.update { it.copy(resolving = false, error = player.unavailableReason ?: "Playback isn't available on this device yet.") }
                return@launch
            }
            _stream.value = stream
            player.play(stream, TrackMeta(TitleCleaner.clean(entry.song.title), entry.song.artistLine, entry.song.thumbnailUrl, gainFor(stream.loudnessDb)))
            if (seekTo > 0) player.seekTo(seekTo)
            playing = Triple(entry.song, clock(), entry.origin.name.lowercase())
            session.update { it.copy(resolving = false) }
            prefetchNext()
            topUp()
        }
    }

    // --- Station / suggestions ---

    /** Related songs fetched but not queued yet, so topping up doesn't need a request per song. */
    private val pool = ArrayDeque<MusicItem.Song>()
    private val poolSeeds = mutableSetOf<String>()

    /**
     * Keeps the queue full: a station holds about [STATION_SIZE] songs ahead; a playlist or album
     * gets [RADIO_BATCH] suggestions when only a couple of its songs are left.
     */
    private fun topUp() {
        if (!autoplay || queue.repeat != RepeatMode.Off) return
        val cur = queue.current ?: return
        val ahead = queue.upNext.size
        val station = cur.origin in STATION_ORIGINS || queue.upNext.any { it.origin in STATION_ORIGINS }
        val want = when {
            station -> STATION_SIZE - ahead
            ahead <= LIST_LOW -> RADIO_BATCH
            else -> 0
        }
        if (want <= 0) return
        if (radioJob?.isActive == true) return
        radioJob = scope.launch {
            val known = queue.entries.map { it.song.videoId }.toMutableSet()
            if (pool.count { it.videoId !in known } < want) refillPool()
            val add = mutableListOf<MusicItem.Song>()
            while (add.size < want && pool.isNotEmpty()) { val s = pool.removeFirst(); if (known.add(s.videoId)) add += s }
            if (add.isNotEmpty()) session.update { it.copy(queue = it.queue.add(add, if (station) QueueOrigin.Radio else QueueOrigin.Autoplay)) }
        }
    }

    /** Radio from a recent song not used as a seed yet (varies the station), ranked for you. */
    private suspend fun refillPool() {
        val recent = (listOfNotNull(queue.current?.song) + queue.upNext.takeLast(5).map { it.song } + queue.entries.take(queue.index).takeLast(5).map { it.song })
        val seed = recent.firstOrNull { it.videoId !in poolSeeds } ?: recent.randomOrNull() ?: return
        poolSeeds += seed.videoId
        val known = queue.entries.map { it.song.videoId }.toSet() + pool.map { it.videoId }
        var fresh = fetchRadio(seed).filter { it.videoId !in known }
        if (fresh.size < MIN_RADIO) fresh = fresh + fallback().filter { it.videoId !in known && RadioParser.isAutoplayable(it) && fresh.none { f -> f.videoId == it.videoId } }.shuffled()
        pool.addAll(DefaultFeed.limitArtistRuns(fresh))
    }

    /** One guest radio request, filtered to playable music and re-ranked by taste when available. */
    private suspend fun fetchRadio(seed: MusicItem.Song): List<MusicItem.Song> {
        val songs = try { radio(seed.videoId) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
        val good = songs.filter { RadioParser.isAutoplayable(it) && it.videoId != seed.videoId }.distinctBy { it.videoId }
        val rank = rankAutoplay ?: return good
        return try { rank(seed, good) } catch (e: CancellationException) { throw e } catch (e: Exception) { good }
    }

    /** Turns loud songs down towards the target; never boosts (avoids clipping). */
    private fun gainFor(loudnessDb: Double?): Float {
        if (!normalize || loudnessDb == null) return 1f
        val g = Math10.pow((TARGET_LOUDNESS_DB - loudnessDb) / 20.0)
        return g.coerceIn(0.2, 1.0).toFloat()
    }

    /** Resolves the next song while this one plays, so Next starts at once (F015). */
    private fun prefetchNext() {
        val next = queue.upNext.firstOrNull()?.song ?: return
        if (cache.get(next.videoId) != null) return
        scope.launch { (safeResolve(next.videoId) as? Resolved.Ok)?.let { cache.put(it.stream) } }
    }

    private sealed interface Resolved {
        data class Ok(val stream: ResolvedStream) : Resolved
        data class Failed(val message: String) : Resolved
    }

    private suspend fun safeResolve(videoId: String): Resolved = try {
        when (val r = resolve(videoId)) {
            is ResolveResult.Success -> Resolved.Ok(r.stream)
            is ResolveResult.Failure -> Resolved.Failed(if (r.needsSignIn) "This song needs sign-in." else "Couldn't play this song.")
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Resolved.Failed("Couldn't reach YouTube Music. Check your connection.")
    }

    companion object {
        const val RADIO_BATCH = 30
        /** Songs kept ahead in a station. */
        const val STATION_SIZE = 30
        /** A list gets suggestions when this few of its songs are left. */
        private const val LIST_LOW = 2
        private val STATION_ORIGINS = setOf(QueueOrigin.Radio, QueueOrigin.Autoplay)
        private const val FADE_MS = 10_000L
        /** YouTube reports loudness relative to its own reference; 0 dB = already at reference. */
        private const val TARGET_LOUDNESS_DB = 0.0
        private const val MIN_RADIO = 5
    }
}

private object Math10 {
    fun pow(x: Double): Double = kotlin.math.exp(x * kotlin.math.ln(10.0))
}
