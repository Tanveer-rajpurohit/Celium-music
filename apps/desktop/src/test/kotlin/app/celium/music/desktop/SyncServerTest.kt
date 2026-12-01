package app.celium.music.desktop

import app.celium.music.AppContainer
import app.celium.music.data.createDesktopDatabase
import app.celium.music.player.UnavailableAudioPlayer
import app.celium.music.sources.ytmusic.ArtistRef
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.sync.FoundPc
import app.celium.music.sync.Handoff
import app.celium.music.sync.SyncProtocol
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Phone ↔ PC Wi-Fi sync end to end on localhost: pair, merge both ways, handoff. */
class SyncServerTest {
    private fun container() = AppContainer(
        database = createDesktopDatabase(Files.createTempFile("sona-sync", ".db").toFile().apply { delete(); deleteOnExit() }),
        httpEngine = OkHttp.create(), io = Dispatchers.IO, audioPlayer = UnavailableAudioPlayer(), isDebug = false,
    )
    private fun s(id: String) = MusicItem.Song(id, "Song $id", listOf(ArtistRef("A", null)), thumbnailUrl = null)

    @Test fun pairSyncAndHandoff() = runBlocking {
        val pc = container(); val server = SyncServer(pc).also { it.start() }
        val phone = container()
        val here = FoundPc("PC", "127.0.0.1", SyncProtocol.HTTP_PORT)

        assertFailsWith<IllegalStateException> { phone.syncClient.pair(here, "000000".takeIf { it != server.code } ?: "111111") }
        phone.syncClient.pair(here, server.code)
        assertEquals(1, server.pairedCount)

        pc.library.setLiked(s("fromPc"), true)
        phone.library.setLiked(s("fromPhone"), true)
        val pl = phone.library.createPlaylist("Road trip"); phone.library.setTracks(pl, listOf(s("x"), s("y")))

        val incoming = phone.syncClient.syncNow()
        assertEquals(1, incoming.liked)
        assertEquals(setOf("fromPc", "fromPhone"), phone.library.liked.first().map { it.videoId }.toSet())
        assertEquals(setOf("fromPc", "fromPhone"), pc.library.liked.first().map { it.videoId }.toSet())
        assertTrue(pc.library.playlists.first().any { it.title == "Road trip" })

        phone.syncClient.sendHandoff(Handoff(listOf(s("h1"), s("h2")), 1, 30_000))
        assertEquals("h2", pc.playback.queue.current?.song?.videoId)
        assertEquals("h2", phone.syncClient.fetchHandoff()?.let { it.songs[it.index].videoId })
    }
}
