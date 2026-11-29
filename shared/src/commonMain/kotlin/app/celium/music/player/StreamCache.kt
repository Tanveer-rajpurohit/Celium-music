package app.celium.music.player

import app.celium.music.sources.ytmusic.ResolvedStream

/** Resolved stream URLs kept until shortly before they expire (F014). In memory for now. */
class StreamCache(private val now: () -> Long, private val maxEntries: Int = 100) {
    private val map = LinkedHashMap<String, ResolvedStream>()

    fun get(videoId: String): ResolvedStream? {
        val s = map[videoId] ?: return null
        if (s.expiresAtMs <= now()) { map.remove(videoId); return null }
        return s
    }

    fun put(stream: ResolvedStream) {
        map.remove(stream.videoId)
        map[stream.videoId] = stream
        while (map.size > maxEntries) map.remove(map.keys.first())
    }

    fun invalidate(videoId: String) { map.remove(videoId) }
}
