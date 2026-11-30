package app.celium.music.player

import app.celium.music.sources.ytmusic.ArtistRef
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.sources.ytmusic.ResolveResult
import app.celium.music.sources.ytmusic.ResolvedStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FakeAudioPlayer : AudioPlayer {
    override val state = MutableStateFlow(PlayerState())
    override val isAvailable = true
    val played = mutableListOf<String>()
    private var boundListener: PlayerListener? = null
    val listener: PlayerListener? get() = boundListener
    override fun setListener(listener: PlayerListener) { boundListener = listener }
    override fun play(stream: ResolvedStream, meta: TrackMeta) { played += stream.videoId; state.value = PlayerState(PlaybackStatus.Playing) }
    override fun pause() { state.value = state.value.copy(status = PlaybackStatus.Paused) }
    override fun resume() { state.value = state.value.copy(status = PlaybackStatus.Playing) }
    override fun seekTo(positionMs: Long) { state.value = state.value.copy(positionMs = positionMs) }
    override fun stop() { state.value = PlayerState() }
    override fun release() = Unit
    fun end() = listener!!.onEnded()
}

class PlaybackControllerTest {
    private fun song(id: String, artist: String = "A$id", sec: Int = 200) = MusicItem.Song(id, "Song $id", listOf(ArtistRef(artist, null)), durationSec = sec, thumbnailUrl = null)
    private fun stream(id: String) = ResolvedStream(id, "https://x/$id", 251, "audio/webm", 140000, "VISIONOS", emptyMap(), Long.MAX_VALUE, null, null, null)

    private val resolveCalls = mutableListOf<String>()
    private var failing = setOf<String>()
    private var radioSongs = listOf(song("r1"), song("r2"), song("r3", sec = 3600), song("r4"))

