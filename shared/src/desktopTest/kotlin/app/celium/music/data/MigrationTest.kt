package app.celium.music.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.celium.music.db.CeliumDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals

class MigrationTest {
    @Test
    fun version1DatabaseUpgradesAndKeepsGuestSessions() = runTest {
        val file = Files.createTempFile("celium-v1", ".db").toFile().apply { delete(); deleteOnExit() }
        // A database as 0.1.0–0.3.0 created it: only guest_session, user_version 1.
        JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}", Properties()).apply {
            execute(null, "CREATE TABLE guest_session (id INTEGER PRIMARY KEY AUTOINCREMENT, visitor_data TEXT NOT NULL, po_token TEXT, created_at INTEGER NOT NULL, last_used_at INTEGER NOT NULL, blocked_at INTEGER)", 0)
            execute(null, "INSERT INTO guest_session (visitor_data, created_at, last_used_at) VALUES ('CgtOld00000000000000', 1, 1)", 0)
            execute(null, "PRAGMA user_version = 1", 0)
            close()
        }
        val db = createDesktopDatabase(file)
        assertEquals(5L, CeliumDatabase.Schema.version)
        assertEquals("CgtOld00000000000000", SqlGuestSessionStore(db, Dispatchers.IO).latestUsable()?.visitorData)
        val settings = SettingsStore(db, Dispatchers.IO)
        settings.setLanguages(listOf("hi", "pa"))
        assertEquals(listOf("hi", "pa"), settings.languages("US").map { it.code })
    }

    @Test
    fun queueSurvivesReopen() = runTest {
        val file = Files.createTempFile("celium-q", ".db").toFile().apply { delete(); deleteOnExit() }
        fun store(): QueueStore { val db = createDesktopDatabase(file); return QueueStore(db, SettingsStore(db, Dispatchers.IO), Dispatchers.IO) }
        val songs = listOf("a", "b", "c").map { app.celium.music.sources.ytmusic.MusicItem.Song(it, "Song $it", emptyList(), thumbnailUrl = null) }
        store().save(app.celium.music.player.PlayQueue().start(songs, 1).withRepeat(app.celium.music.player.RepeatMode.All), 42_000)
        val loaded = store().load()!!
        assertEquals(listOf("a", "b", "c"), loaded.queue.entries.map { it.song.videoId })
        assertEquals("b", loaded.queue.current?.song?.videoId)
        assertEquals(42_000, loaded.positionMs)
        assertEquals(app.celium.music.player.RepeatMode.All, loaded.queue.repeat)
    }
}
