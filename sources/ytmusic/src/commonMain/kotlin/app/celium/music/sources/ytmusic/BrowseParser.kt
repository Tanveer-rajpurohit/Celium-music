package app.celium.music.sources.ytmusic

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Turns InnerTube browse/search JSON into [BrowsePage]s. Lenient on purpose: YouTube changes
 * renderers often, so unknown shapes are skipped instead of failing the whole page.
 */
object BrowseParser {

    fun parsePage(json: String): BrowsePage = parsePage(GuestJson.parseToJsonElement(json).obj)

    fun parsePage(root: JsonObject?): BrowsePage {
        val contents = root["contents"].obj
        val sections = buildList {
            // Home / explore / charts / new releases / moods.
            contents["singleColumnBrowseResultsRenderer"]["tabs"].arr.forEach { tab ->
                addAll(tab["tabRenderer"]["content"]["sectionListRenderer"]["contents"].arr)
            }
            // Albums and playlists: header on the left, tracks in secondaryContents.
            contents["twoColumnBrowseResultsRenderer"].obj?.let { two ->
                two["tabs"].arr.forEach { tab -> addAll(tab["tabRenderer"]["content"]["sectionListRenderer"]["contents"].arr) }
                addAll(two["secondaryContents"]["sectionListRenderer"]["contents"].arr)
            }
            // Search results.
            contents["tabbedSearchResultsRenderer"]["tabs"].arr.forEach { tab ->
                addAll(tab["tabRenderer"]["content"]["sectionListRenderer"]["contents"].arr)
            }
        }
        val header = findHeader(root, sections)
        // Long playlists come in pages; the first token is inside the track shelf.
        val playlistShelf = sections.firstNotNullOfOrNull { it["musicPlaylistShelfRenderer"].obj ?: it["musicShelfRenderer"].obj }
        return BrowsePage(
            continuation = playlistShelf?.let { continuationIn(it) },
            title = header?.first,
            subtitle = header?.second,
            thumbnailUrl = header?.third,
            shelves = mergeResultSections(sections.mapNotNull { parseSection(it.obj) }).filter { it.items.isNotEmpty() },
        )
    }

    /**
     * Next page of a long playlist: items and the token for the page after (null at the end).
     * Handles both response shapes YouTube Music uses.
     */
    fun parseContinuation(json: String): Pair<List<MusicItem>, String?> {
        val root = GuestJson.parseToJsonElement(json).obj
        val old = root["continuationContents"]["musicPlaylistShelfContinuation"].obj ?: root["continuationContents"]["musicShelfContinuation"].obj
            ?: root["continuationContents"]["gridContinuation"].obj // library grids (account lane)
        val items = (old?.get("contents") ?: old?.get("items"))?.arr
            ?: root["onResponseReceivedActions"].arr.flatMap { it["appendContinuationItemsAction"]["continuationItems"].arr }
        val next = (old ?: root?.get("onResponseReceivedActions"))?.let { continuationIn(it) }
        return items.mapNotNull { parseItem(it.obj) } to next
    }

    /** First continuation token anywhere under [e] (new: continuationCommand.token, old: nextContinuationData). */
    internal fun continuationIn(e: JsonElement?): String? = when (e) {
        is JsonObject -> e["continuationCommand"]["token"].str ?: e["nextContinuationData"]["continuation"].str
            ?: e.values.firstNotNullOfOrNull { continuationIn(it) }
        is JsonArray -> e.firstNotNullOfOrNull { continuationIn(it) }
        else -> null
    }

    private fun findHeader(root: JsonObject?, sections: List<JsonElement>): Triple<String?, String?, String?>? {
        val candidates = sections.mapNotNull { it["musicResponsiveHeaderRenderer"].obj } +
            listOfNotNull(root["header"]["musicImmersiveHeaderRenderer"].obj, root["header"]["musicVisualHeaderRenderer"].obj, root["header"]["musicDetailHeaderRenderer"].obj)
        val h = candidates.firstOrNull() ?: return null
        val title = h["title"].runsText()
        val subtitle = listOf(h["straplineTextOne"].runsText(), h["subtitle"].runsText()).filter { !it.isNullOrBlank() }.joinToString(" · ").ifBlank { null }
        val thumb = bestThumb(h["thumbnail"]) ?: bestThumb(h["foregroundThumbnail"])
        return Triple(title, subtitle, thumb)
    }

