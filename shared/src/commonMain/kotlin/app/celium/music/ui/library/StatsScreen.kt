package app.celium.music.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.celium.music.data.LibraryRepository
import app.celium.music.data.PlayRecord
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.components.Artwork
import app.celium.music.ui.components.ButtonStyle
import app.celium.music.ui.components.Glow
import app.celium.music.ui.components.TopBar
import app.celium.music.ui.components.meshGlow
import app.celium.music.ui.home.SongRow
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Space
import kotlin.time.Clock

private enum class Period(val label: String, val days: Long) { Week("7 days", 7), Month("30 days", 30), Year("This year", 365), All("All time", 4000) }

/** Summary of local listening history (F112). Nothing leaves the device. */
data class ListeningStats(val minutes: Long, val plays: Int, val songs: Int, val topArtists: List<Pair<String, Int>>, val topSongs: List<Pair<MusicItem.Song, Int>>, val artFor: Map<String, String?>)

fun listeningStats(plays: List<PlayRecord>): ListeningStats {
    val real = plays.filterNot { it.skippedEarly }
    val byArtist = real.groupBy { it.song.artists.firstOrNull()?.name ?: "Unknown" }
    return ListeningStats(
        minutes = plays.sumOf { it.msPlayed } / 60_000,
        plays = real.size,
        songs = real.map { it.song.videoId }.distinct().size,
        topArtists = byArtist.mapValues { it.value.size }.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value },
        topSongs = real.groupBy { it.song.videoId }.values.sortedByDescending { it.size }.take(10).map { it.first().song to it.size },
        artFor = byArtist.mapValues { e -> e.value.firstOrNull()?.song?.thumbnailUrl },
    )
}

@Composable
fun StatsScreen(library: LibraryRepository, contentPadding: PaddingValues, onBack: () -> Unit, onPlay: (List<MusicItem.Song>, Int) -> Unit) {
    var period by remember { mutableStateOf(Period.Month) }
    var stats by remember { mutableStateOf<ListeningStats?>(null) }
    LaunchedEffect(period) {
        val now = Clock.System.now().toEpochMilliseconds()
        stats = listeningStats(library.playsSince(now - period.days * 86_400_000L))
    }
    val st = stats
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.m)) {
        item { TopBar(onBack, "Your stats") }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Period.entries.forEach { p -> ActionButton(p.label, style = if (p == period) ButtonStyle.Accent else ButtonStyle.Glass) { period = p } }
            }
        }
        if (st == null) return@LazyColumn
        if (st.plays == 0) {
            item { BasicText("Nothing yet for this period. Play some music and come back.", Modifier.padding(Space.m), style = CeliumType.Body.copy(color = CeliumColors.TextSecondary)) }
            return@LazyColumn
        }
        item {
            Row(Modifier.padding(horizontal = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                StatCard("Minutes", st.minutes.toString(), Glow.Ocean, Modifier.weight(1f))
                StatCard("Songs", st.songs.toString(), Glow.Magenta, Modifier.weight(1f))
                StatCard("Plays", st.plays.toString(), Glow.Sunset, Modifier.weight(1f))
            }
        }
        item { BasicText("Top artists", Modifier.padding(horizontal = Space.m).semantics { heading() }, style = CeliumType.Title) }
        itemsIndexed(st.topArtists) { i, (name, n) ->
            Row(Modifier.padding(horizontal = Space.m).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicText("${i + 1}", Modifier.padding(end = Space.m), style = CeliumType.Headline.copy(color = CeliumColors.TextSecondary))
                Artwork(st.artFor[name], Modifier.size(48.dp), CircleShape, sizePx = 144)
                BasicText(name, Modifier.padding(start = Space.m).weight(1f), style = CeliumType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText("$n plays", style = CeliumType.Caption)
            }
        }
        item { BasicText("Top songs", Modifier.padding(horizontal = Space.m).semantics { heading() }, style = CeliumType.Title) }
        val songs = st.topSongs.map { it.first }
        itemsIndexed(st.topSongs) { i, (s, n) ->
            Row(Modifier.padding(horizontal = Space.m)) {
                SongRow(s, { onPlay(songs, i) }, index = i + 1, trailing = { BasicText("$n×", Modifier.padding(end = Space.s), style = CeliumType.Caption) })
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, glow: Glow, modifier: Modifier) = Column(
    modifier.height(112.dp).clip(RoundedCornerShape(Radius.l)).meshGlow(glow).padding(Space.m),
    verticalArrangement = Arrangement.SpaceBetween,
) {
    BasicText(label, style = CeliumType.Caption.copy(color = Color.White.copy(alpha = 0.85f)))
    BasicText(value, style = CeliumType.Pixel.copy(color = Color.White, fontSize = 38.sp), maxLines = 1)
}