    private fun TestScope.controller(player: FakeAudioPlayer) = PlaybackController(
        resolve = { id -> resolveCalls += id; if (id in failing) ResolveResult.Failure(false, emptyList()) else ResolveResult.Success(stream(id), emptyList()) },
        radio = { radioSongs },
        player = player,
        // Not backgroundScope: advanceUntilIdle() doesn't wait for background work.
        scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)),
        now = { 0L },
        skipDelayMs = 10,
    )

    @Test fun playsAndAdvancesOnEnd() = runTest {
        val p = FakeAudioPlayer(); val c = controller(p)
        c.playAll(listOf(song("a"), song("b")))
        advanceUntilIdle()
        p.end(); advanceUntilIdle()
        assertEquals(listOf("a", "b"), p.played)
    }

    @Test fun nextIsPrefetched() = runTest {
        val p = FakeAudioPlayer(); val c = controller(p)
        c.playAll(listOf(song("a"), song("b")))
        advanceUntilIdle()
        assertTrue("b" in resolveCalls, "next song should be resolved early")
        c.next(); advanceUntilIdle()
        assertEquals(1, resolveCalls.count { it == "b" }, "Next used the cached stream")
        assertEquals(listOf("a", "b"), p.played)
    }

    @Test fun stationKeepsThirtySongsAheadAndAddsOnePerSong() = runTest {
        radioSongs = (1..70).map { song("s$it", artist = "Artist${it % 9}") }
        val p = FakeAudioPlayer(); val c = controller(p)
        c.startRadio(song("seed"))
        advanceUntilIdle()
        assertEquals(PlaybackController.STATION_SIZE, c.queue.upNext.size)
        c.next(); advanceUntilIdle()
        assertEquals(PlaybackController.STATION_SIZE, c.queue.upNext.size, "one more song was added for the one played")
        assertEquals(QueueOrigin.Radio, c.queue.current?.origin)
    }

    @Test fun shuffleInStationBringsInNewRelatedSongs() = runTest {
        radioSongs = (1..30).map { song("s$it", artist = "Artist${it % 7}") }
        val p = FakeAudioPlayer(); val c = controller(p)
        c.startRadio(song("seed")); advanceUntilIdle()
        radioSongs = (1..30).map { song("n$it", artist = "New${it % 7}") }
        c.setShuffle(true); advanceUntilIdle()
        assertTrue(c.queue.shuffled)
        assertTrue(c.queue.upNext.any { it.song.videoId.startsWith("n") }, "fresh related songs were shuffled in")
    }

    @Test fun failingSongIsSkipped() = runTest {
        failing = setOf("b")
        val p = FakeAudioPlayer(); val c = controller(p)
        c.playAll(listOf(song("a"), song("b"), song("c")))
        advanceUntilIdle()
        p.end(); advanceUntilIdle()
        assertEquals(listOf("a", "c"), p.played)
    }

    @Test fun autoplayContinuesWithFilteredRadio() = runTest {
        val p = FakeAudioPlayer(); val c = controller(p)
        c.play(song("a"))
        advanceUntilIdle()
        val upNext = c.queue.upNext.map { it.song.videoId }
        assertEquals(listOf("r1", "r2", "r4"), upNext, "hour-long r3 skipped")
        assertTrue(c.queue.upNext.all { it.origin == QueueOrigin.Autoplay })
        p.end(); advanceUntilIdle()
        assertEquals("r1", p.played.last())
    }

    @Test fun autoplayDoesNotRepeatQueuedSongs() = runTest {
        radioSongs = listOf(song("a"), song("r1"), song("r1"))
        val p = FakeAudioPlayer(); val c = controller(p)
        c.play(song("a")); advanceUntilIdle()
        assertEquals(listOf("r1"), c.queue.upNext.map { it.song.videoId })
    }

    @Test fun autoplayFallsBackWhenRadioIsAllUploads() = runTest {
        radioSongs = (1..10).map { MusicItem.Song("u$it", "Upload $it", listOf(ArtistRef("chan$it", null)), durationSec = 200, thumbnailUrl = null, isOfficial = false) }
        val p = FakeAudioPlayer()
        val c = PlaybackController(
            resolve = { id -> ResolveResult.Success(stream(id), emptyList()) },
            radio = { radioSongs },
            fallback = { listOf(song("f1"), song("f2")) },
            player = p,
            scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)),
            now = { 0L }, skipDelayMs = 10,
        )
        c.play(song("a")); advanceUntilIdle()
        assertEquals(setOf("f1", "f2"), c.queue.upNext.map { it.song.videoId }.toSet())
    }

    @Test fun restoredQueueResumesAtSavedPosition() = runTest {
        val p = FakeAudioPlayer(); val c = controller(p)
        c.restore(PlayQueue().start(listOf(song("a"), song("b")), 1), positionMs = 90_000)
        advanceUntilIdle()
        assertTrue(p.played.isEmpty(), "restored queue must not auto-play")
        assertEquals(true, c.nowPlaying.value?.restored)
        c.togglePause(); advanceUntilIdle()
        assertEquals(listOf("b"), p.played)
        assertEquals(90_000, p.state.value.positionMs)
    }

    @Test fun playEventsRecordCompletionAndSkips() = runTest {
        val p = FakeAudioPlayer(); val c = controller(p)
        val events = mutableListOf<Triple<String, Long, Boolean>>()
        c.onPlayFinished = { s, _, ms, done, _ -> events += Triple(s.videoId, ms, done) }
        c.playAll(listOf(song("a", sec = 200), song("b", sec = 200), song("c"))); advanceUntilIdle()
        p.end(); advanceUntilIdle()                       // a finished
        p.state.value = p.state.value.copy(positionMs = 10_000)
        c.next(); advanceUntilIdle()                      // b skipped at 10 s
        assertEquals(Triple("a", 200_000L, true), events[0])
        assertEquals(Triple("b", 10_000L, false), events[1])
    }

    @Test fun sleepAtEndOfSongStopsThere() = runTest {
        val p = FakeAudioPlayer(); val c = controller(p)
        c.playAll(listOf(song("a"), song("b"))); advanceUntilIdle()
        c.startSleepTimer(null, endOfSong = true)
        p.end(); advanceUntilIdle()
        assertEquals(listOf("a"), p.played, "next song must not start")
        assertEquals(null, c.sleep.value)
    }

    @Test fun previousRestartsAfterThreeSeconds() = runTest {
        val p = FakeAudioPlayer(); val c = controller(p)
        c.playAll(listOf(song("a"), song("b")), start = 1); advanceUntilIdle()
        p.state.value = p.state.value.copy(positionMs = 10_000)
        c.previous(); advanceUntilIdle()
        assertEquals(0, p.state.value.positionMs)
        assertEquals("b", c.queue.current?.song?.videoId)
        c.previous(); advanceUntilIdle()
        assertEquals("a", c.queue.current?.song?.videoId)
    }

    @Test fun notificationButtonsDrivePlayback() = runTest {
        val p = FakeAudioPlayer(); val c = controller(p)
        c.playAll(listOf(song("a"), song("b"))); advanceUntilIdle()
        p.listener!!.onNext(); advanceUntilIdle()
        assertEquals("b", c.queue.current?.song?.videoId)
    }
}