    private fun parseSection(section: JsonObject?): Shelf? {
        section ?: return null
        section["musicCarouselShelfRenderer"].obj?.let { s ->
            val header = s["header"]["musicCarouselShelfBasicHeaderRenderer"]
            val title = header["title"].runsText().orEmpty()
            val more = header["moreContentButton"]["buttonRenderer"]["navigationEndpoint"]["browseEndpoint"].browseRef()
                ?: header["title"]["runs"].arr.firstOrNull()["navigationEndpoint"]["browseEndpoint"].browseRef()
            val items = s["contents"].arr.mapNotNull { parseItem(it.obj) }
            val layout = if (items.all { it is MusicItem.Song } && s["contents"].arr.firstOrNull()?.obj?.containsKey("musicResponsiveListItemRenderer") == true) ShelfLayout.Grid else ShelfLayout.Carousel
            return Shelf(title, items, if (items.all { it is MusicItem.Mood }) ShelfLayout.Grid else layout, more)
        }
        section["musicShelfRenderer"].obj?.let { s ->
            return Shelf(s["title"].runsText().orEmpty(), s["contents"].arr.mapNotNull { parseItem(it.obj) }, ShelfLayout.List)
        }
        section["musicPlaylistShelfRenderer"].obj?.let { s ->
            return Shelf("", s["contents"].arr.mapNotNull { parseItem(it.obj) }, ShelfLayout.List)
        }
        section["gridRenderer"].obj?.let { s ->
            val title = s["header"]["gridHeaderRenderer"]["title"].runsText().orEmpty()
            val items = s["items"].arr.mapNotNull { parseItem(it.obj) }
            return Shelf(title, items, ShelfLayout.Grid)
        }
        section["itemSectionRenderer"].obj?.let { s ->
            // Search wraps each result in its own section; mergeResultSections joins them.
            return Shelf(RESULTS, s["contents"].arr.mapNotNull { parseItem(it.obj) }, ShelfLayout.List)
        }
        section["musicCardShelfRenderer"].obj?.let { card ->
            // Search "top result" card.
            val item = parseCard(card) ?: return null
            val more = card["contents"].arr.mapNotNull { parseItem(it.obj) }
            return Shelf("Top result", listOf(item) + more, ShelfLayout.List)
        }
        return null
    }

    private const val RESULTS = "Results"

    private fun mergeResultSections(shelves: List<Shelf>): List<Shelf> {
        val out = mutableListOf<Shelf>()
        for (s in shelves) {
            val last = out.lastOrNull()
            if (s.title == RESULTS && last?.title == RESULTS) out[out.lastIndex] = last.copy(items = last.items + s.items) else out += s
        }
        return out
    }

    /** Subtitle labels YouTube puts first for non-music results. */
    private val NON_MUSIC_LABELS = setOf("Episode", "Podcast", "Profile")

    fun parseItem(wrapper: JsonObject?): MusicItem? {
        wrapper ?: return null
        wrapper["musicTwoRowItemRenderer"].obj?.let { return parseTwoRow(it) }
        wrapper["musicResponsiveListItemRenderer"].obj?.let { return parseResponsive(it) }
        wrapper["musicNavigationButtonRenderer"].obj?.let { return parseNavButton(it) }
        return null
    }

    private fun parseTwoRow(r: JsonObject): MusicItem? {
        val title = r["title"].runsText() ?: return null
        val subtitleRuns = r["subtitle"]["runs"].arr
        val subtitle = r["subtitle"].runsText().orEmpty()
        val thumb = bestThumb(r["thumbnailRenderer"])
        val explicit = hasExplicitBadge(r["subtitleBadges"])
        val nav = r["navigationEndpoint"]
        nav["watchEndpoint"].obj?.let { w ->
            val videoId = w["videoId"].str ?: return null
            val type = w["watchEndpointMusicSupportedConfigs"]["watchEndpointMusicConfig"]["musicVideoType"].str
            return MusicItem.Song(videoId, title, artistsFrom(subtitleRuns), thumbnailUrl = thumb, isVideo = type != null && type != "MUSIC_VIDEO_TYPE_ATV", isExplicit = explicit, isOfficial = officialFrom(type, subtitleRuns))
        }
        val browse = nav["browseEndpoint"]
        val ref = browse.browseRef() ?: return null
        return when (pageType(browse)) {
            "MUSIC_PAGE_TYPE_ALBUM", "MUSIC_PAGE_TYPE_AUDIOBOOK" -> MusicItem.Album(ref, title, subtitle, thumb, isSingle = subtitle.startsWith("Single") || subtitle.startsWith("EP"), isExplicit = explicit)
            "MUSIC_PAGE_TYPE_PLAYLIST" -> MusicItem.Playlist(ref, title, subtitle, thumb)
            "MUSIC_PAGE_TYPE_ARTIST" -> MusicItem.Artist(ref, title, subtitle, thumb)
            else -> null // podcasts, episodes, unknown
        }
    }

