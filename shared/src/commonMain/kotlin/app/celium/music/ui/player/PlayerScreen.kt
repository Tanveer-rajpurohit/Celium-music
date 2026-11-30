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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.ui.color.rememberArtColors
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.celium.music.data.LibraryRepository
import app.celium.music.player.PlaybackController
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import app.celium.music.player.PlaybackStatus
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.components.ArtBloom
import app.celium.music.ui.components.GlassCircleButton
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.RingPlayButton
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.celium.music.ui.components.Artwork
import app.celium.music.ui.components.SeekBar
import app.celium.music.ui.components.formatTime
import app.celium.music.ui.home.displayTitle
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Space

/** Full player (F023): art-coloured glow, breathing art, one transport row, Up next. Swipe down closes. */
@Composable
fun PlayerScreen(
    playback: PlaybackController,
    library: LibraryRepository,
    onClose: () -> Unit,
    onOpenQueue: () -> Unit,
    onAddToPlaylist: (MusicItem.Song) -> Unit = {},
    onMore: (MusicItem.Song) -> Unit = {},
    lyrics: (@Composable (MusicItem.Song, Long) -> Unit)? = null,
) {
    val look = app.celium.music.ui.theme.LocalAppearance.current
    val scope = rememberCoroutineScope()
    val np by playback.nowPlaying.collectAsStateWithLifecycle()
    val now = np
    val colors = rememberArtColors(now?.song?.thumbnailUrl)
    val frost = Color.White.copy(alpha = 0.16f)
    Box(Modifier.fillMaxSize()) {
        now?.let {
            when (look.playerBackground) {
                app.celium.music.ui.theme.PlayerBackground.Glow -> ArtBloom(it.song.thumbnailUrl, it.song.key, Modifier.fillMaxSize(), blur = 90.dp, colors = colors?.list, animated = true)
                app.celium.music.ui.theme.PlayerBackground.Blur -> Box(Modifier.fillMaxSize().background(Color.Black)) {
                    coil3.compose.AsyncImage(it.song.thumbnailUrl?.let { u -> app.celium.music.ui.components.Thumbnails.sized(u, 200) }, null,
                        Modifier.fillMaxSize().blur(60.dp), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                }
                app.celium.music.ui.theme.PlayerBackground.Solid -> Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(app.celium.music.ui.components.glowFor(colors?.primary, it.song.key).deep, Color(0xFF070B10)))))
            }
        }
        if (now == null) {
            Column(Modifier.safeDrawingPadding().padding(Space.l)) { GlassCircleButton(Icon.Down, "Close player", onClose); BasicText("Nothing is playing.", style = CeliumType.Body) }
            return@Box
        }
        val p = now.player
        val playing = p.status == PlaybackStatus.Playing && now.error == null
        val breathe by rememberInfiniteTransition().animateFloat(1f, 1.025f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse))
        val artScale by animateFloatAsState(if (playing) (if (look.breathingArt && !look.reduceMotion) breathe else 1f) else 0.92f, spring(dampingRatio = 0.7f, stiffness = 200f))
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    var total = 0f
                    detectVerticalDragGestures(onDragStart = { total = 0f }, onDragEnd = { if (total > 150f) onClose() }) { _, dy -> total += dy }
                }
                .safeDrawingPadding(),
        ) {
            val artSize = minOf(minOf(maxWidth, 560.dp) - Space.l * 2, maxHeight * 0.42f)
            Column(
                Modifier.align(Alignment.TopCenter).widthIn(max = 560.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.l),
                verticalArrangement = Arrangement.spacedBy(Space.m),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth().padding(top = Space.s), verticalAlignment = Alignment.CenterVertically) {
                    GlassCircleButton(Icon.Down, "Close player", onClose, tint = Color.White, glassTint = frost)
                    BasicText(
                        when (now.queue.current?.origin) { app.celium.music.player.QueueOrigin.Autoplay -> "Autoplay"; app.celium.music.player.QueueOrigin.Album -> "Playing from list"; else -> "Now playing" },
                        Modifier.weight(1f), style = CeliumType.Caption.copy(color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center),
                    )
                    GlassCircleButton(Icon.Queue, "Queue", onOpenQueue, tint = Color.White, glassTint = frost)
                }
                Artwork(
                    now.song.thumbnailUrl,
                    Modifier.padding(vertical = Space.s).size(artSize)
                        .graphicsLayer { scaleX = artScale; scaleY = artScale }
                        .shadow(32.dp, RoundedCornerShape(Radius.xl), ambientColor = app.celium.music.ui.components.glowFor(colors?.primary, now.song.key).deep, spotColor = app.celium.music.ui.components.glowFor(colors?.primary, now.song.key).deep),
                    RoundedCornerShape(Radius.xl), sizePx = 1080,
                )
                val liked by library.isLiked(now.song.videoId).collectAsState(false)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BasicText(displayTitle(now.song), Modifier.semantics { heading() }, style = CeliumType.Display.copy(color = Color.White, fontSize = 28.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        BasicText(now.song.artistLine, style = CeliumType.Body.copy(color = Color.White.copy(alpha = 0.8f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    GlassCircleButton(Icon.More, "More options", { onMore(now.song) }, tint = Color.White, glassTint = frost)
                }
                val position = if (now.restored) now.restoredPositionMs else p.positionMs
                val duration = if (p.durationMs > 0) p.durationMs else (now.song.durationSec ?: 0) * 1000L
                Column(Modifier.fillMaxWidth()) {
                    SeekBar(position, duration, onSeek = playback::seekTo, fill = Color.White, track = Color.White.copy(alpha = 0.25f))
                    Row(Modifier.fillMaxWidth()) {
                        BasicText(formatTime(position), style = CeliumType.Dots.copy(fontSize = 16.sp, color = Color.White))
                        Spacer(Modifier.weight(1f))
                        BasicText(formatTime(duration), style = CeliumType.Dots.copy(fontSize = 16.sp, color = Color.White.copy(alpha = 0.7f)))
                    }
                }
                when {
                    now.error != null -> BasicText(now.error, style = CeliumType.Body.copy(color = Color.White))
                    now.resolving -> BasicText("Loading…", style = CeliumType.Caption.copy(color = Color.White))
                    p.status == PlaybackStatus.Buffering -> BasicText("Buffering…", style = CeliumType.Caption.copy(color = Color.White))
                }
                val q = now.queue
                val accent = app.celium.music.ui.components.glowFor(colors?.primary, now.song.key).light
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    GlassCircleButton(Icon.Shuffle, if (q.shuffled) "Shuffle on" else "Shuffle off", { playback.setShuffle(!q.shuffled) }, size = 48.dp, tint = if (q.shuffled) accent else Color.White, glassTint = if (q.shuffled) Color.White.copy(alpha = 0.32f) else frost)
                    GlassCircleButton(Icon.Previous, "Previous", playback::previous, size = 60.dp, tint = Color.White, glassTint = frost)
                    RingPlayButton(playing, onClick = playback::togglePause, size = 80.dp, enabled = !now.resolving)
                    GlassCircleButton(Icon.Next, "Next", playback::next, size = 60.dp, tint = Color.White, glassTint = frost)
                    GlassCircleButton(
                        Icon.Repeat,
                        when (q.repeat) { app.celium.music.player.RepeatMode.Off -> "Repeat off"; app.celium.music.player.RepeatMode.All -> "Repeat all"; app.celium.music.player.RepeatMode.One -> "Repeat one" },
                        { playback.setRepeat(app.celium.music.player.RepeatMode.entries[(q.repeat.ordinal + 1) % app.celium.music.player.RepeatMode.entries.size]) },
                        size = 48.dp,
                        tint = if (q.repeat != app.celium.music.player.RepeatMode.Off) accent else Color.White,
                        glassTint = if (q.repeat != app.celium.music.player.RepeatMode.Off) Color.White.copy(alpha = 0.32f) else frost,
                    )
                }
                if (q.repeat == app.celium.music.player.RepeatMode.One) BasicText("Repeating this song", style = CeliumType.Caption.copy(color = Color.White.copy(alpha = 0.8f)))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    PlayerAction(if (liked) Icon.HeartFilled else Icon.Heart, if (liked) "Liked" else "Like") { scope.launch { library.setLiked(now.song, !liked) } }
                    PlayerAction(Icon.PlaylistAdd, "Playlist") { onAddToPlaylist(now.song) }
                    PlayerAction(Icon.Queue, "Queue", onOpenQueue)
                }
                SleepRow(playback)
                q.upNext.firstOrNull()?.let { next -> UpNextPill(next.song, q.upNext.size, onOpenQueue) }
                lyrics?.invoke(now.song, position)
                Spacer(Modifier.height(Space.xl))
            }
        }
    }
}

