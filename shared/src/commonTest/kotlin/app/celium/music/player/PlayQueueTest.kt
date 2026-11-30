package app.celium.music.player

import app.celium.music.sources.ytmusic.MusicItem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertNull

class PlayQueueTest {
    private fun s(id: String) = MusicItem.Song(id, id, emptyList(), thumbnailUrl = null)
    private val abc = PlayQueue().start(listOf(s("a"), s("b"), s("c")))
    private fun PlayQueue.ids() = entries.map { it.song.videoId }

    @Test fun startAndNext() {
        assertEquals("a", abc.current?.song?.videoId)
        assertEquals("b", abc.next(userAction = true)?.current?.song?.videoId)
        assertNull(abc.copy(index = 2).next(userAction = false))
    }

    @Test fun playNextInsertsAfterCurrent() = assertEquals(listOf("a", "x", "b", "c"), abc.playNext(s("x")).ids())

    @Test fun addAppends() = assertEquals(listOf("a", "b", "c", "x"), abc.add(listOf(s("x"))).ids())

    @Test fun removeKeepsCurrent() {
        val q = abc.copy(index = 1).remove(abc.entries[0].id)
        assertEquals(listOf("b", "c"), q.ids())
        assertEquals("b", q.current?.song?.videoId)
        assertEquals(q, q.remove(q.current!!.id)) // can't remove the playing song
    }

    @Test fun undoRemovePutsEntryBack() {
        val q = abc.copy(index = 1)
        val removed = q.entries[2]
        val after = q.remove(removed.id).restoreEntry(removed, 2)
        assertEquals(listOf("a", "b", "c"), after.ids())
        assertEquals("b", after.current?.song?.videoId)
        val first = q.entries[0]
        val back = q.remove(first.id).restoreEntry(first, 0)
        assertEquals("b", back.current?.song?.videoId, "index shifts back when restoring before current")
    }

    @Test fun moveReorders() {
        val q = abc.move(abc.entries[2].id, 1)
        assertEquals(listOf("a", "c", "b"), q.ids())
        assertEquals("a", q.current?.song?.videoId)
    }

    @Test fun repeatModes() {
        val end = abc.copy(index = 2)
        assertEquals("a", end.withRepeat(RepeatMode.All).next(false)?.current?.song?.videoId)
        val one = abc.withRepeat(RepeatMode.One)
        assertEquals("a", one.next(userAction = false)?.current?.song?.videoId)
        assertEquals("b", one.next(userAction = true)?.current?.song?.videoId) // Next button still skips
    }

    @Test fun shuffleKeepsCurrentAndRestores() {
        val big = PlayQueue().start((1..20).map { s("$it") }, start = 3)
        val sh = big.setShuffle(true, Random(42))
        assertEquals("4", sh.current?.song?.videoId)
        assertEquals(0, sh.index, "the playing song leads the shuffled list")
        // Songs that came before the current one are shuffled into what's next too.
        assertTrue(listOf("1", "2", "3").all { it in sh.upNext.map { e -> e.song.videoId } })
        assertEquals(big.ids().toSet(), sh.ids().toSet())
        assertEquals(big.ids(), sh.setShuffle(false).ids())
    }

    @Test fun shuffledRepeatAllReshufflesAtEnd() {
        val q = PlayQueue().start((1..10).map { s("$it") }).setShuffle(true, Random(1)).withRepeat(RepeatMode.All)
        val atEnd = q.copy(index = q.entries.lastIndex)
        val again = atEnd.next(userAction = false, random = Random(7))!!
        assertEquals(0, again.index)
        assertEquals(q.ids().toSet(), again.ids().toSet())
        kotlin.test.assertNotEquals(atEnd.current?.id, again.current?.id, "doesn't replay the last song first")
    }

    @Test fun previousAtStart() {
        assertNull(abc.previous())
        assertEquals("c", abc.withRepeat(RepeatMode.All).previous()?.current?.song?.videoId)
    }
}
