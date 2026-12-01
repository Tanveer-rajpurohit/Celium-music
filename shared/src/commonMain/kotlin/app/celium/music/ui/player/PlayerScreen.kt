package app.celium.music.ui.player

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.celium.music.data.LibraryRepository
import app.celium.music.player.PlaybackController
import app.celium.music.player.PlaybackStatus
import app.celium.music.player.QueueOrigin
import app.celium.music.player.RepeatMode as Repeat
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.ui.color.rememberArtColors
import app.celium.music.ui.components.GlassIcon
import app.celium.music.ui.components.GradedArt
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.LimePlay
import app.celium.music.ui.components.LineIcon
import app.celium.music.ui.components.RowIconButton
import app.celium.music.ui.components.SeekBar
import app.celium.music.ui.components.formatTime
import app.celium.music.ui.components.glassCard
import app.celium.music.ui.components.sonaBackground
import app.celium.music.ui.home.displayTitle
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.LocalAppearance
import app.celium.music.ui.theme.Space
import kotlinx.coroutines.launch

/**
 * Full player (F023), reference: Mira. Dark grainy background with a faint tint from the cover,
 * the song's own art (lightly graded), title + tappable artist, lime controls, Up next on glass,
 * lyrics. Swipe down closes.
 */
@Composable
fun PlayerScreen(
    playback: PlaybackController,
    library: LibraryRepository,
    onClose: () -> Unit,
    onOpenQueue: () -> Unit,
    onAddToPlaylist: (MusicItem.Song) -> Unit = {},
    onMore: (MusicItem.Song) -> Unit = {},
    onOpenArtist: ((MusicItem.Song) -> Unit)? = null,
    lyrics: (@Composable (MusicItem.Song, Long) -> Unit)? = null,
) {
    val look = LocalAppearance.current
    val scope = rememberCoroutineScope()
    val np by playback.nowPlaying.collectAsStateWithLifecycle()
    val now = np
    val tint = rememberArtColors(now?.song?.thumbnailUrl)?.primary ?: CeliumColors.Placeholder
    Box(Modifier.fillMaxSize().sonaBackground()) {
        // A faint wash of the cover's colour from the top: the "little colour change" of the original.
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(tint.copy(alpha = 0.32f), Color.Transparent), center = Offset(540f, 0f), radius = 1500f)))
        if (now == null) {
            Column(Modifier.safeDrawingPadding().padding(Space.l)) { GlassIcon(Icon.Down, "Close player", onClose); BasicText("Nothing is playing.", style = CeliumType.Body) }
            return@Box
        }
        val p = now.player
        val playing = p.status == PlaybackStatus.Playing && now.error == null
        val breathe by rememberInfiniteTransition().animateFloat(1f, 1.02f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse))
        val artScale by animateFloatAsState(if (playing) (if (look.breathingArt && !look.reduceMotion) breathe else 1f) else 0.94f, spring(dampingRatio = 0.7f, stiffness = 200f))
        BoxWithConstraints(
            Modifier.fillMaxSize().pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(onDragStart = { total = 0f }, onDragEnd = { if (total > 150f) onClose() }) { _, dy -> total += dy }
            }.safeDrawingPadding(),
        ) {
            val artSize = minOf(minOf(maxWidth, 560.dp) - Space.l * 2, maxHeight * 0.44f)
            Column(
                Modifier.align(Alignment.TopCenter).widthIn(max = 560.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.l),
                verticalArrangement = Arrangement.spacedBy(Space.m),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth().padding(top = Space.s), verticalAlignment = Alignment.CenterVertically) {
                    GlassIcon(Icon.Down, "Close player", onClose)
                    BasicText(
                        when (now.queue.current?.origin) { QueueOrigin.Radio, QueueOrigin.Autoplay -> "STATION"; QueueOrigin.Album -> "PLAYING FROM LIST"; else -> "NOW PLAYING" },
                        Modifier.weight(1f), style = CeliumType.Kicker.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                    )
                    GlassIcon(Icon.More, "More options", { onMore(now.song) })
                }
                GradedArt(
                    now.song.thumbnailUrl,
                    Modifier.padding(vertical = Space.s).size(artSize).graphicsLayer { scaleX = artScale; scaleY = artScale }
                        .shadow(28.dp, RoundedCornerShape(24.dp), ambientColor = tint, spotColor = tint),
                    RoundedCornerShape(24.dp), sizePx = 1080,
                )
                val liked by library.isLiked(now.song.videoId).collectAsState(false)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BasicText(displayTitle(now.song), Modifier.semantics { heading() }, style = CeliumType.Headline.copy(fontSize = 24.sp, fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val artist = now.song.artistLine
                        BasicText(
                            artist,
                            Modifier.clip(RoundedCornerShape(6.dp)).then(if (onOpenArtist != null && now.song.artists.any { it.id != null }) Modifier.clickable(role = Role.Button) { onOpenArtist(now.song) } else Modifier),
                            style = CeliumType.Body.copy(color = CeliumColors.TextSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    RowIconButton(if (liked) Icon.HeartFilled else Icon.Heart, if (liked) "Remove from Liked" else "Like", { scope.launch { library.setLiked(now.song, !liked) } }, tint = if (liked) CeliumColors.Accent else CeliumColors.TextPrimary)
                }
                val position = if (now.restored) now.restoredPositionMs else p.positionMs
                val duration = if (p.durationMs > 0) p.durationMs else (now.song.durationSec ?: 0) * 1000L
                Column(Modifier.fillMaxWidth()) {
                    SeekBar(position, duration, onSeek = playback::seekTo, fill = CeliumColors.Accent, track = CeliumColors.Outline)
                    Row(Modifier.fillMaxWidth()) {
                        BasicText(formatTime(position), style = CeliumType.Mono)
                        Spacer(Modifier.weight(1f))
                        BasicText("-" + formatTime((duration - position).coerceAtLeast(0)), style = CeliumType.Mono)
                    }
                    val st by playback.stream.collectAsStateWithLifecycle()
                    st?.takeIf { it.videoId == now.song.videoId }?.let { s ->
                        BasicText(
                            if (s.client == "download") "DOWNLOADED · PLAYS OFFLINE"
                            else "${s.mimeType.substringAfter("codecs=\"").substringBefore("\"").substringBefore('.').uppercase().ifBlank { "AUDIO" }} · ${s.bitrate / 1000} KBPS",
                            Modifier.align(Alignment.CenterHorizontally).padding(top = Space.xs), style = CeliumType.Kicker.copy(fontSize = 10.sp),
                        )
                    }
                }
                when {
                    now.error != null -> BasicText(now.error, style = CeliumType.Body.copy(color = CeliumColors.Error))
                    now.resolving -> BasicText("Loading…", style = CeliumType.Caption)
                    p.status == PlaybackStatus.Buffering -> BasicText("Buffering…", style = CeliumType.Caption)
                }
                val q = now.queue
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    RowIconButton(Icon.Shuffle, if (q.shuffled) "Shuffle on" else "Shuffle off", { playback.setShuffle(!q.shuffled) }, tint = if (q.shuffled) CeliumColors.Accent else CeliumColors.TextPrimary)
                    RowIconButton(Icon.Previous, "Previous", playback::previous, tint = CeliumColors.TextPrimary)
                    LimePlay(playback::togglePause, size = 72.dp, playing = playing, label = if (playing) "Pause" else "Play")
                    RowIconButton(Icon.Next, "Next", playback::next, tint = CeliumColors.TextPrimary)
                    RowIconButton(
                        Icon.Repeat, when (q.repeat) { Repeat.Off -> "Repeat off"; Repeat.All -> "Repeat all"; Repeat.One -> "Repeat one" },
                        { playback.setRepeat(Repeat.entries[(q.repeat.ordinal + 1) % Repeat.entries.size]) },
                        tint = if (q.repeat != Repeat.Off) CeliumColors.Accent else CeliumColors.TextPrimary,
                    )
                }
                if (q.repeat == Repeat.One) BasicText("Repeating this song", style = CeliumType.Caption)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    PlayerAction(Icon.PlaylistAdd, "Playlist") { onAddToPlaylist(now.song) }
                    SleepAction(playback)
                    PlayerAction(Icon.Queue, "Queue", onOpenQueue)
                }
                if (q.upNext.isNotEmpty()) UpNextCard(q.upNext.take(3).map { it.song }, q.upNext.size, onOpenQueue)
                lyrics?.invoke(now.song, position)
                Spacer(Modifier.height(Space.xl))
            }
        }
    }
}

