package app.celium.music.player

import kotlin.random.Random

/**
 * Shuffle that feels random to people: songs by the same artist are spread across the list
 * instead of clumping (plain random order often plays one artist twice in a row).
 *
 * Each artist's songs are shuffled, then placed at evenly spaced positions along 0..1 with a
 * random start offset and a little jitter; sorting by position interleaves the artists.
 * Afterwards any remaining back-to-back pair is swapped apart where possible.
 */
object SmartShuffle {
    fun <T> spread(items: List<T>, random: Random = Random.Default, artistOf: (T) -> String?): List<T> {
        if (items.size < 3) return items.shuffled(random)
        val placed = items.withIndex().groupBy { artistOf(it.value)?.lowercase() ?: "#${it.index}" }.values.flatMap { group ->
            val songs = group.map { it.value }.shuffled(random)
            val n = songs.size
            val offset = random.nextDouble() / n
            songs.mapIndexed { i, s ->
                val jitter = (random.nextDouble() - 0.5) * (0.2 / n)
                (offset + i.toDouble() / n + jitter) to s
            }
        }
        val out = placed.sortedBy { it.first }.map { it.second }.toMutableList()
        breakRuns(out, artistOf)
        return out
    }

    /** Swaps a song that repeats the previous artist with the next song by someone else. */
    private fun <T> breakRuns(list: MutableList<T>, artistOf: (T) -> String?) {
        for (i in 1 until list.size) {
            val prev = artistOf(list[i - 1])?.lowercase() ?: continue
            if (artistOf(list[i])?.lowercase() != prev) continue
            val j = (i + 1 until list.size).firstOrNull { artistOf(list[it])?.lowercase() != prev } ?: return
            val t = list[i]; list[i] = list[j]; list[j] = t
        }
    }
}
