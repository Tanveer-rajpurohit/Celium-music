package app.celium.music.sources.ytmusic

import kotlinx.serialization.Serializable

/** Link to another YouTube Music page (album, playlist, artist, mood). */
@Serializable
data class BrowseRef(val browseId: String, val params: String? = null)

@Serializable
data class ArtistRef(val name: String, val id: String?)

/** Something shown in a shelf. */
@Serializable
sealed interface MusicItem {
    /** Stable id used for de-duplication across shelves. */
    val key: String
    val title: String
    val thumbnailUrl: String?

    /** A playable track. [isVideo] = music video (OMV/UGC) rather than the audio-track version (ATV). */
    @Serializable
    data class Song(
        val videoId: String,
        override val title: String,
        val artists: List<ArtistRef>,
        val album: BrowseRef? = null,
        val albumTitle: String? = null,
        val durationSec: Int? = null,
        override val thumbnailUrl: String?,
        val isVideo: Boolean = false,
        val isExplicit: Boolean = false,
        /**
         * Official release: YouTube marks it as an album track (ATV) or official video (OMV), or its
         * artist links to a YouTube Music artist page. False for random channel uploads (F121).
         */
        val isOfficial: Boolean = true,
    ) : MusicItem {
        override val key get() = "song:$videoId"
        val artistLine get() = artists.joinToString(", ") { it.name }
    }

    @Serializable
    data class Album(
        val ref: BrowseRef,
        override val title: String,
        val subtitle: String,
        override val thumbnailUrl: String?,
        val isSingle: Boolean = false,
        val isExplicit: Boolean = false,
    ) : MusicItem {
        override val key get() = "album:${ref.browseId}"
    }

    @Serializable
    data class Playlist(
        val ref: BrowseRef,
        override val title: String,
        val subtitle: String,
        override val thumbnailUrl: String?,
    ) : MusicItem {
        override val key get() = "playlist:${ref.browseId}"
    }

    @Serializable
    data class Artist(
        val ref: BrowseRef,
        override val title: String,
        val subtitle: String,
        override val thumbnailUrl: String?,
    ) : MusicItem {
        override val key get() = "artist:${ref.browseId}"
    }

    /** Mood or genre tile. [color] is ARGB from YouTube's stripe colour, when given. */
    @Serializable
    data class Mood(
        val ref: BrowseRef,
        override val title: String,
        val color: Long?,
    ) : MusicItem {
        override val key get() = "mood:${ref.browseId}:${ref.params}"
        override val thumbnailUrl: String? get() = null
    }
}

enum class ShelfLayout { Carousel, List, Grid }

/** A titled row of items as YouTube returned it. [more] links to the full list, if any. */
data class Shelf(
    val title: String,
    val items: List<MusicItem>,
    val layout: ShelfLayout,
    val more: BrowseRef? = null,
)

/** A parsed browse page: header (for albums/playlists/artists) plus shelves. */
data class BrowsePage(
    val title: String?,
    val subtitle: String?,
    val thumbnailUrl: String?,
    val shelves: List<Shelf>,
    /** Token for the next page of a long playlist, if there is one. */
    val continuation: String? = null,
)
