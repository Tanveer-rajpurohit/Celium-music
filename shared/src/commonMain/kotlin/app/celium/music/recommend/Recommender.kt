package app.celium.music.recommend

import app.celium.music.data.PlayRecord
import app.celium.music.sources.ytmusic.DefaultFeed
import app.celium.music.sources.ytmusic.MusicItem
import kotlin.math.exp
import kotlin.math.ln

/**
 * On-device taste model (SPEC §6, F085–F090). Pure functions over local history; no network.
 *
 * Affinity = sum over plays of weight × decay, where
 *   weight: completed +1.0, partial (>30 s) +0.5, early skip −0.7, like +2.0 (once)
 *   decay:  0.5 ^ (age / 30 days)
 */
object Recommender {
    const val HALF_LIFE_DAYS = 30.0
    private const val DAY_MS = 86_400_000.0

    data class Affinity(val artists: Map<String, Double>, val tracks: Map<String, Double>)

    fun decay(ageMs: Long): Double = exp(-ln(2.0) * (ageMs / DAY_MS) / HALF_LIFE_DAYS)

    fun weight(r: PlayRecord): Double = when {
        r.completed -> 1.0
        r.skippedEarly -> -0.7
        else -> 0.5
    }

    fun affinity(plays: List<PlayRecord>, liked: List<MusicItem.Song>, now: Long): Affinity {
        val artists = mutableMapOf<String, Double>()
        val tracks = mutableMapOf<String, Double>()
        for (p in plays) {
            val w = weight(p) * decay(now - p.startedAt)
            tracks.merge(p.song.videoId, w, Double::plus)
            p.song.artists.firstOrNull()?.name?.lowercase()?.let { artists.merge(it, w, Double::plus) }
        }
        for (s in liked) {
            tracks.merge(s.videoId, 2.0, Double::plus)
            s.artists.firstOrNull()?.name?.lowercase()?.let { artists.merge(it, 1.0, Double::plus) }
        }
        return Affinity(artists, tracks)
    }

    /**
     * Personal Quick picks (F086): mixes favourites (high track affinity, not played in the last
     * day) with unplayed candidates from liked artists; about 70% familiar, 30% new.
     */
    fun quickPicks(
        aff: Affinity,
        plays: List<PlayRecord>,
        candidates: List<MusicItem.Song>,
        now: Long,
        size: Int = 16,
    ): List<MusicItem.Song> {
        val recent = plays.filter { now - it.startedAt < DAY_MS }.map { it.song.videoId }.toSet()
        val skipped = plays.filter { it.skippedEarly }.groupingBy { it.song.videoId }.eachCount().filterValues { it >= 2 }.keys
        val known = plays.associateBy { it.song.videoId }.mapValues { it.value.song }
        val familiar = aff.tracks.entries.filter { it.value > 0.3 && it.key !in recent && it.key !in skipped }
            .sortedByDescending { it.value }.mapNotNull { known[it.key] }
        val played = known.keys
        val fresh = candidates.filter { it.videoId !in played }
            .sortedByDescending { c -> aff.artists[c.artists.firstOrNull()?.name?.lowercase()] ?: 0.0 }
        val nFamiliar = (size * 0.7).toInt()
        val mixed = (familiar.take(nFamiliar) + fresh.take(size)).distinctBy { it.videoId }.take(size)
        return DefaultFeed.limitArtistRuns(DefaultFeed.capPerArtist(mixed, 3))
    }

    /** Most played in the last 30 days (F089 "On repeat"). */
    fun onRepeat(plays: List<PlayRecord>, now: Long, size: Int = 20): List<MusicItem.Song> =
        plays.filter { now - it.startedAt < 30 * DAY_MS && !it.skippedEarly }
            .groupBy { it.song.videoId }.entries.sortedByDescending { it.value.size }
            .filter { it.value.size >= 2 }.take(size).map { it.value.first().song }

    /** Old favourites not played for 60+ days (F089 "Rediscover"). */
    fun rediscover(plays: List<PlayRecord>, now: Long, size: Int = 20): List<MusicItem.Song> {
        val byTrack = plays.groupBy { it.song.videoId }
        return byTrack.values.filter { ps -> ps.count { it.completed } >= 3 && ps.maxOf { it.startedAt } < now - 60 * DAY_MS }
            .sortedByDescending { ps -> ps.size }.take(size).map { it.first().song }
    }

    /** Top artists by affinity, for "Because you like X" radios and New for you (F087/F088). */
    fun topArtists(aff: Affinity, n: Int = 5): List<String> = aff.artists.entries.filter { it.value > 0 }.sortedByDescending { it.value }.take(n).map { it.key }
}
