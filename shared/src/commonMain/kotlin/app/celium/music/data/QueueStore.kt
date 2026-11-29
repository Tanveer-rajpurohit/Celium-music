package app.celium.music.data

import app.celium.music.db.CeliumDatabase
import app.celium.music.player.PlayQueue
import app.celium.music.player.QueueOrigin
import app.celium.music.player.RepeatMode
import app.celium.music.sources.ytmusic.GuestJson
import app.celium.music.sources.ytmusic.MusicItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** What gets restored on launch: the queue and where the current song was (F026). */
data class SavedPlayback(val queue: PlayQueue, val positionMs: Long)

/** Saves and loads the play queue in the database. */
class QueueStore(private val db: CeliumDatabase, private val settings: SettingsStore, private val io: CoroutineDispatcher) {

    suspend fun save(queue: PlayQueue, positionMs: Long) = withContext(io) {
        db.transaction {
            db.queueQueries.clear()
            queue.entries.forEachIndexed { i, e ->
                db.queueQueries.insert(i.toLong(), e.origin.name, GuestJson.encodeToString(MusicItem.Song.serializer(), e.song))
            }
        }
        settings.put(KEY_INDEX, queue.index.toString())
        settings.put(KEY_POSITION, positionMs.toString())
        settings.put(KEY_REPEAT, queue.repeat.name)
    }

    suspend fun savePosition(positionMs: Long) = settings.put(KEY_POSITION, positionMs.toString())

    suspend fun load(): SavedPlayback? = withContext(io) {
        val rows = db.queueQueries.all().executeAsList()
        if (rows.isEmpty()) return@withContext null
        val songs = rows.mapNotNull { r -> runCatching { GuestJson.decodeFromString(MusicItem.Song.serializer(), r.song_json) }.getOrNull()?.let { it to r.origin } }
        if (songs.isEmpty()) return@withContext null
        val index = settings.get(KEY_INDEX)?.toIntOrNull() ?: 0
        var queue = PlayQueue().start(songs.map { it.first }, index)
        // Keep each entry's origin (User / Album / Autoplay).
        queue = queue.copy(entries = queue.entries.mapIndexed { i, e -> e.copy(origin = runCatching { QueueOrigin.valueOf(songs[i].second) }.getOrDefault(QueueOrigin.User)) })
        settings.get(KEY_REPEAT)?.let { r -> runCatching { RepeatMode.valueOf(r) }.getOrNull()?.let { queue = queue.withRepeat(it) } }
        SavedPlayback(queue, settings.get(KEY_POSITION)?.toLongOrNull() ?: 0)
    }

    suspend fun clear() = withContext(io) {
        db.queueQueries.clear()
        settings.put(KEY_INDEX, "-1")
        settings.put(KEY_POSITION, "0")
    }

    private companion object {
        const val KEY_INDEX = "queue_index"
        const val KEY_POSITION = "queue_position_ms"
        const val KEY_REPEAT = "queue_repeat"
    }
}
