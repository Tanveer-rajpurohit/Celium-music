package app.celium.music.recommend

import app.celium.music.data.PlayRecord
import app.celium.music.feed.TasteMixes
import app.celium.music.sources.ytmusic.MusicItem
import kotlin.test.Test
import kotlin.test.assertEquals

class TasteMixesTest {
    @Test fun relatedArtistsShareACluster() {
        val top = listOf("Sidhu Moose Wala", "Arijit Singh", "Karan Aujla", "Shreya Ghoshal", "Drake")
        val related = mapOf(
            "Sidhu Moose Wala" to setOf("Karan Aujla", "Shubh"),
            "Arijit Singh" to setOf("Shreya Ghoshal", "Atif Aslam"),
            "Karan Aujla" to setOf("Shubh", "AP Dhillon"),
            "Drake" to setOf("Future", "21 Savage"),
        )
        assertEquals(listOf(listOf("Sidhu Moose Wala", "Karan Aujla"), listOf("Arijit Singh", "Shreya Ghoshal"), listOf("Drake")), TasteMixes.clusters(top, related))
    }

    @Test fun clustersAreCapped() = assertEquals(2, TasteMixes.clusters(listOf("a", "b", "c"), emptyMap(), max = 2).size)

    @Test fun aroundThisHourUsesNearbyHoursOnly() {
        fun s(id: String) = MusicItem.Song(id, id, emptyList(), thumbnailUrl = null)
        val hour = 3_600_000L
        val plays = listOf(21, 22, 22, 9, 9).mapIndexed { i, h -> PlayRecord(if (h >= 21) s("night") else s("morning"), h * hour + i, 200_000, true, false) }
        assertEquals(listOf("night"), TasteMixes.aroundThisHour(plays, nowHour = 23, hourOf = { ((it / hour) % 24).toInt() }).map { it.videoId })
        assertEquals("Late night", TasteMixes.partOfDay(23))
    }

    @Test fun subtitles() {
        assertEquals("A and B", TasteMixes.subtitle(listOf("A", "B")))
        assertEquals("A, B and more", TasteMixes.subtitle(listOf("A", "B", "C")))
    }
}