@Composable
private fun PlayerAction(icon: Icon, label: String, onClick: () -> Unit) = Column(
    Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.m, vertical = Space.s)
        .semantics(mergeDescendants = true) { contentDescription = label },
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs),
) {
    Box(Modifier.size(44.dp).glassCard(androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) { LineIcon(icon, size = 20.dp) }
    BasicText(label, style = CeliumType.Caption)
}

/** Sleep timer: 15/30/45/60 min or end of song, with a 10 s fade (F113). */
@Composable
private fun SleepAction(playback: PlaybackController) {
    val sleep by playback.sleep.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    val label = when {
        sleep == null -> "Sleep"
        sleep!!.endOfSong -> "Song end"
        else -> "${((sleep!!.endsAtMs!! - kotlin.time.Clock.System.now().toEpochMilliseconds()) / 60_000 + 1)} min"
    }
    Box {
        PlayerAction(Icon.Timer, label) { open = !open }
        if (open) androidx.compose.ui.window.Popup(alignment = Alignment.BottomCenter, onDismissRequest = { open = false }) {
            Column(Modifier.padding(bottom = 80.dp).glassCard(RoundedCornerShape(18.dp)).background(CeliumColors.SurfaceRaised).padding(Space.s)) {
                (listOf<Pair<String, () -> Unit>>(
                    "15 min" to { playback.startSleepTimer(15) }, "30 min" to { playback.startSleepTimer(30) },
                    "45 min" to { playback.startSleepTimer(45) }, "60 min" to { playback.startSleepTimer(60) },
                    "End of song" to { playback.startSleepTimer(null, endOfSong = true) },
                ) + if (sleep != null) listOf("Turn off" to { playback.cancelSleepTimer() }) else emptyList()).forEach { (t, a) ->
                    BasicText(t, Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { a(); open = false }.padding(horizontal = Space.l, vertical = Space.s + 2.dp), style = CeliumType.Body)
                }
            }
        }
    }
}

/** First songs in the queue on glass; tap opens the full queue. */
@Composable
private fun UpNextCard(songs: List<MusicItem.Song>, count: Int, onOpen: () -> Unit) = Column(
    Modifier.fillMaxWidth().glassCard().clickable(role = Role.Button, onClick = onOpen).padding(Space.m),
    verticalArrangement = Arrangement.spacedBy(Space.s),
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicText("Up next · $count", Modifier.weight(1f), style = CeliumType.Headline)
        LineIcon(Icon.Queue, size = 20.dp)
    }
    songs.forEach { s ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            GradedArt(s.thumbnailUrl, Modifier.size(44.dp), RoundedCornerShape(10.dp), sizePx = 144)
            Column(Modifier.padding(start = Space.m).weight(1f)) {
                BasicText(displayTitle(s), style = CeliumType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(s.artistLine, style = CeliumType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
