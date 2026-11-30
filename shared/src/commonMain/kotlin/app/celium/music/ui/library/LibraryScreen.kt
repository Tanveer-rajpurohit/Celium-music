package app.celium.music.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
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
    onImport: () -> Unit = {},
    onOpenStats: () -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(LibraryTab.Playlists) }
    val playlists by library.playlists.collectAsState(emptyList())
    val liked by library.liked.collectAsState(emptyList())
    val history by library.history.collectAsState(emptyList())
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.s)) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = Space.m), verticalAlignment = Alignment.CenterVertically) {
                BasicText("Library", Modifier.weight(1f).semantics { heading() }, style = CeliumType.Display)
                app.celium.music.ui.components.GlassCircleButton(app.celium.music.ui.components.Icon.Settings, "Settings", onOpenSettings)
            }
        }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                LibraryTab.entries.forEach { t ->
                    ActionButton(
                        t.label,
                        Modifier.semantics { selected = t == tab },
                        icon = when (t) { LibraryTab.Playlists -> app.celium.music.ui.components.Icon.Queue; LibraryTab.Liked -> app.celium.music.ui.components.Icon.Heart; LibraryTab.History -> app.celium.music.ui.components.Icon.Timer },
                        style = if (t == tab) app.celium.music.ui.components.ButtonStyle.Accent else app.celium.music.ui.components.ButtonStyle.Glass,
                    ) { tab = t }
                }
            }
        }
        when (tab) {
            LibraryTab.Playlists -> {
                item { Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    ActionButton("New playlist", icon = app.celium.music.ui.components.Icon.Plus, onClick = onNewPlaylist)
                    ActionButton("Import from link", icon = app.celium.music.ui.components.Icon.Share, style = app.celium.music.ui.components.ButtonStyle.Glass, onClick = onImport)
                    ActionButton("Your stats", icon = app.celium.music.ui.components.Icon.Sparkle, style = app.celium.music.ui.components.ButtonStyle.Glass, onClick = onOpenStats)
                } }
                if (playlists.isEmpty()) item { Empty("No playlists yet. Create one, or long-press any song and choose Add to playlist.") }
                items(playlists, key = { it.id }) { pl ->
                    Row(
                        Modifier.padding(horizontal = Space.m).fillMaxWidth().clip(RoundedCornerShape(Radius.s)).clickable(role = Role.Button) { onOpenPlaylist(pl) }
                            .padding(vertical = Space.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.foundation.layout.Box(
                            Modifier.size(Size.thumbSmall + Space.s).clip(RoundedCornerShape(Radius.s))
                                .background(androidx.compose.ui.graphics.Brush.linearGradient(app.celium.music.ui.components.bloomColors(pl.title))),
                            contentAlignment = Alignment.Center,
                        ) { app.celium.music.ui.components.LineIcon(app.celium.music.ui.components.Icon.Queue, size = 22.dp, color = androidx.compose.ui.graphics.Color.White) }
                        Column(Modifier.padding(start = Space.m).weight(1f)) {
                            BasicText(pl.title, style = CeliumType.Body)
                            BasicText("${pl.trackCount} ${if (pl.trackCount == 1L) "song" else "songs"}", style = CeliumType.Caption)
                        }
                        app.celium.music.ui.components.LineIcon(app.celium.music.ui.components.Icon.ChevronRight, size = 18.dp, color = CeliumColors.TextSecondary)
                    }
                }
            }
            LibraryTab.Liked -> {
                if (liked.isEmpty()) item { Empty("Songs you like show up here. Tap ⋮ on a song or Like in the player.") }
                else item { Row(Modifier.fillMaxWidth().padding(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                    ActionButton("Play", Modifier.weight(1f), icon = app.celium.music.ui.components.Icon.Play, primary = true) { onPlay(liked, 0) }
                    ActionButton("Shuffle", Modifier.weight(1f), icon = app.celium.music.ui.components.Icon.Shuffle) { onShuffle(liked) }
                } }
                items(liked, key = { "l" + it.videoId }) { s ->
                    Row(Modifier.padding(horizontal = Space.m)) {
                        SongRow(s, { onPlay(liked, liked.indexOf(s)) }, onLongPress = onLongPress, onSwipeRight = onSwipePlayNext, onSwipeLeft = { onUnlike(s) }, leftLabel = "Unlike")
                    }
                }
            }
            LibraryTab.History -> {
                if (history.isEmpty()) item { Empty("Songs you play show up here.") }
                else item { Row(Modifier.padding(horizontal = Space.m)) { ActionButton("Clear history", icon = app.celium.music.ui.components.Icon.Trash, style = app.celium.music.ui.components.ButtonStyle.Glass, onClick = onClearHistory) } }
                val byDay = history.groupBy { dayLabel(it.startedAt) }
                byDay.forEach { (day, plays) ->
                    item { BasicText(day, Modifier.padding(horizontal = Space.m, vertical = Space.s).semantics { heading() }, style = CeliumType.Headline) }
                    items(plays, key = { "h" + it.startedAt + it.song.videoId }) { r ->
                        Row(Modifier.padding(horizontal = Space.m), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f)) { SongRow(r.song, { onPlay(listOf(r.song), 0) }, onLongPress = onLongPress, onSwipeRight = onSwipePlayNext) }
                            if (r.skippedEarly) BasicText("Skipped", Modifier.padding(start = Space.s), style = CeliumType.Caption)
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