    private fun parseResponsive(r: JsonObject): MusicItem? {
        val columns = r["flexColumns"].arr.map { it["musicResponsiveListItemFlexColumnRenderer"]["text"] }
        val title = columns.getOrNull(0).runsText() ?: return null
        val second = columns.getOrNull(1)["runs"].arr
        val thumb = bestThumb(r["thumbnail"])
        val explicit = hasExplicitBadge(r["badges"])
        if (second.firstOrNull()["text"].str?.trim() in NON_MUSIC_LABELS) return null
        val videoId = r["playlistItemData"]["videoId"].str
            ?: columns.getOrNull(0)["runs"].arr.firstOrNull()["navigationEndpoint"]["watchEndpoint"]["videoId"].str
        if (videoId != null) {
            val type = findMusicVideoType(r)
            val albumRun = (second + columns.drop(2).flatMap { it["runs"].arr }).firstOrNull { pageType(it["navigationEndpoint"]["browseEndpoint"]) == "MUSIC_PAGE_TYPE_ALBUM" }
            val duration = r["fixedColumns"].arr.firstOrNull()["musicResponsiveListItemFixedColumnRenderer"]["text"].runsText()?.let(::parseDuration)
                ?: second.mapNotNull { it["text"].str }.lastOrNull { DURATION.matches(it) }?.let(::parseDuration)
            return MusicItem.Song(
                videoId = videoId,
                title = title,
                artists = artistsFrom(second),
                album = albumRun?.get("navigationEndpoint")?.get("browseEndpoint").browseRef(),
                albumTitle = albumRun?.get("text").str,
                durationSec = duration,
                thumbnailUrl = thumb,
                isVideo = type != null && type != "MUSIC_VIDEO_TYPE_ATV",
                isExplicit = explicit,
                isOfficial = officialFrom(type, second + columns.drop(2).flatMap { it["runs"].arr }),
            )
        }
        val browse = r["navigationEndpoint"]["browseEndpoint"]
        val ref = browse.browseRef() ?: return null
        val subtitle = columns.getOrNull(1).runsText().orEmpty()
        return when (pageType(browse)) {
            "MUSIC_PAGE_TYPE_ARTIST" -> MusicItem.Artist(ref, title, subtitle, thumb)
            "MUSIC_PAGE_TYPE_ALBUM" -> MusicItem.Album(ref, title, subtitle, thumb, isSingle = subtitle.startsWith("Single") || subtitle.startsWith("EP"), isExplicit = explicit)
            "MUSIC_PAGE_TYPE_PLAYLIST" -> MusicItem.Playlist(ref, title, subtitle, thumb)
            else -> null
        }
    }

    private fun parseNavButton(r: JsonObject): MusicItem? {
        val title = r["buttonText"].runsText() ?: return null
        val ref = r["clickCommand"]["browseEndpoint"].browseRef() ?: return null
        if (ref.browseId != "FEmusic_moods_and_genres_category") return null // explore nav buttons, not moods
        val color = r["solid"]["leftStripeColor"].primitive?.longOrNull
        return MusicItem.Mood(ref, title, color)
    }

    private fun parseCard(card: JsonObject): MusicItem? {
        val title = card["title"].runsText() ?: return null
        val thumb = bestThumb(card["thumbnail"])
        val titleNav = card["title"]["runs"].arr.firstOrNull()["navigationEndpoint"]
        titleNav["watchEndpoint"]["videoId"].str?.let { id ->
            val type = titleNav["watchEndpoint"]["watchEndpointMusicSupportedConfigs"]["watchEndpointMusicConfig"]["musicVideoType"].str
            return MusicItem.Song(id, title, artistsFrom(card["subtitle"]["runs"].arr), thumbnailUrl = thumb, isVideo = type != null && type != "MUSIC_VIDEO_TYPE_ATV", isOfficial = officialFrom(type, card["subtitle"]["runs"].arr))
        }
        val browse = titleNav["browseEndpoint"]
        val ref = browse.browseRef() ?: return null
        val subtitle = card["subtitle"].runsText().orEmpty()
        return when (pageType(browse)) {
            "MUSIC_PAGE_TYPE_ARTIST" -> MusicItem.Artist(ref, title, subtitle, thumb)
            "MUSIC_PAGE_TYPE_ALBUM" -> MusicItem.Album(ref, title, subtitle, thumb)
            "MUSIC_PAGE_TYPE_PLAYLIST" -> MusicItem.Playlist(ref, title, subtitle, thumb)
            else -> null
        }
    }

