package app.celium.music.data

import app.celium.music.db.CeliumDatabase
import app.celium.music.sources.ytmusic.GuestSession
import app.celium.music.sources.ytmusic.GuestSessionStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import app.celium.music.db.Guest_session as Row

/** SQLDelight-backed [GuestSessionStore]. */
class SqlGuestSessionStore(
    private val db: CeliumDatabase,
    private val io: CoroutineDispatcher,
) : GuestSessionStore {
    private val q get() = db.guestSessionQueries

    override suspend fun latestUsable(): GuestSession? = withContext(io) {
        q.latestUsable().executeAsOneOrNull()?.toModel()
    }

    override suspend fun insert(visitorData: String, poToken: String?, now: Long): GuestSession = withContext(io) {
        db.transactionWithResult {
            q.insert(visitorData, poToken, now, now)
            val id = q.lastInsertedId().executeAsOne()
            GuestSession(id, visitorData, poToken, now, now, null)
        }
    }

    override suspend fun markBlocked(id: Long, now: Long) = withContext(io) { q.markBlocked(now, id); Unit }

    override suspend fun touch(id: Long, now: Long) = withContext(io) { q.touch(now, id); Unit }

    suspend fun all(): List<GuestSession> = withContext(io) { q.all().executeAsList().map { it.toModel() } }
}

private fun Row.toModel() = GuestSession(id, visitor_data, po_token, created_at, last_used_at, blocked_at)
