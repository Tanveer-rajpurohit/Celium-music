package app.celium.music.sources.ytmusic

/** A music language the user can pick (F123). [seedArtists] are well-known artists used to build mixes. */
data class MusicLanguage(val code: String, val label: String, val seedArtists: List<String>, val moreArtists: List<String> = emptyList()) {
    /** Artists suggested in onboarding (F123/F033). */
    val suggested get() = (seedArtists + moreArtists).distinct()
}

object Languages {
    val ALL = listOf(
        MusicLanguage("hi", "Hindi", listOf("Arijit Singh", "Shreya Ghoshal", "Pritam", "Vishal Mishra", "Jubin Nautiyal", "Atif Aslam", "Sachin-Jigar", "Neha Kakkar"), listOf("Badshah", "KING", "Anuv Jain", "Prateek Kuhad", "Seedhe Maut", "Divine", "Raftaar", "Talwiinder")),
        MusicLanguage("pa", "Punjabi", listOf("Diljit Dosanjh", "Karan Aujla", "AP Dhillon", "Sidhu Moose Wala", "Shubh", "Guru Randhawa", "Ammy Virk"), listOf("Arjan Dhillon", "Jassa Dhillon", "Gurinder Gill", "Shinda Kahlon", "Imran Khan", "Babbu Maan")),
        MusicLanguage("en", "English", listOf("Taylor Swift", "The Weeknd", "Ed Sheeran", "Dua Lipa", "Billie Eilish", "Bruno Mars", "Coldplay", "Sabrina Carpenter"), listOf("Drake", "Travis Scott", "Kendrick Lamar", "SZA", "Post Malone", "Arctic Monkeys", "Lana Del Rey", "Justin Bieber")),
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
    suspend fun mix(language: MusicLanguage, artistsPerMix: Int = 4, size: Int = 24): List<MusicItem.Song> =
        mixFor(rotate(language.seedArtists, daySeed()).take(artistsPerMix), size)

    /** "Made for you" from the user's favourite artists (onboarding picks), rotated daily. */
    suspend fun favourites(names: List<String>, size: Int = 24): List<MusicItem.Song> =
        if (names.isEmpty()) emptyList() else mixFor(rotate(names, daySeed()).take(5), size)

    private suspend fun mixFor(seeds: List<String>, size: Int): List<MusicItem.Song> {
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
