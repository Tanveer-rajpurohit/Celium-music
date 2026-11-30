package app.celium.music.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.celium.music.player.PlaybackController
import app.celium.music.player.PlaybackStatus
import app.celium.music.sources.lyrics.Lyrics
import app.celium.music.sources.lyrics.LyricsRepository
import app.celium.music.ui.color.rememberArtColors
import app.celium.music.ui.components.AnimatedGlow
import app.celium.music.ui.components.GlassCircleButton
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.RingPlayButton
import app.celium.music.ui.components.glowFor
import app.celium.music.ui.home.displayTitle
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.LocalAppearance
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Space

/**
 * Full-screen karaoke lyrics (F109): big lines on the animated glow, the current line centred
 * and bright; tap any line to jump there. Scrolling by hand pauses auto-follow for a few seconds.
 */
@Composable
fun LyricsScreen(repo: LyricsRepository, playback: PlaybackController, onClose: () -> Unit) {
    val np by playback.nowPlaying.collectAsStateWithLifecycle()
    val now = np ?: run {
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(Space.l)) { GlassCircleButton(Icon.Down, "Close lyrics", onClose); Message("Nothing is playing.") }
        return
    }
    val song = now.song
    var lyrics by remember(song.videoId) { mutableStateOf<Lyrics?>(null) }
    LaunchedEffect(song.videoId) { lyrics = repo.lyrics(song.videoId, song.title, song.artists.firstOrNull()?.name ?: song.artistLine, song.durationSec) }
    val glow = glowFor(rememberArtColors(song.thumbnailUrl)?.primary, song.key)
    val scale = LocalAppearance.current.lyricsScale
    val list = rememberLazyListState()
    var lastTouch by remember { mutableStateOf(0L) }
    val position = now.player.positionMs
    Box(Modifier.fillMaxSize()) {
        AnimatedGlow(glow, Modifier.fillMaxSize())
        run {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(Space.m), verticalAlignment = Alignment.CenterVertically) {
                    GlassCircleButton(Icon.Down, "Close lyrics", onClose, tint = Color.White, glassTint = Color.White.copy(alpha = 0.16f))
                    Column(Modifier.weight(1f).padding(horizontal = Space.m)) {
                        BasicText(displayTitle(song), style = CeliumType.Headline.copy(color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(song.artistLine, style = CeliumType.Caption.copy(color = Color.White.copy(alpha = 0.75f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    when (val l = lyrics) {
                        null -> Message("Finding lyrics…")
                        Lyrics.NotFound -> Message("No lyrics for this song.")
                        Lyrics.Instrumental -> Message("Instrumental")
                        is Lyrics.Plain -> LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxWidth(), contentPadding = PaddingValues(Space.l)) {
                            itemsIndexed(l.text.lines()) { _, line -> BasicText(line.ifBlank { " " }, style = CeliumType.Title.copy(color = Color.White, fontSize = 26.sp * scale, lineHeight = 36.sp * scale)) }
                        }
                        is Lyrics.Synced -> {
                            val current = l.lineAt(position)
                            LaunchedEffect(current) {
                                val idle = kotlin.time.Clock.System.now().toEpochMilliseconds() - lastTouch > 4_000
                                if (current >= 0 && idle) list.animateScrollToItem(current, scrollOffset = -280)
                            }
                            LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) lastTouch = kotlin.time.Clock.System.now().toEpochMilliseconds() }
                            LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxWidth(), state = list, contentPadding = PaddingValues(horizontal = Space.l, vertical = 240.dp), verticalArrangement = Arrangement.spacedBy(Space.m)) {
                                itemsIndexed(l.lines) { i, line ->
                                    val on = i == current
                                    val s by animateFloatAsState(if (on) 1f else 0.9f)
                                    val color by animateColorAsState(if (on) Color.White else Color.White.copy(alpha = if (i < current) 0.35f else 0.5f))
                                    BasicText(
                                        line.text.ifBlank { "♪" },
                                        Modifier.fillMaxWidth().graphicsLayer { scaleX = s; scaleY = s; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }
                                            .clip(RoundedCornerShape(Radius.s)).clickable(role = Role.Button) { playback.seekTo(line.timeMs) },
                                        style = CeliumType.Display.copy(color = color, fontSize = 30.sp * scale, lineHeight = 38.sp * scale, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal),
                                    )
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(Space.l), horizontalArrangement = Arrangement.spacedBy(Space.l, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    GlassCircleButton(Icon.Previous, "Previous", playback::previous, tint = Color.White, glassTint = Color.White.copy(alpha = 0.16f))
                    RingPlayButton(now.player.status == PlaybackStatus.Playing && now.error == null, onClick = playback::togglePause, size = 64.dp)
                    GlassCircleButton(Icon.Next, "Next", playback::next, tint = Color.White, glassTint = Color.White.copy(alpha = 0.16f))
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) = BasicText(text, Modifier.padding(Space.xl), style = CeliumType.Title.copy(color = Color.White.copy(alpha = 0.8f)))
