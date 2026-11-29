package app.celium.music.data

import app.celium.music.sources.ytmusic.MusicItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LibraryRepositoryTest {
    private val file = Files.createTempFile("celium-lib", ".db").toFile().apply { delete(); deleteOnExit() }
    private var clock = 1_000L
    private val repo = LibraryRepository(createDesktopDatabase(file), Dispatchers.IO) { clock++ }
    private fun s(id: String) = MusicItem.Song(id, "Song $id", emptyList(), thumbnailUrl = null)

    @Test fun likes() = runTest {
        repo.setLiked(s("a"), true); repo.setLiked(s("b"), true); repo.setLiked(s("a"), false)
        assertEquals(listOf("b"), repo.liked.first().map { it.videoId })
        assertTrue(repo.isLiked("b").first())
    }

    @Test fun playlistLifecycle() = runTest {
        val id = repo.createPlaylist(" Gym ")
        listOf("a", "b", "c").forEach { repo.addToPlaylist(id, s(it)) }
        repo.rename(id, "Gym 2026")
        val tracks = repo.tracks(id).first()
        assertEquals(listOf("a", "b", "c"), tracks.map { it.videoId })
        repo.setTracks(id, tracks.filterNot { it.videoId == "b" })
        assertEquals(listOf("a", "c"), repo.tracks(id).first().map { it.videoId })
        val pl = repo.playlists.first().single()
        assertEquals("Gym 2026", pl.title); assertEquals(2, pl.trackCount)
        repo.delete(id)
        assertTrue(repo.playlists.first().isEmpty())
    }

    @Test fun historyMarksEarlySkips() = runTest {
        repo.recordPlay(s("a"), 10, 200_000, completed = true, reason = "user")
        repo.recordPlay(s("b"), 20, 10_000, completed = false, reason = "user")
        val h = repo.history.first()
        assertEquals(listOf("b", "a"), h.map { it.song.videoId })
        assertTrue(h.first().skippedEarly); assertTrue(!h.last().skippedEarly)
    }
}
