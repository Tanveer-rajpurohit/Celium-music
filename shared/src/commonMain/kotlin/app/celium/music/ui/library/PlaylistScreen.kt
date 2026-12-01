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
import app.celium.music.data.LibraryRepository
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.ListHeader
import app.celium.music.ui.components.SheetAction
import app.celium.music.ui.components.TopBar
import app.celium.music.ui.home.SongRow
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Space

/**
 * A local playlist (F079). ⋮ at the top renames or deletes it. Songs: swipe right = Play next,
 * swipe left = Remove from playlist (with Undo), ⋮ for everything else.
 */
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
    onMore: (MusicItem.Song, List<SheetAction>) -> Unit,
    onMenu: (String, List<SheetAction>) -> Unit,
    onSwipePlayNext: (MusicItem) -> Unit,
    onShuffle: (List<MusicItem.Song>) -> Unit = {},
    onDownloadAll: (List<MusicItem.Song>) -> Unit = {},
) {
    val title by library.playlistTitle(playlistId).collectAsState(null)
    val tracks by library.tracks(playlistId).collectAsState(emptyList())
    val name = title.orEmpty()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        item {
            TopBar(onBack, onMore = {
                onMenu(name, listOf(
                    SheetAction(Icon.Edit, "Rename") { onRename(name) },
                    SheetAction(Icon.Trash, "Delete playlist", destructive = true, onClick = onDelete),
                ))
            })
        }
        item {
            ListHeader(
                name, "${tracks.size} ${if (tracks.size == 1) "song" else "songs"}", tracks.mapNotNull { it.thumbnailUrl }.distinct(),
                onPlay = if (tracks.isEmpty()) null else ({ onPlay(tracks, 0) }),
                onShuffle = if (tracks.isEmpty()) null else ({ onShuffle(tracks) }),
                onDownload = if (tracks.isEmpty()) null else ({ onDownloadAll(tracks) }),
            )
        }
        if (tracks.isEmpty()) item {
            BasicText("This playlist is empty. Tap ⋮ on any song and choose Add to playlist.", Modifier.padding(Space.m), style = CeliumType.Body.copy(color = CeliumColors.TextSecondary))
        }
        itemsIndexed(tracks, key = { i, s -> "$i:${s.videoId}" }) { i, s ->
            Row(Modifier.padding(horizontal = Space.m)) {
                SongRow(
                    s, { onPlay(tracks, i) },
                    onLongPress = { onMore(s, listOf(SheetAction(Icon.Trash, "Remove from playlist", destructive = true) { onRemoveTrack(tracks, i) })) },
                    onSwipeRight = onSwipePlayNext,
                    onSwipeLeft = { onRemoveTrack(tracks, i) },
                )
            }
        }
    }
}
