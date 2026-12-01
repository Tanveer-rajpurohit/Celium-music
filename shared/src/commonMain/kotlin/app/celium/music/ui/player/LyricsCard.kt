package app.celium.music.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.celium.music.sources.lyrics.Lyrics
import app.celium.music.sources.lyrics.LyricsRepository
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Space

/** Synced lyrics on frosted glass (F096/F097): current line bright and large, tap a line to seek. */
@Composable
fun LyricsCard(repo: LyricsRepository, song: MusicItem.Song, positionMs: Long, onSeek: (Long) -> Unit, onFullScreen: (() -> Unit)? = null) {
    var lyrics by remember(song.videoId) { mutableStateOf<Lyrics?>(null) }
    var expanded by remember(song.videoId) { mutableStateOf(false) }
    LaunchedEffect(song.videoId) {
        lyrics = repo.lyrics(song.videoId, song.title, song.artists.firstOrNull()?.name ?: song.artistLine, song.durationSec)
    }
    val shape = RoundedCornerShape(Radius.xl)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(CeliumColors.TextPrimary.copy(alpha = 0.12f)).border(1.dp, CeliumColors.TextPrimary.copy(alpha = 0.2f), shape).padding(Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        BasicText("Lyrics", Modifier.semantics { heading() }, style = CeliumType.Caption.copy(color = CeliumColors.TextPrimary.copy(alpha = 0.75f)))
        when (val l = lyrics) {
            null -> BasicText("Finding lyrics…", style = CeliumType.Body.copy(color = CeliumColors.TextPrimary.copy(alpha = 0.7f)))
            Lyrics.NotFound -> BasicText("No lyrics for this song.", style = CeliumType.Body.copy(color = CeliumColors.TextPrimary.copy(alpha = 0.7f)))
            Lyrics.Instrumental -> BasicText("Instrumental", style = CeliumType.Body.copy(color = CeliumColors.TextPrimary.copy(alpha = 0.7f)))
            is Lyrics.Plain -> {
                val lines = l.text.lines()
                BasicText((if (expanded) lines else lines.take(10)).joinToString("\n"), style = CeliumType.Body.copy(color = CeliumColors.TextPrimary, fontSize = 15.sp * app.celium.music.ui.theme.LocalAppearance.current.lyricsScale, lineHeight = 24.sp * app.celium.music.ui.theme.LocalAppearance.current.lyricsScale))
                if (lines.size > 10) ActionButton(if (expanded) "Show less" else "Show all") { expanded = !expanded }
            }
            is Lyrics.Synced -> {
                val current = l.lineAt(positionMs)
                val from = if (expanded) 0 else (current - 2).coerceAtLeast(0)
                val to = if (expanded) l.lines.size else (from + 7).coerceAtMost(l.lines.size)
                for (i in from until to) {
                    val line = l.lines[i]
                    val on = i == current
                    val scale by animateFloatAsState(if (on) 1f else 0.94f)
                    val color by animateColorAsState(if (on) CeliumColors.TextPrimary else CeliumColors.TextPrimary.copy(alpha = if (i < current) 0.4f else 0.55f))
                    BasicText(
                        line.text.ifBlank { "♪" },
                        Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }
                            .clip(RoundedCornerShape(Radius.s)).clickable(role = Role.Button) { onSeek(line.timeMs) }.padding(vertical = Space.xs),
                        style = CeliumType.Title.copy(color = color, fontSize = 22.sp * app.celium.music.ui.theme.LocalAppearance.current.lyricsScale, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal),
                    )
                }
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    onFullScreen?.let { ActionButton("Full screen", icon = app.celium.music.ui.components.Icon.Lyrics, onClick = it) }
                    ActionButton(if (expanded) "Follow along" else "All lines") { expanded = !expanded }
                }
                BasicText("Lyrics from ${l.source}", style = CeliumType.Caption.copy(color = CeliumColors.TextPrimary.copy(alpha = 0.55f)))
            }
        }
    }
}