/** Icon over a small label, on frosted glass (player actions row). */
@Composable
private fun PlayerAction(icon: Icon, label: String, onClick: () -> Unit) = Column(
    Modifier.clip(RoundedCornerShape(Radius.m)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.m, vertical = Space.s)
        .semantics(mergeDescendants = true) { contentDescription = label },
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(Space.xs),
) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape), contentAlignment = Alignment.Center) {
        app.celium.music.ui.components.LineIcon(icon, size = 20.dp, color = Color.White)
    }
    BasicText(label, style = CeliumType.Caption.copy(color = Color.White.copy(alpha = 0.85f)))
}

/** Glass pill showing the next song (tap opens the queue). */
@Composable
private fun UpNextPill(song: MusicItem.Song, count: Int, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = 0.16f)).border(1.dp, Color.White.copy(alpha = 0.25f), shape)
            .clickable(role = Role.Button, onClick = onOpen).padding(Space.s)
            .semantics(mergeDescendants = true) { contentDescription = "Up next: ${displayTitle(song)}. $count in queue. Open queue" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(song.thumbnailUrl, Modifier.size(44.dp), CircleShape, sizePx = 144)
        Column(Modifier.weight(1f).padding(horizontal = Space.s)) {
            BasicText("Up next", style = CeliumType.Caption.copy(color = Color.White.copy(alpha = 0.75f)))
            BasicText(displayTitle(song), style = CeliumType.Body.copy(color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        BasicText("$count", Modifier.padding(end = Space.s), style = CeliumType.Dots.copy(fontSize = 18.sp, color = Color.White))
    }
}


/** Sleep timer chips (F111): off, 15/30/45/60 min, end of song. */
@Composable
private fun SleepRow(playback: PlaybackController) {
    val sleep by playback.sleep.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    val label = when {
        sleep == null -> "Sleep timer"
        sleep!!.endOfSong -> "Sleep: end of song"
        else -> "Sleep: ${((sleep!!.endsAtMs!! - kotlin.time.Clock.System.now().toEpochMilliseconds()) / 60_000 + 1)} min"
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.s)) {
        GlassChip(label, on = sleep != null) { open = !open }
        if (open) Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            listOf(15, 30, 45, 60).forEach { m -> GlassChip("$m") { playback.startSleepTimer(m); open = false } }
            GlassChip("Song end") { playback.startSleepTimer(null, endOfSong = true); open = false }
            if (sleep != null) GlassChip("Off") { playback.cancelSleepTimer(); open = false }
        }
    }
}

@Composable
private fun GlassChip(text: String, on: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    BasicText(
        text,
        Modifier.clip(shape).background(Color.White.copy(alpha = if (on) 0.34f else 0.14f)).border(1.dp, Color.White.copy(alpha = 0.25f), shape)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.m, vertical = Space.s),
        style = CeliumType.Caption.copy(color = Color.White),
    )
}
