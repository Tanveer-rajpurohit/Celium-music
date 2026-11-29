package app.celium.music.ui.color

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ArtColorsTest {
    private fun argb(r: Int, g: Int, b: Int) = (0xff shl 24) or (r shl 16) or (g shl 8) or b

    @Test fun purpleArtGivesPurple() {
        // Mostly lavender/purple like the "Udi Udi" cover, with white border pixels.
        val px = IntArray(576) { i -> if (i % 7 == 0) argb(255, 255, 255) else argb(120, 90, 200) }
        val c = assertNotNull(extractArtColors(px))
        assertTrue(c.primary.blue > c.primary.green && c.primary.red > c.primary.green, "expected purple, got ${c.primary}")
    }

    @Test fun greyArtStillGivesColours() {
        val px = IntArray(576) { argb(128, 128, 128) }
        assertNotNull(extractArtColors(px))
    }

    @Test fun twoHueArtFindsBoth() {
        val px = IntArray(576) { i -> if (i < 400) argb(230, 120, 40) else argb(40, 150, 220) }
        val c = assertNotNull(extractArtColors(px))
        assertTrue(c.primary.red > c.primary.blue, "orange first")
        assertTrue(c.secondary.blue > c.secondary.red, "blue second")
    }
}
