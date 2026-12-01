package app.celium.music.feed

import app.celium.music.data.PlayRecord
import app.celium.music.sources.ytmusic.MusicItem

/** Hour of day (0–23) in the device's time zone. */
expect fun localHourOf(epochMs: Long): Int

/**
 * Spotify-style personal mixes, computed on the device (no server, no other users' data).
 * YouTube Music's "fans also like" links stand in for "people who play X also play Y".
 */
object TasteMixes {
    /**
     * Groups your artists into taste clusters (Daily Mixes). Two artists share a cluster when one
     * lists the other as related, or they share at least two related artists. Order follows [top]
     * (most loved first); at most [max] clusters.
     */
    fun clusters(top: List<String>, related: Map<String, Set<String>>, max: Int = 4): List<List<String>> {
        fun rel(a: String) = related[a].orEmpty().map { it.lowercase() }.toSet()
        val assigned = mutableSetOf<String>()
        val out = mutableListOf<List<String>>()
        for (a in top) {
            if (a in assigned || out.size >= max) continue
            val group = mutableListOf(a); assigned += a
            for (b in top) {
                if (b in assigned) continue
                val near = b.lowercase() in rel(a) || a.lowercase() in rel(b) || (rel(a) intersect rel(b)).size >= 2
                if (near) { group += b; assigned += b }
            }
            out += group
        }
        return out
    }

    /** Daily Mix subtitle: "A, B and more". */
    fun subtitle(artists: List<String>) = when (artists.size) {
        0 -> ""
        1 -> artists[0]
        2 -> "${artists[0]} and ${artists[1]}"
        else -> "${artists[0]}, ${artists[1]} and more"
    }

    /** Songs you usually play around this hour (±2 h), most played first; the time-of-day shelf. */
    fun aroundThisHour(plays: List<PlayRecord>, nowHour: Int, hourOf: (Long) -> Int, size: Int = 20): List<MusicItem.Song> {
        fun near(h: Int) = ((h - nowHour + 24) % 24).let { minOf(it, 24 - it) } <= 2
        return plays.filter { !it.skippedEarly && near(hourOf(it.startedAt)) }
            .groupBy { it.song.videoId }.values.sortedByDescending { it.size }
            .filter { it.size >= 2 }.take(size).map { it.first().song }
    }

    /** "Your morning", "Your evening"… for the time-of-day shelf. */
    fun partOfDay(hour: Int) = when (hour) {
        in 5..11 -> "Your morning"
        in 12..16 -> "Your afternoon"
        in 17..21 -> "Your evening"
        else -> "Late night"
    }

    /** Old favourites you haven't heard in [days] days (Forgotten favourites). */
    fun forgotten(plays: List<PlayRecord>, now: Long, days: Int = 21, size: Int = 20): List<MusicItem.Song> {
        val cutoff = now - days * 86_400_000L
        return plays.groupBy { it.song.videoId }.values
            .filter { ps -> ps.count { it.completed } >= 2 && ps.maxOf { it.startedAt } < cutoff }
            .sortedByDescending { ps -> ps.count { it.completed } }.take(size).map { it.first().song }
    }

    /** Week number since 1970, so Discover Weekly stays the same all week. */
    fun week(now: Long) = (now / (7 * 86_400_000L)).toInt()
}
