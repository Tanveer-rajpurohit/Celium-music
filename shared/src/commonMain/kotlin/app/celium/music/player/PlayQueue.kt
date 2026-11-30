package app.celium.music.player

import app.celium.music.sources.ytmusic.MusicItem
import kotlin.random.Random

enum class RepeatMode { Off, All, One }

/** Where a queue entry came from (shown in the queue, and used by recommendations later). */
/**
 * Where a queue entry came from. [Radio] = a station started from one song (feed, search):
 * it keeps refilling with related songs. [Autoplay] = suggestions added after a list ends.
 */
enum class QueueOrigin { User, Album, Autoplay, Radio }

data class QueueEntry(val id: Long, val song: MusicItem.Song, val origin: QueueOrigin)

/**
 * Immutable play queue (F019–F022). [index] points at the current entry. Shuffle keeps the current
 * song in place and randomises only what comes after it; turning it off restores the original order.
 */
data class PlayQueue(
    val entries: List<QueueEntry> = emptyList(),
    val index: Int = -1,
    val repeat: RepeatMode = RepeatMode.Off,
    val shuffled: Boolean = false,
    private val unshuffled: List<QueueEntry>? = null,
    private val nextId: Long = 1,
) {
    val current: QueueEntry? get() = entries.getOrNull(index)
    val upNext: List<QueueEntry> get() = if (index < 0) entries else entries.drop(index + 1)
    val isEmpty get() = entries.isEmpty()

    /** Replace the queue with [songs] and start at [start]. */
    fun start(songs: List<MusicItem.Song>, start: Int = 0, origin: QueueOrigin = QueueOrigin.User): PlayQueue {
        var id = nextId
        val list = songs.map { QueueEntry(id++, it, origin) }
        return copy(entries = list, index = start.coerceIn(0, (list.size - 1).coerceAtLeast(0)), shuffled = false, unshuffled = null, nextId = id)
    }

    fun playNext(song: MusicItem.Song): PlayQueue {
        if (isEmpty) return start(listOf(song))
        val e = QueueEntry(nextId, song, QueueOrigin.User)
        return copy(entries = entries.toMutableList().apply { add(index + 1, e) }, nextId = nextId + 1, unshuffled = unshuffled?.plus(e))
    }

    fun add(songs: List<MusicItem.Song>, origin: QueueOrigin = QueueOrigin.User): PlayQueue {
        if (isEmpty) return start(songs, 0, origin)
        var id = nextId
        val added = songs.map { QueueEntry(id++, it, origin) }
        return copy(entries = entries + added, nextId = id, unshuffled = unshuffled?.plus(added))
    }

    fun remove(id: Long): PlayQueue {
        val at = entries.indexOfFirst { it.id == id }
        if (at < 0 || at == index) return this // the playing song is removed with stop(), not here
        val newIndex = if (at < index) index - 1 else index
        return copy(entries = entries.filterNot { it.id == id }, index = newIndex, unshuffled = unshuffled?.filterNot { it.id == id })
    }

    /** Puts a removed entry back where it was (Undo). */
    fun restoreEntry(entry: QueueEntry, at: Int): PlayQueue {
        if (entries.any { it.id == entry.id }) return this
        val pos = at.coerceIn(0, entries.size)
        val list = entries.toMutableList().apply { add(pos, entry) }
        return copy(entries = list, index = if (pos <= index) index + 1 else index)
    }

    /** Move an upcoming entry to position [to] (absolute index). The current song stays current. */
    fun move(id: Long, to: Int): PlayQueue {
        val from = entries.indexOfFirst { it.id == id }
        if (from < 0) return this
        val list = entries.toMutableList()
        val e = list.removeAt(from)
        val target = to.coerceIn(0, list.size)
        list.add(target, e)
        val cur = current?.id
        return copy(entries = list, index = list.indexOfFirst { it.id == cur })
    }

    fun jumpTo(id: Long): PlayQueue = entries.indexOfFirst { it.id == id }.let { if (it < 0) this else copy(index = it) }

    /** Next entry for "song ended" (respects repeat one) or for the Next button ([userAction] skips repeat one). */
    fun next(userAction: Boolean, random: Random = Random.Default): PlayQueue? = when {
        isEmpty -> null
        repeat == RepeatMode.One && !userAction -> this
        index + 1 < entries.size -> copy(index = index + 1)
        repeat == RepeatMode.All && shuffled -> reshuffled(random)
        repeat == RepeatMode.All -> copy(index = 0)
        else -> null
    }

    /** End of a shuffled repeat-all queue: a fresh random order, not starting with the song just played. */
    private fun reshuffled(random: Random): PlayQueue {
        val last = current
        var order = SmartShuffle.spread(entries, random) { it.song.artists.firstOrNull()?.name }
        if (order.size > 1 && order.first().id == last?.id) order = order.drop(1) + order.first()
        return copy(entries = order, index = 0, unshuffled = unshuffled ?: entries)
    }

    /**
     * Swaps the upcoming suggestions for [songs], keeping songs the user queued themselves
     * (Play next / Add to queue) in front of them.
     */
    fun replaceUpcoming(songs: List<MusicItem.Song>, origin: QueueOrigin): PlayQueue {
        if (isEmpty) return this
        var id = nextId
        val kept = upNext.filter { it.origin == QueueOrigin.User }
        val fresh = songs.map { QueueEntry(id++, it, origin) }
        return copy(entries = entries.take(index + 1) + kept + fresh, nextId = id, unshuffled = null)
    }

    /** Marks the queue as shuffled without reordering (the songs were already shuffled). */
    fun setShuffleFlag(): PlayQueue = copy(shuffled = true)

    fun previous(): PlayQueue? = if (index > 0) copy(index = index - 1) else if (repeat == RepeatMode.All && entries.isNotEmpty()) copy(index = entries.lastIndex) else null

    fun withRepeat(mode: RepeatMode) = copy(repeat = mode)

    fun setShuffle(on: Boolean, random: Random = Random.Default): PlayQueue {
        if (on == shuffled || isEmpty) return copy(shuffled = on)
        return if (on) {
            // The whole list is shuffled (not just what's left after the current song); the current
            // song keeps playing and becomes the first entry.
            val cur = entries[index]
            val others = entries.filterIndexed { i, _ -> i != index }
            copy(entries = listOf(cur) + SmartShuffle.spread(others, random) { it.song.artists.firstOrNull()?.name }, index = 0, shuffled = true, unshuffled = entries)
        } else {
            val original = unshuffled ?: entries
            val cur = current?.id
            copy(entries = original, index = original.indexOfFirst { it.id == cur }, shuffled = false, unshuffled = null)
        }
    }

    companion object {
        /** "Previous" restarts the song when more than this much has played (F019 step 4). */
        const val RESTART_THRESHOLD_MS = 3_000L
    }
}
