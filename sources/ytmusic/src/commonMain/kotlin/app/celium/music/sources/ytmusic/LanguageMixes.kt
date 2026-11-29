package app.celium.music.sources.ytmusic

/** A music language the user can pick (F123). [seedArtists] are well-known artists used to build mixes. */
data class MusicLanguage(val code: String, val label: String, val seedArtists: List<String>)

object Languages {
    val ALL = listOf(
        MusicLanguage("hi", "Hindi", listOf("Arijit Singh", "Shreya Ghoshal", "Pritam", "Vishal Mishra", "Jubin Nautiyal", "Atif Aslam", "Sachin-Jigar", "Neha Kakkar")),
        MusicLanguage("pa", "Punjabi", listOf("Diljit Dosanjh", "Karan Aujla", "AP Dhillon", "Sidhu Moose Wala", "Shubh", "Guru Randhawa", "Ammy Virk")),
        MusicLanguage("en", "English", listOf("Taylor Swift", "The Weeknd", "Ed Sheeran", "Dua Lipa", "Billie Eilish", "Bruno Mars", "Coldplay", "Sabrina Carpenter")),
        MusicLanguage("ta", "Tamil", listOf("Anirudh Ravichander", "A.R. Rahman", "Sid Sriram", "Yuvan Shankar Raja", "Harris Jayaraj")),
        MusicLanguage("te", "Telugu", listOf("Devi Sri Prasad", "Thaman S", "Sid Sriram", "Anurag Kulkarni", "Mangli")),
        MusicLanguage("bn", "Bengali", listOf("Anupam Roy", "Arijit Singh", "Shreya Ghoshal", "Nachiketa Chakraborty")),
        MusicLanguage("mr", "Marathi", listOf("Ajay-Atul", "Avadhoot Gupte", "Shankar Mahadevan")),
        MusicLanguage("es", "Spanish", listOf("Bad Bunny", "Karol G", "Shakira", "Peso Pluma", "Rosalía")),
        MusicLanguage("ko", "K-pop", listOf("BTS", "BLACKPINK", "NewJeans", "Stray Kids", "SEVENTEEN")),
    )

    fun byCode(code: String) = ALL.firstOrNull { it.code == code }

    /** Starting languages when the user hasn't picked any. */
    fun defaultsFor(region: String): List<MusicLanguage> = when (region.uppercase()) {
        "IN" -> listOf("hi", "pa", "en")
        "PK" -> listOf("hi", "pa", "en")
        "ES", "MX", "AR", "CO", "CL", "PE" -> listOf("es", "en")
        "KR" -> listOf("ko", "en")
        else -> listOf("en")
    }.mapNotNull(::byCode)
}

/** Remembers artist name -> YouTube Music artist id so seeds are looked up once. */
interface ArtistIdCache {
    suspend fun get(name: String): String?
    suspend fun put(name: String, id: String)
}

/**
 * Builds "{Language} hits" mixes from seed artists' pages (official songs only).
 * Artist pages are reliable even from networks where YouTube's own feed is poor.
 */
class LanguageMixes(
    private val browse: suspend (BrowseRef) -> BrowsePage,
    private val search: suspend (String) -> BrowsePage,
    private val ids: ArtistIdCache,
    /** Which seed artists to use today; rotates so mixes change day to day. */
    private val daySeed: () -> Int,
) {
    suspend fun mix(language: MusicLanguage, artistsPerMix: Int = 4, size: Int = 24): List<MusicItem.Song> {
        val seeds = rotate(language.seedArtists, daySeed()).take(artistsPerMix)
        val songs = seeds.flatMap { name ->
            val id = artistId(name) ?: return@flatMap emptyList()
            val page = runCatchingNonCancel { browse(BrowseRef(id)) }.getOrNull() ?: return@flatMap emptyList()
            page.shelves
                .filterNot { it.title.contains("live", ignoreCase = true) } // studio versions, not live sets
                .flatMap { it.items }.filterIsInstance<MusicItem.Song>()
                .filter { MusicQuality.isGoodMusic(it) && !it.title.contains("live", ignoreCase = true) }
                // Only songs that credit the seed artist (artist pages also list other people's videos).
                .filter { s -> s.artists.any { it.name.equals(name, ignoreCase = true) } }
                .distinctBy { it.videoId }
                .take(10)
        }
        val interleaved = interleave(songs.groupBy { it.artists.firstOrNull()?.name })
        return DefaultFeed.limitArtistRuns(DefaultFeed.capPerArtist(interleaved.distinctBy { it.videoId }, 4)).take(size)
    }

    private suspend fun artistId(name: String): String? {
        ids.get(name)?.let { return it }
        val page = runCatchingNonCancel { search(name) }.getOrNull() ?: return null
        val artist = page.shelves.flatMap { it.items }.filterIsInstance<MusicItem.Artist>()
            .firstOrNull { it.title.equals(name, ignoreCase = true) } ?: return null
        ids.put(name, artist.ref.browseId)
        return artist.ref.browseId
    }

    private fun <T> rotate(list: List<T>, by: Int): List<T> = if (list.isEmpty()) list else (list.indices).map { list[(it + by).mod(list.size)] }

    /** Round-robin across artists so one doesn't fill the start of the mix. */
    private fun interleave(groups: Map<String?, List<MusicItem.Song>>): List<MusicItem.Song> {
        val lists = groups.values.map { it.toMutableList() }
        val out = mutableListOf<MusicItem.Song>()
        while (lists.any { it.isNotEmpty() }) lists.forEach { l -> if (l.isNotEmpty()) out += l.removeAt(0) }
        return out
    }
}
