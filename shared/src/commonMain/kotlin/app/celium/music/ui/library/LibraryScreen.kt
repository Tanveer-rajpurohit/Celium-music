package app.celium.music.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import app.celium.music.data.LibraryRepository
import app.celium.music.data.LocalPlaylist
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.home.SongRow
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space

private enum class LibraryTab(val label: String) { Playlists("Playlists"), Liked("Liked songs"), History("History") }

/** Library (F079–F083): local playlists, liked songs and history, no account needed. */
@Composable
fun LibraryScreen(
    library: LibraryRepository,
    contentPadding: PaddingValues,
    onPlay: (List<MusicItem.Song>, Int) -> Unit,
    onOpenPlaylist: (LocalPlaylist) -> Unit,
    onNewPlaylist: () -> Unit,
    onLongPress: (MusicItem) -> Unit,
    onSwipePlayNext: (MusicItem) -> Unit,
    onUnlike: (MusicItem.Song) -> Unit,
    onClearHistory: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onShuffle: (List<MusicItem.Song>) -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(LibraryTab.Playlists) }
    val playlists by library.playlists.collectAsState(emptyList())
    val liked by library.liked.collectAsState(emptyList())
    val history by library.history.collectAsState(emptyList())
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.s)) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = Space.m), verticalAlignment = Alignment.CenterVertically) {
                BasicText("Library", Modifier.weight(1f).semantics { heading() }, style = CeliumType.Display)
                ActionButton("Settings", onClick = onOpenSettings)
            }
        }
        item {
            Row(Modifier.padding(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                LibraryTab.entries.forEach { t ->
                    BasicText(
                        t.label,
                        Modifier.clip(RoundedCornerShape(Radius.l)).background(if (t == tab) CeliumColors.TextPrimary else CeliumColors.Surface)
                            .clickable(role = Role.Tab) { tab = t }.semantics { selected = t == tab }
                            .heightIn(min = Size.touchTarget).padding(horizontal = Space.m, vertical = Space.s + Space.xs),
                        style = CeliumType.Body.copy(color = if (t == tab) CeliumColors.Background else CeliumColors.TextPrimary),
                    )
                }
            }
        }
        when (tab) {
            LibraryTab.Playlists -> {
                item { Row(Modifier.padding(horizontal = Space.m)) { ActionButton("+ New playlist", onClick = onNewPlaylist) } }
                if (playlists.isEmpty()) item { Empty("No playlists yet. Create one, or long-press any song and choose Add to playlist.") }
                items(playlists, key = { it.id }) { pl ->
                    Column(
                        Modifier.padding(horizontal = Space.m).fillMaxWidth().clip(RoundedCornerShape(Radius.s)).clickable(role = Role.Button) { onOpenPlaylist(pl) }
                            .padding(vertical = Space.s),
                    ) {
                        BasicText(pl.title, style = CeliumType.Body)
                        BasicText("${pl.trackCount} ${if (pl.trackCount == 1L) "song" else "songs"}", style = CeliumType.Caption)
                    }
                }
            }
            LibraryTab.Liked -> {
                if (liked.isEmpty()) item { Empty("Songs you like show up here. Long-press a song or tap Like in the player.") }
                else item { Row(Modifier.padding(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    ActionButton("Play") { onPlay(liked, 0) }; ActionButton("Shuffle") { onShuffle(liked) }
                } }
                items(liked, key = { "l" + it.videoId }) { s ->
                    Row(Modifier.padding(horizontal = Space.m)) {
                        SongRow(s, { onPlay(liked, liked.indexOf(s)) }, onLongPress = onLongPress, onSwipeRight = onSwipePlayNext, onSwipeLeft = { onUnlike(s) }, leftLabel = "Unlike")
                    }
                }
            }
            LibraryTab.History -> {
                if (history.isEmpty()) item { Empty("Songs you play show up here.") }
                else item { Row(Modifier.padding(horizontal = Space.m)) { ActionButton("Clear history", onClick = onClearHistory) } }
                val byDay = history.groupBy { dayLabel(it.startedAt) }
                byDay.forEach { (day, plays) ->
                    item { BasicText(day, Modifier.padding(horizontal = Space.m, vertical = Space.s).semantics { heading() }, style = CeliumType.Headline) }
                    items(plays, key = { "h" + it.startedAt + it.song.videoId }) { r ->
                        Row(Modifier.padding(horizontal = Space.m), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f)) { SongRow(r.song, { onPlay(listOf(r.song), 0) }, onLongPress = onLongPress, onSwipeRight = onSwipePlayNext) }
                            if (r.skippedEarly) BasicText("skipped", Modifier.padding(start = Space.s), style = CeliumType.Caption)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Empty(text: String) = BasicText(text, Modifier.padding(Space.m), style = CeliumType.Body.copy(color = CeliumColors.TextSecondary))

/** "Today", "Yesterday" or a date, from epoch millis (UTC days; fine for grouping). */
private fun dayLabel(ms: Long): String {
    val day = ms / 86_400_000L
    val today = kotlin.time.Clock.System.now().toEpochMilliseconds() / 86_400_000L
    return when (today - day) {
        0L -> "Today"
        1L -> "Yesterday"
        else -> civilDate(day)
    }
}

/** yyyy-mm-dd from days since 1970-01-01 (Howard Hinnant's civil_from_days). */
internal fun civilDate(daysSinceEpoch: Long): String {
    val z = daysSinceEpoch + 719_468
    val era = (if (z >= 0) z else z - 146_096) / 146_097
    val doe = z - era * 146_097
    val yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = if (mp < 10) mp + 3 else mp - 9
    val y = yoe + era * 400 + if (m <= 2) 1 else 0
    return "$y-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
}
