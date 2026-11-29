package app.celium.music.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import app.celium.music.db.CeliumDatabase
import app.celium.music.sources.ytmusic.GuestJson
import app.celium.music.sources.ytmusic.MusicItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class LocalPlaylist(val id: Long, val title: String, val trackCount: Long, val updatedAt: Long)

data class PlayRecord(
    val song: MusicItem.Song,
    val startedAt: Long,
    val msPlayed: Long,
    val completed: Boolean,
    val skippedEarly: Boolean,
)

/** Likes, local playlists and play history, all on the device (no account needed). */
class LibraryRepository(private val db: CeliumDatabase, private val io: CoroutineDispatcher, private val now: () -> Long) {
    private val q get() = db.libraryQueries

    private fun encode(s: MusicItem.Song) = GuestJson.encodeToString(MusicItem.Song.serializer(), s)
    private fun decode(json: String) = runCatching { GuestJson.decodeFromString(MusicItem.Song.serializer(), json) }.getOrNull()

    // --- Likes ---
    val liked: Flow<List<MusicItem.Song>> = q.likedAll().asFlow().mapToList(io).map { rows -> rows.mapNotNull { decode(it.song_json) } }
    fun isLiked(videoId: String): Flow<Boolean> = q.isLiked(videoId).asFlow().mapToOne(io).map { it > 0 }
    suspend fun setLiked(song: MusicItem.Song, liked: Boolean) = withContext(io) {
        if (liked) q.like(song.videoId, encode(song), now()) else q.unlike(song.videoId)
    }

    // --- Playlists ---
    val playlists: Flow<List<LocalPlaylist>> = q.playlistsAll().asFlow().mapToList(io).map { rows ->
        rows.map { LocalPlaylist(it.id, it.title, it.track_count, it.updated_at) }
    }

    fun tracks(playlistId: Long): Flow<List<MusicItem.Song>> =
        q.tracks(playlistId).asFlow().mapToList(io).map { rows -> rows.mapNotNull { decode(it.song_json) } }

    fun playlistTitle(playlistId: Long): Flow<String?> = q.playlistById(playlistId).asFlow().map { it.executeAsOneOrNull()?.title }

    suspend fun createPlaylist(title: String): Long = withContext(io) {
        db.transactionWithResult { q.playlistInsert(title.trim(), now(), now()); q.lastId().executeAsOne() }
    }

    suspend fun rename(id: Long, title: String) = withContext(io) { q.playlistRename(title.trim(), now(), id); Unit }
    suspend fun delete(id: Long) = withContext(io) { db.transaction { q.tracksDeleteAll(id); q.playlistDelete(id) } }

    suspend fun addToPlaylist(id: Long, song: MusicItem.Song) = withContext(io) {
        db.transaction {
            val next = q.maxPosition(id).executeAsOne() + 1
            q.trackInsert(id, next, song.videoId, encode(song), now())
            q.playlistTouch(now(), id)
        }
    }

    /** Writes the whole track list (used for remove/undo and reorder). */
    suspend fun setTracks(id: Long, songs: List<MusicItem.Song>) = withContext(io) {
        db.transaction {
            q.tracksDeleteAll(id)
            songs.forEachIndexed { i, s -> q.trackInsert(id, i.toLong(), s.videoId, encode(s), now()) }
            q.playlistTouch(now(), id)
        }
    }

    // --- History (F082) and play events (F084) ---
    suspend fun recordPlay(song: MusicItem.Song, startedAt: Long, msPlayed: Long, completed: Boolean, reason: String) = withContext(io) {
        val skippedEarly = !completed && msPlayed < SKIP_EARLY_MS
        q.eventInsert(song.videoId, encode(song), startedAt, msPlayed, if (completed) 1 else 0, if (skippedEarly) 1 else 0, reason)
    }

    val history: Flow<List<PlayRecord>> = q.eventsRecent(500).asFlow().mapToList(io).map { rows ->
        rows.mapNotNull { r -> decode(r.song_json)?.let { PlayRecord(it, r.started_at, r.ms_played, r.completed == 1L, r.skipped_early == 1L) } }
    }

    suspend fun playsSince(since: Long): List<PlayRecord> = withContext(io) {
        q.eventsSince(since).executeAsList().mapNotNull { r -> decode(r.song_json)?.let { PlayRecord(it, r.started_at, r.ms_played, r.completed == 1L, r.skipped_early == 1L) } }
    }

    suspend fun clearHistory() = withContext(io) { q.eventsClear() }

    companion object {
        /** A play shorter than this that didn't finish counts as a skip (F084). */
        const val SKIP_EARLY_MS = 30_000L
    }
}
