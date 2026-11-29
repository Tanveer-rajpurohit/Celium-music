package app.celium.music.sources.ytmusic

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A guest identity issued by YouTube. Never linked to an account. */
data class GuestSession(
    val id: Long,
    val visitorData: String,
    val poToken: String?,
    val createdAt: Long,
    val lastUsedAt: Long,
    val blockedAt: Long?,
)

/** Persists guest sessions (implemented with SQLDelight in :shared). */
interface GuestSessionStore {
    suspend fun latestUsable(): GuestSession?
    suspend fun insert(visitorData: String, poToken: String?, now: Long): GuestSession
    suspend fun markBlocked(id: Long, now: Long)
    suspend fun touch(id: Long, now: Long)
}

/**
 * Hands out the current guest session, creating or rotating it when needed:
 * no session yet, the current one is blocked, or it is older than [ClientConfig.GUEST_SESSION_MAX_AGE_MS].
 */
class GuestSessionManager(
    private val store: GuestSessionStore,
    private val fetchVisitorData: suspend () -> String,
    private val now: () -> Long,
) {
    private val mutex = Mutex()

    suspend fun current(): GuestSession = mutex.withLock {
        val t = now()
        val existing = store.latestUsable()
        if (existing != null && t - existing.createdAt < ClientConfig.GUEST_SESSION_MAX_AGE_MS) {
            store.touch(existing.id, t)
            return existing.copy(lastUsedAt = t)
        }
        store.insert(fetchVisitorData(), poToken = null, now = t)
    }

    /** Call when YouTube blocks this session (403s, LOGIN_REQUIRED, bot check). Returns a new one. */
    suspend fun rotate(blocked: GuestSession): GuestSession {
        mutex.withLock { store.markBlocked(blocked.id, now()) }
        return current()
    }
}
