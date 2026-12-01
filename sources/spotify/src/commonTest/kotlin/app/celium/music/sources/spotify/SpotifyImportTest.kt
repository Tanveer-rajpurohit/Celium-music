package app.celium.music.sources.spotify

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SpotifyImportTest {
    @Test fun parsesLinks() {
        assertEquals("playlist" to "37i9dQZF1DXcBWIGoYBM5M", SpotifyImport.parseLink("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc"))
        assertEquals("album" to "4aawyAB9vmqN3uQ7FjRGTy", SpotifyImport.parseLink("https://open.spotify.com/intl-de/album/4aawyAB9vmqN3uQ7FjRGTy"))
        assertEquals("playlist" to "37i9dQZF1DX0XUsuxWHRQd", SpotifyImport.parseLink("spotify:playlist:37i9dQZF1DX0XUsuxWHRQd"))
        assertNull(SpotifyImport.parseLink("https://open.spotify.com/track/xyz"))
    }

    @Test fun parsesEmbedTrackList() {
        val html = """<html><script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":{"name":"Punjabi 101","trackList":[{"uri":"spotify:track:1","title":"295","subtitle":"Sidhu Moose Wala","duration":270000},{"title":"Softly","subtitle":"Karan Aujla, Ikky","duration":180000}]}}}}}}</script></html>"""
        val list = SpotifyImport.parseEmbed(html)!!
        assertEquals("Punjabi 101", list.name)
        assertEquals(listOf(SpotifyTrack("295", "Sidhu Moose Wala", 270000), SpotifyTrack("Softly", "Karan Aujla, Ikky", 180000)), list.tracks)
    }

    @Test fun pageWithoutDataGivesNull() = assertNull(SpotifyImport.parseEmbed("<html>no data</html>"))
}
