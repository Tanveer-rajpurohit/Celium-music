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

/** [source] is "local", "ytmusic" or "spotify" (synced playlists show a badge and are read-only copies). */
data class LocalPlaylist(val id: Long, val title: String, val trackCount: Long, val updatedAt: Long, val source: String = LOCAL)

/** A playlist from an account. [songs] null means unchanged since the last sync (keep what's saved). */
data class RemotePlaylist(val remoteId: String, val title: String, val rev: String?, val songs: List<MusicItem.Song>?)

const val LOCAL = "local"
const val YTMUSIC = "ytmusic"
const val SPOTIFY = "spotify"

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
    /** Called after the user likes or unlikes a song (the account lane sends it to YouTube Music). */
    var onLikeChanged: ((MusicItem.Song, Boolean) -> Unit)? = null

    suspend fun setLiked(song: MusicItem.Song, liked: Boolean) {
        withContext(io) { if (liked) q.like(song.videoId, encode(song), now()) else q.unlike(song.videoId) }
        onLikeChanged?.invoke(song, liked)
    }

    /**
     * Mirrors an account's likes: adds new ones (newest first keeps their order) and removes likes
     * that came from that account but are no longer liked there. Your own likes are never touched.
     */
    suspend fun syncLikes(source: String, songs: List<MusicItem.Song>) = withContext(io) {
        db.transaction {
            val keep = songs.map { it.videoId }.toSet()
            q.likedIdsFrom(source).executeAsList().filter { it !in keep }.forEach { q.unlikeFrom(source, it) }
            val t = now()
            songs.forEachIndexed { i, s -> q.likeFromAccount(s.videoId, encode(s), t - i, source) }
        }
    }

    // --- Synced playlists (account lane) ---
    /** Saved revision per remote playlist id, to skip unchanged ones. */
    suspend fun remoteRevisions(source: String): Map<String, String?> = withContext(io) {
        q.playlistsFrom(source).executeAsList().mapNotNull { p -> p.remote_id?.let { it to p.remote_rev } }.toMap()
    }

    /** Makes [source]'s saved playlists match [lists]: add, update, and remove ones deleted there. */
    suspend fun syncPlaylists(source: String, lists: List<RemotePlaylist>) = withContext(io) {
        db.transaction {
            val existing = q.playlistsFrom(source).executeAsList().associateBy { it.remote_id }
            val t = now()
            lists.forEach { rp ->
                val id = existing[rp.remoteId]?.id?.also { q.playlistSetRemote(rp.title, rp.rev, t, it) }
                    ?: run { q.playlistInsertRemote(rp.title, t, t, source, rp.remoteId, rp.rev); q.lastId().executeAsOne() }
                rp.songs?.let { songs ->
                    q.tracksDeleteAll(id)
                    songs.distinctBy { it.videoId }.forEachIndexed { i, s -> q.trackInsert(id, i.toLong(), s.videoId, encode(s), t) }
                }
            }
            val remoteIds = lists.map { it.remoteId }.toSet()
            existing.values.filter { it.remote_id !in remoteIds }.forEach { q.tracksDeleteAll(it.id); q.playlistDelete(it.id) }
        }
    }

    /** Sign out: removes that account's playlists, likes and matches. Local data stays (SPEC §8). */
    suspend fun removeAccountData(source: String) = withContext(io) {
        db.transaction { q.tracksDeleteFrom(source); q.playlistsDeleteFrom(source); q.unlikeAllFrom(source); q.mappingClear(source) }
    }

    /** Cached match: null = not looked up yet (or an old miss to retry); success(null) = looked up, no match. */
    suspend fun mapping(source: String, id: String, maxAgeMs: Long): Result<MusicItem.Song?>? = withContext(io) {
        val row = q.mappingGet(source, id).executeAsOneOrNull() ?: return@withContext null
        if (row.song_json == null && now() - row.matched_at > maxAgeMs) return@withContext null // retry misses later
        Result.success(row.song_json?.let(::decode))
    }

    suspend fun putMapping(source: String, id: String, song: MusicItem.Song?) = withContext(io) {
        q.mappingPut(source, id, song?.let(::encode), now())
    }

    // --- Playlists ---
    val playlists: Flow<List<LocalPlaylist>> = q.playlistsAll().asFlow().mapToList(io).map { rows ->
        rows.map { LocalPlaylist(it.id, it.title, it.track_count, it.updated_at, it.source) }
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
