package app.celium.music.sources.lyrics

/** Lyrics providers in fallback order. */
object LyricsProviders {
    val order = listOf("lrclib", "betterlyrics", "kugou")
}
