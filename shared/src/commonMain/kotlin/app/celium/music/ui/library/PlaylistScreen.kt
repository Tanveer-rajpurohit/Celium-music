package app.celium.music.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.celium.music.data.LibraryRepository
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.home.SongRow
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Space

/** A local playlist (F079): play, shuffle, rename, delete, swipe left to remove a song. */
@Composable
fun PlaylistScreen(
    library: LibraryRepository,
    playlistId: Long,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onPlay: (List<MusicItem.Song>, Int) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onRemoveTrack: (List<MusicItem.Song>, Int) -> Unit,
    onLongPress: (MusicItem) -> Unit,
    onSwipePlayNext: (MusicItem) -> Unit,
    onShuffle: (List<MusicItem.Song>) -> Unit = {},
) {
    val title by library.playlistTitle(playlistId).collectAsState(null)
    val tracks by library.tracks(playlistId).collectAsState(emptyList())
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.s)) {
        item { Row(Modifier.padding(horizontal = Space.m)) { ActionButton("‹ Back", onClick = onBack) } }
        item { BasicText(title ?: "", Modifier.padding(horizontal = Space.m).semantics { heading() }, style = CeliumType.Title) }
        item {
            Row(Modifier.padding(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                if (tracks.isNotEmpty()) { ActionButton("Play") { onPlay(tracks, 0) }; ActionButton("Shuffle") { onShuffle(tracks) } }
                ActionButton("Rename") { onRename(title ?: "") }
                ActionButton("Delete", onClick = onDelete)
            }
        }
        if (tracks.isEmpty()) item {
            BasicText("This playlist is empty. Long-press any song and choose Add to playlist.", Modifier.padding(Space.m), style = CeliumType.Body.copy(color = CeliumColors.TextSecondary))
        }
        itemsIndexed(tracks, key = { i, s -> "$i:${s.videoId}" }) { i, s ->
            Row(Modifier.padding(horizontal = Space.m)) {
                SongRow(s, { onPlay(tracks, i) }, index = i + 1, onLongPress = onLongPress, onSwipeRight = onSwipePlayNext, onSwipeLeft = { onRemoveTrack(tracks, i) })
            }
        }
    }
}
