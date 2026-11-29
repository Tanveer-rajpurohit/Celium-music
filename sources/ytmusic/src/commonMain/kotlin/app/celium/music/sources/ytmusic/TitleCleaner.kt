package app.celium.music.sources.ytmusic

/**
 * Display-only cleanup of video titles ("Song (Official Music Video)" -> "Song").
 * The original title is never changed in data; ids and matching use the raw values.
 */
object TitleCleaner {
    private val NOISE = Regex(
        """\s*[(\[【「『][^)\]】」』]*(official|video|audio|lyric|visuali[sz]er|mv|4k|hd|remaster)[^)\]】」』]*[)\]】」』]""",
        RegexOption.IGNORE_CASE,
    )
    private val PIPE_TAIL = Regex("""\s*\|\s*(official|lyric|visuali[sz]er|full video|video song|audio)\b.*$""", RegexOption.IGNORE_CASE)
    private val TRAILING = Regex("""\s*[-–|]\s*$""")

    fun clean(title: String): String {
        val out = TRAILING.replace(PIPE_TAIL.replace(NOISE.replace(title, ""), ""), "").trim()
        return out.ifBlank { title }
    }
}
