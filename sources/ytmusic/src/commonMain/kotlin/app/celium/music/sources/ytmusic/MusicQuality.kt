package app.celium.music.sources.ytmusic

/** Keeps the default feed and autoplay to real music (F121): official releases, no re-upload noise. */
object MusicQuality {
    private val NOISE = Regex(
        """#shorts|\bshorts?\b|\breaction\b|\breacts?\b|slowed|reverb|sped[\s-]?up|nightcore|8d audio|\bmeme\b|\bprank\b|whatsapp status|\bstatus video\b|\bringtone\b|\bbass boosted\b|\b1 hour\b|\b10 hours?\b|\bedit audio\b""",
        RegexOption.IGNORE_CASE,
    )

    /** Compilations and alternate versions: fine in search, not in the default feed or autoplay. */
    private val NOT_A_SINGLE_SONG = Regex(
        """\b(mashup|jukebox|non[\s-]?stop|nonstop|full album|songs? collection|collection|back to back|all songs|skit|lo-?fi|remix|medley|audio jukebox)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun isGoodMusic(song: MusicItem.Song): Boolean =
        song.isOfficial && !NOISE.containsMatchIn(song.title) && !NOT_A_SINGLE_SONG.containsMatchIn(song.title)
}
