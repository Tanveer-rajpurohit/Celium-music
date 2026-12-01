package app.celium.music.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.ui.components.ListHeader
import app.celium.music.ui.components.TopBar
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Space

/** A mix or a shelf's full list: header with collage, Play / Shuffle, songs with ⋮ and swipe. */
@Composable
fun SongListScreen(
    list: SongList,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onPlay: (List<MusicItem.Song>, Int) -> Unit,
    onShuffle: (List<MusicItem.Song>) -> Unit,
    onMore: (MusicItem) -> Unit,
    onSwipePlayNext: (MusicItem) -> Unit,
    onDownloadAll: (List<MusicItem.Song>) -> Unit = {},
) {
    val songs = list.songs
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        item { TopBar(onBack) }
        item {
            ListHeader(
                list.title, list.subtitle, songs.mapNotNull { it.thumbnailUrl }.distinct(),
                onPlay = if (songs.isEmpty()) null else ({ onPlay(songs, 0) }),
                onShuffle = if (songs.isEmpty()) null else ({ onShuffle(songs) }),
                onDownload = if (songs.isEmpty()) null else ({ onDownloadAll(songs) }),
            )
        }
        if (songs.isEmpty()) item { BasicText("No songs here yet.", Modifier.padding(Space.m), style = CeliumType.Body.copy(color = CeliumColors.TextSecondary)) }
        itemsIndexed(songs, key = { i, s -> "$i:${s.videoId}" }) { i, s ->
            Row(Modifier.padding(horizontal = Space.m)) { SongRow(s, { onPlay(songs, i) }, onLongPress = onMore, onSwipeRight = onSwipePlayNext) }
        }
    }
}
