package app.celium.music.data

import app.celium.music.sources.ytmusic.GuestSessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class SqlGuestSessionStoreTest {
    private val file = Files.createTempFile("celium", ".db").toFile().apply { delete(); deleteOnExit() }
    private val store = SqlGuestSessionStore(createDesktopDatabase(file), Dispatchers.IO)

    @Test
    fun managerPersistsAndRotatesSessions() = runTest {
        var n = 0
        val manager = GuestSessionManager(store, { "CgtVisitor${++n}xxxxxxxxxxxxxxxxxx" }, { 5_000L })
        val first = manager.current()
        assertEquals(first.id, manager.current().id)
        manager.rotate(first)
        val rows = store.all()
        assertEquals(2, rows.size)
        assertNotNull(rows.first().blockedAt)
    }

    @Test
    fun reopeningKeepsData() = runTest {
        store.insert("CgtPersisted0000000000000", null, 1L)
        val reopened = SqlGuestSessionStore(createDesktopDatabase(file), Dispatchers.IO)
        assertEquals("CgtPersisted0000000000000", reopened.latestUsable()?.visitorData)
    }
}
