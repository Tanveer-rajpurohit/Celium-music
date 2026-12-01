package app.celium.music.sources.ytmusic

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll

import kotlinx.coroutines.sync.withLock

/** A music language the user can pick (F123). [seedArtists] are well-known artists used to build mixes. */
data class MusicLanguage(val code: String, val label: String, val seedArtists: List<String>, val moreArtists: List<String> = emptyList(), val native: String = label) {
    /** Artists suggested in onboarding (F123/F033). */
    val suggested get() = (seedArtists + moreArtists).distinct()
}

object Languages {
    val ALL = listOf(
        MusicLanguage("hi", "Hindi", listOf("Arijit Singh", "Shreya Ghoshal", "Pritam", "Vishal Mishra", "Jubin Nautiyal", "Atif Aslam", "Sachin-Jigar", "Neha Kakkar"), listOf("Badshah", "KING", "Anuv Jain", "Prateek Kuhad", "Seedhe Maut", "Divine", "Raftaar", "Talwiinder"), native = "हिन्दी"),
        MusicLanguage("pa", "Punjabi", listOf("Diljit Dosanjh", "Karan Aujla", "AP Dhillon", "Sidhu Moose Wala", "Shubh", "Guru Randhawa", "Ammy Virk"), listOf("Arjan Dhillon", "Jassa Dhillon", "Gurinder Gill", "Shinda Kahlon", "Imran Khan", "Babbu Maan"), native = "ਪੰਜਾਬੀ"),
        MusicLanguage("en", "English", listOf("Taylor Swift", "The Weeknd", "Ed Sheeran", "Dua Lipa", "Billie Eilish", "Bruno Mars", "Coldplay", "Sabrina Carpenter"), listOf("Drake", "Travis Scott", "Kendrick Lamar", "SZA", "Post Malone", "Arctic Monkeys", "Lana Del Rey", "Justin Bieber")),
        MusicLanguage("ta", "Tamil", listOf("Anirudh Ravichander", "A.R. Rahman", "Sid Sriram", "Yuvan Shankar Raja", "Harris Jayaraj"), native = "தமிழ்"),
        MusicLanguage("te", "Telugu", listOf("Devi Sri Prasad", "Thaman S", "Sid Sriram", "Anurag Kulkarni", "Mangli"), native = "తెలుగు"),
        MusicLanguage("bn", "Bengali", listOf("Anupam Roy", "Arijit Singh", "Shreya Ghoshal", "Nachiketa Chakraborty"), native = "বাংলা"),
        MusicLanguage("mr", "Marathi", listOf("Ajay-Atul", "Avadhoot Gupte", "Shankar Mahadevan"), native = "मराठी"),
        MusicLanguage("es", "Spanish", listOf("Bad Bunny", "Karol G", "Shakira", "Peso Pluma", "Rosalía"), native = "Español"),
        MusicLanguage("ko", "K-pop", listOf("BTS", "BLACKPINK", "NewJeans", "Stray Kids", "SEVENTEEN"), native = "한국어"),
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

    private val pages = mutableMapOf<String, BrowsePage>()
    private val pageLock = kotlinx.coroutines.sync.Mutex()

    /** An artist's page, fetched once per app session (mixes, related artists and releases share it). */
    suspend fun artistPage(name: String): BrowsePage? {
        val id = artistId(name) ?: return null
        pageLock.withLock { pages[id] }?.let { return it }
        val page = runCatchingNonCancel { browse(BrowseRef(id)) }.getOrNull() ?: return null
        pageLock.withLock { pages[id] = page }
        return page
    }

    /** Official studio songs credited to [name], from their page. */
    suspend fun songsOf(name: String, max: Int = 10): List<MusicItem.Song> {
        val page = artistPage(name) ?: return emptyList()
        return page.shelves
            .filterNot { it.title.contains("live", ignoreCase = true) } // studio versions, not live sets
            .flatMap { it.items }.filterIsInstance<MusicItem.Song>()
            .filter { MusicQuality.isGoodMusic(it) && !it.title.contains("live", ignoreCase = true) }
            // Only songs that credit the artist (artist pages also list other people's videos).
            .filter { s -> s.artists.any { it.name.equals(name, ignoreCase = true) } }
            .distinctBy { it.videoId }
            .take(max)
    }

    /** "Fans might also like": artists shown on [name]'s page. */
    suspend fun related(name: String): List<MusicItem.Artist> =
        artistPage(name)?.shelves.orEmpty().flatMap { it.items }.filterIsInstance<MusicItem.Artist>()
            .filterNot { it.title.equals(name, ignoreCase = true) }.distinctBy { it.ref.browseId }

    /** Newest albums and singles from these artists, newest year first ("New from your artists"). */
    suspend fun latestReleases(names: List<String>, max: Int = 16): List<MusicItem.Album> {
        val all = parallel(names) { n -> artistPage(n)?.shelves.orEmpty().flatMap { it.items }.filterIsInstance<MusicItem.Album>() }
        return all.distinctBy { it.ref.browseId }.sortedByDescending { yearOf(it.subtitle) ?: 0 }.take(max)
    }

    /** Songs of an artist we already have the page link for (no search needed). */
    suspend fun songsOfArtist(a: MusicItem.Artist, max: Int = 6): List<MusicItem.Song> {
        ids.put(a.title, a.ref.browseId)
        return songsOf(a.title, max)
    }

    /** Songs by artists related to [name] (for "Because you like {name}"). */
    suspend fun becauseYouLike(name: String, size: Int = 20): List<MusicItem.Song> {
        val others = related(name).take(4)
        val songs = parallel(others) { a ->
            // Related artists come with their id; remember it so their page isn't searched for.
            ids.put(a.title, a.ref.browseId)
            songsOf(a.title, 6)
        }
        return DefaultFeed.limitArtistRuns(interleave(songs.groupBy { it.artists.firstOrNull()?.name })).take(size)
    }

    private suspend fun mixFor(seeds: List<String>, size: Int): List<MusicItem.Song> {
        val songs = parallel(seeds) { songsOf(it) }
        val interleaved = interleave(songs.groupBy { it.artists.firstOrNull()?.name })
        return DefaultFeed.limitArtistRuns(DefaultFeed.capPerArtist(interleaved.distinctBy { it.videoId }, 4)).take(size)
    }

    /** Fetches every artist at once (not one after another) and keeps the input order. */
    private suspend fun <A, T> parallel(items: List<A>, block: suspend (A) -> List<T>): List<T> =
        kotlinx.coroutines.coroutineScope { items.map { async { block(it) } }.awaitAll().flatten() }

    /** Looks up (and caches) an artist id by name through guest search. */
    suspend fun artistId(name: String): String? {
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

private val YEAR = Regex("""\b(19|20)\d{2}\b""")

/** Release year from a subtitle like "Single • 2024", or null. */
fun yearOf(subtitle: String): Int? = YEAR.findAll(subtitle).lastOrNull()?.value?.toIntOrNull()
