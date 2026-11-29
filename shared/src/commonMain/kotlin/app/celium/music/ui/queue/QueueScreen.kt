package app.celium.music.ui.queue

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.celium.music.player.PlaybackController
import app.celium.music.player.QueueOrigin
import app.celium.music.player.RepeatMode
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.home.SongRow
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Space

/** Queue: now playing + up next (F020). Drag to reorder comes with the full player (F023). */
@Composable
fun QueueScreen(playback: PlaybackController, onBack: () -> Unit, contentPadding: PaddingValues, onRemoved: (String, () -> Unit) -> Unit = { _, _ -> }) {
    val np by playback.nowPlaying.collectAsStateWithLifecycle()
    val queue = np?.queue
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.s)) {
        item {
            Row(Modifier.padding(horizontal = Space.m), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                ActionButton("‹ Back", onClick = onBack)
                BasicText("Queue", Modifier.semantics { heading() }, style = CeliumType.Title)
            }
        }
        if (queue == null || queue.isEmpty) {
            item { BasicText("Nothing in your queue yet. Play a song to start.", Modifier.padding(Space.m), style = CeliumType.Body) }
            return@LazyColumn
        }
        item {
            Row(Modifier.padding(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                ActionButton(if (queue.shuffled) "Shuffle: on" else "Shuffle: off") { playback.setShuffle(!queue.shuffled) }
                ActionButton(
                    when (queue.repeat) { RepeatMode.Off -> "Repeat: off"; RepeatMode.All -> "Repeat: all"; RepeatMode.One -> "Repeat: one" },
                ) { playback.setRepeat(RepeatMode.entries[(queue.repeat.ordinal + 1) % RepeatMode.entries.size]) }
            }
        }
        queue.current?.let { cur ->
            item { BasicText("Now playing", Modifier.padding(horizontal = Space.m).semantics { heading() }, style = CeliumType.Headline) }
            item {
                Row(Modifier.padding(horizontal = Space.m).fillMaxWidth().clip(RoundedCornerShape(Radius.s)).background(CeliumColors.Surface)) {
                    SongRow(cur.song, onItem = {})
                }
            }
        }
        item { BasicText("Up next", Modifier.padding(horizontal = Space.m, vertical = Space.s).semantics { heading() }, style = CeliumType.Headline) }
        if (queue.upNext.isEmpty()) item { BasicText("Similar songs will play when this one ends.", Modifier.padding(horizontal = Space.m), style = CeliumType.Caption) }
        itemsIndexed(queue.upNext, key = { _, e -> e.id }) { i, e ->
            val absolute = queue.index + 1 + i
            Row(Modifier.padding(horizontal = Space.m).animateItem(), verticalAlignment = Alignment.CenterVertically) {
                val remove = { playback.remove(e.id)?.let { undo -> onRemoved("Removed from queue", undo) }; Unit }
                Row(Modifier.weight(1f)) { SongRow(e.song, onItem = { playback.jumpTo(e.id) }, onSwipeLeft = remove) }
                if (e.origin == QueueOrigin.Autoplay) BasicText("Autoplay", Modifier.padding(horizontal = Space.s), style = CeliumType.Caption)
                if (i > 0) app.celium.music.ui.components.GlassCircleButton(app.celium.music.ui.components.Icon.Up, "Move ${e.song.title} up", { playback.move(e.id, absolute - 1) }, size = 40.dp)
                if (i < queue.upNext.lastIndex) app.celium.music.ui.components.GlassCircleButton(app.celium.music.ui.components.Icon.Down, "Move ${e.song.title} down", { playback.move(e.id, absolute + 1) }, size = 40.dp)
                app.celium.music.ui.components.GlassCircleButton(app.celium.music.ui.components.Icon.Close, "Remove ${e.song.title}", remove, size = 40.dp)
            }
        }
    }
}
