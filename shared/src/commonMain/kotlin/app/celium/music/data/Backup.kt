package app.celium.music.data

import app.celium.music.sources.ytmusic.MusicItem
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Saves / opens a text file where the user chooses (system picker on Android, a dialog on desktop). */
interface FilePorter {
    /** Saves [text]; returns where it went (for the message), or null if the user cancelled. */
    suspend fun save(suggestedName: String, text: String): String?
    /** Lets the user pick a file; returns its text, or null if cancelled. */
    suspend fun open(): String?
}

@Serializable
data class BackupPlaylist(val title: String, val tracks: List<MusicItem.Song>)

@Serializable
data class BackupPlay(val song: MusicItem.Song, val startedAt: Long, val msPlayed: Long, val completed: Boolean)

/** Everything Sona keeps on the device, as one JSON file. Tokens are never included. */
@Serializable
data class BackupFile(
    val app: String = "Sona",
    val version: Int = 1,
    val createdAt: Long,
    val liked: List<MusicItem.Song> = emptyList(),
    val playlists: List<BackupPlaylist> = emptyList(),
    val history: List<BackupPlay> = emptyList(),
    val settings: Map<String, String> = emptyMap(),
)

data class RestoreResult(val liked: Int, val playlists: Int, val plays: Int)

/** Export / import of likes, playlists, history and settings (no account, no cloud). */
class BackupManager(private val library: LibraryRepository, private val settings: SettingsStore, private val now: () -> Long) {
    suspend fun export(includeSettings: Boolean = true): String {
        val playlists = library.playlists.first().map { BackupPlaylist(it.title, library.tracks(it.id).first()) }
        val history = library.playsSince(0).map { BackupPlay(it.song, it.startedAt, it.msPlayed, it.completed) }
        val values = if (!includeSettings) emptyMap() else SETTING_KEYS.mapNotNull { k -> settings.get(k)?.let { k to it } }.toMap()
        return JSON.encodeToString(BackupFile.serializer(), BackupFile(createdAt = now(), liked = library.liked.first(), playlists = playlists, history = history, settings = values))
    }

    /**
     * Restores a backup. [replace] = wipe likes, playlists and history first; otherwise merge
     * (likes added, playlists with the same name skipped, plays already present skipped).
     */
    suspend fun import(text: String, replace: Boolean, includeSettings: Boolean = true): RestoreResult {
        val file = try { JSON.decodeFromString(BackupFile.serializer(), text) } catch (e: kotlinx.serialization.SerializationException) {
            throw IllegalArgumentException("That file isn't a Sona backup.")
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("That file isn't a Sona backup.")
        }
        if (file.app != "Sona") throw IllegalArgumentException("That file isn't a Sona backup.")
        if (replace) {
            library.liked.first().forEach { library.setLiked(it, false) }
            library.playlists.first().forEach { library.delete(it.id) }
            library.clearHistory()
        }
        val likedNow = library.liked.first().map { it.videoId }.toSet()
        val newLikes = file.liked.filter { it.videoId !in likedNow }
        // Oldest first so "liked at" order is kept.
        newLikes.reversed().forEach { library.setLiked(it, true) }
        val existing = library.playlists.first().map { it.title.lowercase() }.toSet()
        var addedPlaylists = 0
        file.playlists.filter { it.title.lowercase() !in existing }.forEach { pl ->
            val id = library.createPlaylist(pl.title)
            library.setTracks(id, pl.tracks)
            addedPlaylists++
        }
        val have = library.playsSince(0).map { it.song.videoId to it.startedAt }.toSet()
        val plays = file.history.filter { (it.song.videoId to it.startedAt) !in have }
        plays.forEach { library.recordPlay(it.song, it.startedAt, it.msPlayed, it.completed, "import") }
        if (includeSettings) file.settings.filterKeys { it in SETTING_KEYS }.forEach { (k, v) -> settings.put(k, v) }
        return RestoreResult(newLikes.size, addedPlaylists, plays.size)
    }

    companion object {
        private val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        /** Settings that travel in a backup. Tokens and caches are deliberately left out. */
        val SETTING_KEYS = listOf(
            "languages", "favourite_artists", "region", "recent_searches", "not_interested",
            "quality_wifi", "quality_mobile", "normalize", "autoplay", "speed", "skip_silence", "equalizer", "bass_boost", "fade_ms",
            "ui_theme", "ui_accent", "ui_dynamic_accent", "ui_glass", "ui_player_bg", "ui_font", "ui_grain", "ui_reduce_motion", "ui_swipe", "ui_lyrics_scale", "ui_breathing_art",
            "onboarding_done",
        )
    }
}
