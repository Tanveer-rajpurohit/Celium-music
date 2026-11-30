package app.celium.music.recommend

import app.celium.music.data.PlayRecord
import app.celium.music.sources.ytmusic.DefaultFeed
import app.celium.music.sources.ytmusic.MusicItem
import kotlin.math.min
import kotlin.math.tanh

/**
 * Ranks songs for Home and autoplay. Pure and on-device: no network, nothing sent anywhere.
 *
 * score = source weight                        (where the song came from)
 *       + 1.2 · tanh(artist affinity / 3)      (how much you play / like the artist)
 *       + 0.5 · tanh(track affinity / 2)       (familiar favourites)
 *       + 0.8 if the artist is a favourite     (onboarding picks)
 *       + 0.35 · popularity                    (position in its source list)
 *       + 0.35 · daily jitter                  (changes day to day, stable within a day)
 *       − 2.5 if played in the last 24 h       (don't repeat what you just heard)
 *       − 0.9 per early skip (max 3)           (you keep skipping it)
 *       − 1.5 if you mostly skip the artist
 *
 * Then a diversity pass picks greedily, lowering an artist's score each time they're picked,
 * so one artist can't take over a shelf.
 */
object FeedRanker {
    enum class Source(val weight: Double) {
        Favourite(1.0), Radio(0.9), Related(0.8), LanguageMix(0.7), History(0.6), NewRelease(0.6), Chart(0.55), Trending(0.5),
    }

    data class Candidate(val song: MusicItem.Song, val source: Source, val rank: Int = 0, val poolSize: Int = 1)

    data class Profile(
        val affinity: Recommender.Affinity,
        val favourites: Set<String>,
        val recent: Set<String>,
        val skips: Map<String, Int>,
        val day: Int,
        /** "Not interested": `song:{videoId}` and `artist:{name lowercase}` keys. */
        val blocked: Set<String> = emptySet(),
    ) {
        fun isBlocked(s: MusicItem.Song) = "song:${s.videoId}" in blocked || s.artists.any { "artist:${it.name.lowercase()}" in blocked }

        companion object {
            private const val DAY_MS = 86_400_000L

            fun build(plays: List<PlayRecord>, liked: List<MusicItem.Song>, favourites: List<String>, now: Long, blocked: Set<String> = emptySet()) = Profile(
                blocked = blocked,
                affinity = Recommender.affinity(plays, liked, now),
                favourites = favourites.map { it.lowercase() }.toSet(),
                recent = plays.filter { now - it.startedAt < DAY_MS }.map { it.song.videoId }.toSet(),
                skips = plays.filter { it.skippedEarly }.groupingBy { it.song.videoId }.eachCount(),
                day = (now / DAY_MS).toInt(),
            )

            val EMPTY = Profile(Recommender.Affinity(emptyMap(), emptyMap()), emptySet(), emptySet(), emptyMap(), 0)
        }
    }

    fun score(c: Candidate, p: Profile): Double {
        val s = c.song
        val artists = s.artists.map { it.name.lowercase() }
        val lead = artists.firstOrNull()
        val artistAff = lead?.let { p.affinity.artists[it] } ?: 0.0
        val trackAff = p.affinity.tracks[s.videoId] ?: 0.0
        var score = c.source.weight
        score += 1.2 * tanh(artistAff / 3.0)
        score += 0.5 * tanh(trackAff / 2.0)
        if (artists.any { it in p.favourites }) score += 0.8
        if (c.poolSize > 1) score += 0.35 * (1.0 - c.rank.toDouble() / c.poolSize)
        score += 0.35 * jitter(s.videoId, p.day)
        if (s.videoId in p.recent) score -= 2.5
        score -= 0.9 * min(p.skips[s.videoId] ?: 0, 3)
        if (artistAff < -0.5) score -= 1.5
        return score
    }

    /** Best [size] songs, de-duplicated (a song from several sources keeps its best score) and varied. */
    fun rank(candidates: List<Candidate>, p: Profile, size: Int, artistPenalty: Double = 0.7): List<MusicItem.Song> {
        val best = candidates.filterNot { p.isBlocked(it.song) }.groupBy { it.song.videoId }.values.map { group -> group.maxBy { score(it, p) }.let { it.song to score(it, p) } }
        val pool = best.toMutableList()
        val picked = mutableListOf<MusicItem.Song>()
        val perArtist = mutableMapOf<String, Int>()
        while (picked.size < size && pool.isNotEmpty()) {
            val (song, _) = pool.maxBy { (s, sc) -> sc - artistPenalty * (perArtist[lead(s)] ?: 0) }
            pool.removeAll { it.first.videoId == song.videoId }
            picked += song
            perArtist[lead(song)] = (perArtist[lead(song)] ?: 0) + 1
        }
        return DefaultFeed.limitArtistRuns(picked)
    }

    /** Autoplay order: radio candidates re-ranked by taste, recent plays and skips pushed down. */
    fun rankRadio(candidates: List<MusicItem.Song>, p: Profile): List<MusicItem.Song> =
        rank(candidates.mapIndexed { i, s -> Candidate(s, Source.Radio, i, candidates.size) }, p, candidates.size, artistPenalty = 0.4)

    private fun lead(s: MusicItem.Song) = s.artists.firstOrNull()?.name?.lowercase() ?: s.videoId

    /** Stable pseudo-random 0..1 per song and day. */
    internal fun jitter(id: String, day: Int): Double {
        var h = 1125899906842597L
        for (ch in "$id:$day") h = 31 * h + ch.code
        h = h xor (h ushr 33); h *= -0xae502812aa7333L; h = h xor (h ushr 33)
        return ((h ushr 11).toDouble() / (1L shl 53).toDouble())
    }
}
