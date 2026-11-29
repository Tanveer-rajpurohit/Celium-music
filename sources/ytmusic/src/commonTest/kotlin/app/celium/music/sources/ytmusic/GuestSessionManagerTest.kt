package app.celium.music.sources.ytmusic

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

class FakeGuestSessionStore : GuestSessionStore {
    val sessions = mutableListOf<GuestSession>()
    override suspend fun latestUsable() = sessions.lastOrNull { it.blockedAt == null }
    override suspend fun insert(visitorData: String, poToken: String?, now: Long) =
        GuestSession(sessions.size + 1L, visitorData, poToken, now, now, null).also { sessions += it }
    override suspend fun markBlocked(id: Long, now: Long) {
        sessions.replaceAll { if (it.id == id) it.copy(blockedAt = now) else it }
    }
    override suspend fun touch(id: Long, now: Long) {
        sessions.replaceAll { if (it.id == id) it.copy(lastUsedAt = now) else it }
    }
}

class GuestSessionManagerTest {
    private var clock = 1_000L
    private var fetches = 0
    private val store = FakeGuestSessionStore()
    private val manager = GuestSessionManager(store, { "CgtVisitor${++fetches}xxxxxxxxxxxxxxxx" }, { clock })

    @Test
    fun createsSessionWhenNoneExists() = runTest {
        val s = manager.current()
        assertEquals(1, store.sessions.size)
        assertEquals("CgtVisitor1xxxxxxxxxxxxxxxx", s.visitorData)
    }

    @Test
    fun reusesSessionWhileFresh() = runTest {
        val a = manager.current()
        clock += 60_000
        val b = manager.current()
        assertEquals(a.id, b.id)
        assertEquals(1, fetches)
        assertEquals(clock, store.sessions.single().lastUsedAt)
    }

    @Test
    fun rotatesAfterMaxAge() = runTest {
        val a = manager.current()
        clock += ClientConfig.GUEST_SESSION_MAX_AGE_MS
        val b = manager.current()
        assertNotEquals(a.id, b.id)
    }

    @Test
    fun rotateMarksOldSessionBlocked() = runTest {
        val a = manager.current()
        val b = manager.rotate(a)
        assertNotEquals(a.id, b.id)
        assertNotNull(store.sessions.first { it.id == a.id }.blockedAt)
    }
}
