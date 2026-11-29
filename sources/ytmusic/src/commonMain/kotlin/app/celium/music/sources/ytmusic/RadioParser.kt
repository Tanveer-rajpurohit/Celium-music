package app.celium.music.sources.ytmusic

/** Parses the `next` (watch queue / radio) response into songs, dropping things that aren't music. */
object RadioParser {
    private val COMPILATION = Regex("""\b(mashup|jukebox|non[\s-]?stop|full album|nonstop|back to back|all songs)\b""", RegexOption.IGNORE_CASE)
    private const val MAX_SONG_SEC = 10 * 60

    fun parse(json: String): List<MusicItem.Song> {
        val root = GuestJson.parseToJsonElement(json)
        val panel = root["contents"]["singleColumnMusicWatchNextResultsRenderer"]["tabbedRenderer"]["watchNextTabbedResultsRenderer"]["tabs"]
            .arr.firstOrNull()["tabRenderer"]["content"]["musicQueueRenderer"]["content"]["playlistPanelRenderer"]
        return panel["contents"].arr.mapNotNull { item ->
            val r = item["playlistPanelVideoRenderer"] ?: item["playlistPanelVideoWrapperRenderer"]["primaryRenderer"]["playlistPanelVideoRenderer"] ?: return@mapNotNull null
            val videoId = r["videoId"].str ?: return@mapNotNull null
            val title = r["title"].runsText() ?: return@mapNotNull null
            val type = r["navigationEndpoint"]["watchEndpoint"]["watchEndpointMusicSupportedConfigs"]["watchEndpointMusicConfig"]["musicVideoType"].str
            if (type == "MUSIC_VIDEO_TYPE_PODCAST_EPISODE") return@mapNotNull null
            val byline = r["longBylineText"]["runs"].arr
            val artists = byline.filter {
                val t = it["navigationEndpoint"]["browseEndpoint"]["browseEndpointContextSupportedConfigs"]["browseEndpointContextMusicConfig"]["pageType"].str
                t == "MUSIC_PAGE_TYPE_ARTIST" || t == "MUSIC_PAGE_TYPE_USER_CHANNEL"
            }.mapNotNull { run -> run["text"].str?.let { ArtistRef(it, run["navigationEndpoint"]["browseEndpoint"]["browseId"].str) } }
                .ifEmpty { byline.firstOrNull()["text"].str?.let { listOf(ArtistRef(it, null)) }.orEmpty() }
            val album = byline.firstOrNull {
                it["navigationEndpoint"]["browseEndpoint"]["browseEndpointContextSupportedConfigs"]["browseEndpointContextMusicConfig"]["pageType"].str == "MUSIC_PAGE_TYPE_ALBUM"
            }
            MusicItem.Song(
                videoId = videoId,
                title = title,
                artists = artists,
                album = album?.get("navigationEndpoint")?.get("browseEndpoint").browseRef(),
                albumTitle = album?.get("text").str,
                durationSec = r["lengthText"].runsText()?.let(BrowseParser::parseDuration),
                thumbnailUrl = BrowseParser.bestThumb(r["thumbnail"]),
                isVideo = type != null && type != "MUSIC_VIDEO_TYPE_ATV",
                isOfficial = BrowseParser.officialFrom(type, byline),
            )
        }
    }

    /** True for single official songs we're happy to autoplay: not uploads, mixes or compilations. */
    fun isAutoplayable(song: MusicItem.Song): Boolean =
        (song.durationSec == null || song.durationSec <= MAX_SONG_SEC) && !COMPILATION.containsMatchIn(song.title) && MusicQuality.isGoodMusic(song)
}
