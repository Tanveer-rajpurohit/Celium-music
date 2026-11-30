package app.celium.music.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.celium.music.db.CeliumDatabase
import app.celium.music.sources.ytmusic.GuestJson
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.sources.ytmusic.ResolveResult
import app.celium.music.sources.ytmusic.ResolvedStream
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Progress of one song being saved: 0..1, or null while waiting in line. */
data class DownloadProgress(val song: MusicItem.Song, val fraction: Float?)

/**
 * Offline downloads (F102). Songs are resolved like playback (guest lane, no account), then the
 * audio is fetched in 1 MB ranges (YouTube throttles single huge requests) into the downloads
 * folder. Playback uses the local file when there is one.
 */
class DownloadRepository(
    private val db: CeliumDatabase,
    private val io: CoroutineDispatcher,
    private val dir: String,
    private val http: HttpClient,
    private val resolve: suspend (String) -> ResolveResult,
    private val scope: CoroutineScope,
    private val now: () -> Long,
) {
    private val q get() = db.downloadQueries
    private val queue = Channel<MusicItem.Song>(Channel.UNLIMITED)
    private val _active = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    /** Songs waiting or downloading now, by video id. */
    val active: StateFlow<Map<String, DownloadProgress>> = _active
    private val _errors = MutableStateFlow<String?>(null)
    /** Last failure message, for a toast. */
    val lastError: StateFlow<String?> = _errors

    val downloads: Flow<List<MusicItem.Song>> = q.all().asFlow().mapToList(io).map { rows -> rows.mapNotNull { decode(it.song_json) } }
    val ids: Flow<Set<String>> = q.all().asFlow().mapToList(io).map { rows -> rows.map { it.video_id }.toSet() }
    val totalBytes: Flow<Long> = q.totalBytes().asFlow().map { withContext(io) { it.executeAsOne() } }

    init {
        LocalFiles.mkdirs(dir)
        scope.launch { for (song in queue) download(song) }
    }

    /** Queues songs that aren't downloaded or queued yet. */
    fun enqueue(songs: List<MusicItem.Song>) {
        scope.launch {
            val have = withContext(io) { q.all().executeAsList().map { it.video_id }.toSet() }
            songs.filter { it.videoId !in have && it.videoId !in _active.value }.forEach { s ->
                _active.update { it + (s.videoId to DownloadProgress(s, null)) }
                queue.send(s)
            }
        }
    }

    suspend fun remove(videoId: String) = withContext(io) {
        q.get(videoId).executeAsOneOrNull()?.let { LocalFiles.delete(it.path) }
        q.remove(videoId)
    }

    suspend fun removeAll() = withContext(io) {
        q.all().executeAsList().forEach { LocalFiles.delete(it.path) }
        q.removeAll()
    }

    /** A playable local stream for [videoId], or null if it isn't downloaded (or the file is gone). */
    suspend fun localStream(videoId: String): ResolvedStream? = withContext(io) {
        val row = q.get(videoId).executeAsOneOrNull() ?: return@withContext null
        if (!LocalFiles.exists(row.path)) { q.remove(videoId); return@withContext null }
        ResolvedStream(
            videoId = videoId, url = "file://${row.path}", itag = 0, mimeType = if (row.path.endsWith(".webm")) "audio/webm" else "audio/mp4",
            bitrate = 0, client = "download", headers = emptyMap(), expiresAtMs = Long.MAX_VALUE, loudnessDb = null, title = null, artist = null,
        )
    }

    private suspend fun download(song: MusicItem.Song) {
        try {
            val stream = when (val r = resolve(song.videoId)) {
                is ResolveResult.Success -> r.stream
                is ResolveResult.Failure -> throw IllegalStateException(if (r.needsSignIn) "\"${song.title}\" needs sign-in, so it can't be downloaded." else "Couldn't get \"${song.title}\" from YouTube Music.")
            }
            val ext = if (stream.mimeType.contains("webm")) "webm" else "m4a"
            val path = "$dir/${song.videoId}.$ext"
            val tmp = "$path.part"
            LocalFiles.delete(tmp)
            var start = 0L
            var total = -1L
            while (total < 0 || start < total) {
                val end = start + CHUNK - 1
                val res = http.get(stream.url) {
                    stream.headers.forEach { (k, v) -> header(k, v) }
                    header(HttpHeaders.Range, "bytes=$start-$end")
                }
                if (!res.status.isSuccess()) throw IllegalStateException("The download of \"${song.title}\" was refused (HTTP ${res.status.value}). Try again later.")
                val bytes = res.bodyAsBytes()
                if (bytes.isEmpty()) break
                // "bytes 0-1048575/3456789" gives the full size.
                total = res.headers[HttpHeaders.ContentRange]?.substringAfterLast('/')?.toLongOrNull() ?: (start + bytes.size)
                withContext(io) { LocalFiles.append(tmp, bytes) }
                start += bytes.size
                _active.update { it + (song.videoId to DownloadProgress(song, (start.toFloat() / total).coerceIn(0f, 1f))) }
            }
            withContext(io) {
                LocalFiles.delete(path)
                if (!LocalFiles.rename(tmp, path)) throw IllegalStateException("Couldn't save \"${song.title}\". Check free storage.")
                q.put(song.videoId, GuestJson.encodeToString(MusicItem.Song.serializer(), song), path, LocalFiles.size(path), now())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            _errors.value = e.message
        } catch (e: Exception) {
            _errors.value = "Couldn't download \"${song.title}\". Check your connection and try again."
        } finally {
            _active.update { it - song.videoId }
        }
    }

    fun clearError() { _errors.value = null }

    private fun decode(json: String) = runCatching { GuestJson.decodeFromString(MusicItem.Song.serializer(), json) }.getOrNull()

    private companion object { const val CHUNK = 1_048_576L }
}