    /** ATV/OMV are official; UGC is a user upload; otherwise trust a link to a real artist page. */
    internal fun officialFrom(videoType: String?, runs: List<JsonElement>): Boolean = when (videoType) {
        "MUSIC_VIDEO_TYPE_ATV", "MUSIC_VIDEO_TYPE_OMV", "MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC" -> true
        "MUSIC_VIDEO_TYPE_UGC", "MUSIC_VIDEO_TYPE_PODCAST_EPISODE" -> false
        else -> runs.any { pageType(it["navigationEndpoint"]["browseEndpoint"]) == "MUSIC_PAGE_TYPE_ARTIST" }
    }

    /** Artists are runs that link to an artist page; falls back to the first plain run before a "•". */
    private fun artistsFrom(runs: List<JsonElement>): List<ArtistRef> {
        val linked = runs.filter { pageType(it["navigationEndpoint"]["browseEndpoint"]).let { t -> t == "MUSIC_PAGE_TYPE_ARTIST" || t == "MUSIC_PAGE_TYPE_USER_CHANNEL" } }
            .mapNotNull { r -> r["text"].str?.let { ArtistRef(it, r["navigationEndpoint"]["browseEndpoint"]["browseId"].str) } }
        if (linked.isNotEmpty()) return linked
        val first = runs.mapNotNull { it["text"].str }.takeWhile { it.trim() != "•" }.joinToString("").trim()
        val skip = setOf("Song", "Video", "Single", "Album", "EP", "Playlist", "Artist")
        return if (first.isEmpty() || first in skip) emptyList() else listOf(ArtistRef(first, null))
    }

    private fun findMusicVideoType(r: JsonObject): String? {
        r["overlay"]["musicItemThumbnailOverlayRenderer"]["content"]["musicPlayButtonRenderer"]["playNavigationEndpoint"]["watchEndpoint"]["watchEndpointMusicSupportedConfigs"]["watchEndpointMusicConfig"]["musicVideoType"].str?.let { return it }
        return r["flexColumns"].arr.firstOrNull()["musicResponsiveListItemFlexColumnRenderer"]["text"]["runs"].arr.firstOrNull()["navigationEndpoint"]["watchEndpoint"]["watchEndpointMusicSupportedConfigs"]["watchEndpointMusicConfig"]["musicVideoType"].str
    }

    private fun hasExplicitBadge(badges: JsonElement?) =
        badges.arr.any { it["musicInlineBadgeRenderer"]["icon"]["iconType"].str == "MUSIC_EXPLICIT_BADGE" }

    private fun pageType(browse: JsonElement?) =
        browse["browseEndpointContextSupportedConfigs"]["browseEndpointContextMusicConfig"]["pageType"].str

    /** Largest thumbnail URL found anywhere under [element]. */
    fun bestThumb(element: JsonElement?): String? {
        val list = findThumbnails(element) ?: return null
        return list.maxByOrNull { (it["width"].primitive?.longOrNull ?: 0) }?.get("url").str
    }

    private fun findThumbnails(e: JsonElement?): JsonArray? = when (e) {
        is JsonObject -> (e["thumbnails"] as? JsonArray) ?: e.values.firstNotNullOfOrNull { findThumbnails(it) }
        else -> null
    }

    private val DURATION = Regex("""^\d{1,2}(:\d{2}){1,2}$""")
    fun parseDuration(text: String): Int? {
        if (!DURATION.matches(text.trim())) return null
        return text.trim().split(':').fold(0) { acc, p -> acc * 60 + p.toInt() }
    }
}

// --- Lenient JSON navigation: any missing step yields null instead of throwing. ---
internal operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)
internal val JsonElement?.obj: JsonObject? get() = this as? JsonObject
internal val JsonElement?.arr: List<JsonElement> get() = (this as? JsonArray) ?: emptyList()
internal val JsonElement?.primitive: JsonPrimitive? get() = this as? JsonPrimitive
internal val JsonElement?.str: String? get() = (this as? JsonPrimitive)?.contentOrNull
internal fun JsonElement?.runsText(): String? =
    this["runs"].arr.mapNotNull { it["text"].str }.joinToString("").ifBlank { null } ?: this["simpleText"].str
internal fun JsonElement?.browseRef(): BrowseRef? = this["browseId"].str?.let { BrowseRef(it, this["params"].str) }
