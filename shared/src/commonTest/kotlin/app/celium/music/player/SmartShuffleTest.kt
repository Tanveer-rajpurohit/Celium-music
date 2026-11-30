package app.celium.music.player

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SmartShuffleTest {
    @Test fun keepsEverySongOnce() {
        val items = (1..30).map { "a${it % 4}:$it" }
        val out = SmartShuffle.spread(items, Random(1)) { it.substringBefore(':') }
        assertEquals(items.sorted(), out.sorted())
    }

    @Test fun spreadsArtistsSoNoneRepeatBackToBack() {
        repeat(20) { seed ->
            val items = (1..6).map { "A:$it" } + (1..6).map { "B:$it" } + (1..6).map { "C:$it" }
            val out = SmartShuffle.spread(items, Random(seed)) { it.substringBefore(':') }
            val repeats = out.zipWithNext().count { (x, y) -> x.substringBefore(':') == y.substringBefore(':') }
            assertEquals(0, repeats, "seed $seed: $out")
        }
    }

    @Test fun orderDiffersBetweenShuffles() {
        val items = (1..20).map { "x$it:$it" }
        val a = SmartShuffle.spread(items, Random(1)) { it.substringBefore(':') }
        val b = SmartShuffle.spread(items, Random(2)) { it.substringBefore(':') }
        assertTrue(a != b)
    }
}
