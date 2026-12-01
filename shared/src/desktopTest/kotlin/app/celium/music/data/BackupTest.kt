package app.celium.music.data

import app.celium.music.sources.ytmusic.ArtistRef
import app.celium.music.sources.ytmusic.MusicItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackupTest {
    private fun db() = createDesktopDatabase(Files.createTempFile("sona-backup", ".db").toFile().apply { delete(); deleteOnExit() })
    private fun s(id: String) = MusicItem.Song(id, "Song $id", listOf(ArtistRef("A", null)), thumbnailUrl = null)

    @Test fun exportThenImportOnAnotherDevice() = runBlocking {
        var t = 1_000L
        val src = db(); val lib = LibraryRepository(src, Dispatchers.IO) { t++ }; val set = SettingsStore(src, Dispatchers.IO)
        lib.setLiked(s("a"), true); lib.setLiked(s("b"), true)
        val pl = lib.createPlaylist("Gym"); lib.setTracks(pl, listOf(s("c"), s("d")))
        lib.recordPlay(s("a"), 500, 200_000, true, "user")
        set.setLanguages(listOf("pa", "hi")); set.setListenBrainzToken("secret-token")
        val text = BackupManager(lib, set) { 9 }.export()
        assertTrue("secret-token" !in text, "tokens never go into a backup")

        val dst = db(); val lib2 = LibraryRepository(dst, Dispatchers.IO) { t++ }; val set2 = SettingsStore(dst, Dispatchers.IO)
        val r = BackupManager(lib2, set2) { 9 }.import(text, replace = false)
        assertEquals(RestoreResult(liked = 2, playlists = 1, plays = 1), r)
        assertEquals(setOf("a", "b"), lib2.liked.first().map { it.videoId }.toSet())
        assertEquals(listOf("c", "d"), lib2.tracks(lib2.playlists.first().single().id).first().map { it.videoId })
        assertEquals(listOf("pa", "hi"), set2.languages("IN").map { it.code })
        assertNull(set2.listenBrainzToken())

        // Importing the same file again adds nothing.
        assertEquals(RestoreResult(0, 0, 0), BackupManager(lib2, set2) { 9 }.import(text, replace = false))
    }

    @Test fun rejectsOtherFiles() = runBlocking {
        val d = db()
        assertFailsWith<IllegalArgumentException> { BackupManager(LibraryRepository(d, Dispatchers.IO) { 0 }, SettingsStore(d, Dispatchers.IO)) { 0 }.import("{\"hello\":1}", false) }
        Unit
    }
}
