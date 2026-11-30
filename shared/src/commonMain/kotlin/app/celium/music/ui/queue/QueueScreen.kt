package app.celium.music.ui.queue

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.celium.music.player.PlaybackController
import app.celium.music.player.QueueEntry
import app.celium.music.player.QueueOrigin
import app.celium.music.player.RepeatMode
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.components.Artwork
import app.celium.music.ui.components.ButtonStyle
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.SheetAction
import app.celium.music.ui.components.TopBar
import app.celium.music.ui.components.glassCard
import app.celium.music.ui.home.SongRow
import app.celium.music.ui.home.displayTitle
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Space

/**
 * Queue (F020): now playing with Like / Add to playlist, shuffle and repeat toggles, then the
 * songs you queued and the autoplay songs. Each row has a ⋮ menu (move, remove, add to playlist);
 * swipe right plays it next, swipe left removes it (with Undo).
 */
@Composable
fun QueueScreen(
    playback: PlaybackController,
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    liked: Boolean,
    onToggleLike: (MusicItem.Song) -> Unit,
    onAddToPlaylist: (MusicItem.Song) -> Unit,
    onMore: (MusicItem.Song, List<SheetAction>) -> Unit,
    onRemoved: (String, () -> Unit) -> Unit = { _, _ -> },
) {
    val np by playback.nowPlaying.collectAsStateWithLifecycle()
    val queue = np?.queue
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        item { TopBar(onBack) }
        item { app.celium.music.ui.components.ScreenTitle("Up next", Modifier.padding(horizontal = Space.m)) }
        if (queue == null || queue.isEmpty) {
            item { BasicText("Nothing in your queue yet. Play a song to start.", Modifier.padding(Space.m), style = CeliumType.Body.copy(color = CeliumColors.TextSecondary)) }
            return@LazyColumn
        }
        queue.current?.let { cur ->
            item {
                Column(
                    Modifier.padding(Space.m).fillMaxWidth().then(Modifier.glassCard()).padding(Space.m),
                    verticalArrangement = Arrangement.spacedBy(Space.m),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        app.celium.music.ui.components.GradedArt(cur.song.thumbnailUrl, Modifier.size(64.dp), RoundedCornerShape(Radius.m), sizePx = 200)
                        Column(Modifier.padding(start = Space.m).weight(1f)) {
                            BasicText("NOW PLAYING", style = CeliumType.Caption)
                            BasicText(displayTitle(cur.song), style = CeliumType.Headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            BasicText(cur.song.artistLine, style = CeliumType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        ActionButton("Add to playlist", Modifier.weight(1f), icon = Icon.PlaylistAdd, style = ButtonStyle.Accent) { onAddToPlaylist(cur.song) }
                        ActionButton(if (liked) "Liked" else "Like", icon = if (liked) Icon.HeartFilled else Icon.Heart, style = ButtonStyle.Glass) { onToggleLike(cur.song) }
                    }
                }
            }
        }
        item {
            Row(Modifier.padding(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                ActionButton("Shuffle", icon = Icon.Shuffle, style = if (queue.shuffled) ButtonStyle.Accent else ButtonStyle.Glass) { playback.setShuffle(!queue.shuffled) }
                ActionButton(
                    when (queue.repeat) { RepeatMode.Off -> "Repeat"; RepeatMode.All -> "Repeat all"; RepeatMode.One -> "Repeat one" },
                    icon = Icon.Repeat,
                    style = if (queue.repeat != RepeatMode.Off) ButtonStyle.Accent else ButtonStyle.Glass,
                ) { playback.setRepeat(RepeatMode.entries[(queue.repeat.ordinal + 1) % RepeatMode.entries.size]) }
            }
        }
        val queued = queue.upNext.filter { it.origin != QueueOrigin.Autoplay }
        val auto = queue.upNext.filter { it.origin == QueueOrigin.Autoplay }
        if (queue.upNext.isEmpty()) item {
            BasicText("Similar songs will play when this one ends.", Modifier.padding(Space.m), style = CeliumType.Caption)
        }
        section("Up next", queued, queue.index, queue.upNext, playback, onMore, onRemoved)
        section("Autoplay · similar songs", auto, queue.index, queue.upNext, playback, onMore, onRemoved)
    }
}

private fun LazyListScope.section(
    title: String,
    entries: List<QueueEntry>,
    currentIndex: Int,
    upNext: List<QueueEntry>,
    playback: PlaybackController,
    onMore: (MusicItem.Song, List<SheetAction>) -> Unit,
    onRemoved: (String, () -> Unit) -> Unit,
) {
    if (entries.isEmpty()) return
    item(key = "h:$title") { BasicText(title, Modifier.padding(horizontal = Space.m, vertical = Space.s).semantics { heading() }, style = CeliumType.Headline) }
    itemsIndexed(entries, key = { _, e -> e.id }) { _, e ->
        val pos = upNext.indexOf(e)
        val absolute = currentIndex + 1 + pos
        val remove = { playback.remove(e.id)?.let { undo -> onRemoved("Removed from queue", undo) }; Unit }
        val extras = buildList {
            if (pos > 0) add(SheetAction(Icon.Up, "Move up") { playback.move(e.id, absolute - 1) })
            if (pos < upNext.lastIndex) add(SheetAction(Icon.Down, "Move down") { playback.move(e.id, absolute + 1) })
            add(SheetAction(Icon.Trash, "Remove from queue", destructive = true, onClick = remove))
        }
        Row(Modifier.padding(horizontal = Space.m).animateItem()) {
            SongRow(
                e.song,
                onItem = { playback.jumpTo(e.id) },
                onLongPress = { onMore(e.song, extras) },
                onSwipeRight = { playback.move(e.id, currentIndex + 1) },
                onSwipeLeft = remove,
            )
        }
    }
}
