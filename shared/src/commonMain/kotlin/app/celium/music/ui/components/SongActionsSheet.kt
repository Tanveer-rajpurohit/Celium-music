package app.celium.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.celium.music.data.LocalPlaylist
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.ui.home.displayTitle
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space

/** One row of an [ActionSheet]. */
data class SheetAction(val icon: Icon, val label: String, val destructive: Boolean = false, val onClick: () -> Unit)

/**
 * Bottom sheet of icon + label actions (the app's ⋮ menu). Slides up with a spring; tapping
 * outside closes it. [header] shows what the actions apply to.
 */
@Composable
fun ActionSheet(onDismiss: () -> Unit, header: (@Composable () -> Unit)? = null, actions: List<SheetAction>) {
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    Box(
        Modifier.fillMaxSize().background(CeliumColors.Scrim)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(shown, enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = 500f)) { it } + fadeIn()) {
            val shape = RoundedCornerShape(Radius.xl)
            Column(
                Modifier.safeDrawingPadding().padding(Space.s).widthIn(max = 560.dp).fillMaxWidth().heightIn(max = 640.dp)
                    .clip(shape).background(CeliumColors.SurfaceRaised).border(1.dp, Color.White.copy(alpha = 0.1f), shape)
                    // Swallow taps so they don't close the sheet.
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .verticalScroll(rememberScrollState()).padding(vertical = Space.s),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(vertical = Space.xs).size(36.dp, 4.dp).clip(CircleShape).background(CeliumColors.Placeholder))
                header?.let { Box(Modifier.padding(horizontal = Space.m, vertical = Space.s)) { it() } }
                actions.forEach { a -> SheetRow(a) }
            }
        }
    }
}

@Composable
private fun SheetRow(a: SheetAction) {
    val color = if (a.destructive) CeliumColors.Error else CeliumColors.TextPrimary
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = a.onClick).heightIn(min = 52.dp).padding(horizontal = Space.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(CeliumColors.Surface), contentAlignment = Alignment.Center) { LineIcon(a.icon, size = 18.dp, color = color) }
        BasicText(a.label, Modifier.weight(1f), style = CeliumType.Body.copy(color = color), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Art + title + artist, used at the top of song sheets. */
@Composable
fun SongHeader(song: MusicItem.Song) = Row(verticalAlignment = Alignment.CenterVertically) {
    Artwork(song.thumbnailUrl, Modifier.size(Size.thumbSmall), RoundedCornerShape(Radius.s), sizePx = 144)
    Column(Modifier.padding(start = Space.m).weight(1f)) {
        BasicText(displayTitle(song), style = CeliumType.Headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(song.artistLine, style = CeliumType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * The song ⋮ menu. [extra] adds screen-specific actions (queue: move/remove; playlist: remove)
 * after the common ones.
 */
@Composable
fun SongActionsSheet(
    song: MusicItem.Song,
    liked: Boolean,
    playlists: List<LocalPlaylist>,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleLike: () -> Unit,
    onAddToPlaylist: (Long) -> Unit,
    onNewPlaylist: () -> Unit,
    onDismiss: () -> Unit,
    onStartRadio: (() -> Unit)? = null,
    onOpenArtist: (() -> Unit)? = null,
    onOpenAlbum: (() -> Unit)? = null,
    extra: List<SheetAction> = emptyList(),
    startOnPlaylists: Boolean = false,
    onShare: (() -> Unit)? = null,
    onNotInterested: ((wholeArtist: Boolean) -> Unit)? = null,
    downloaded: Boolean = false,
    onDownload: (() -> Unit)? = null,
) {
    var choosing by remember { mutableStateOf(startOnPlaylists) }
    if (choosing) {
        ActionSheet(
            onDismiss,
            header = { Column { BasicText("Add to playlist", style = CeliumType.Title); BasicText(displayTitle(song), style = CeliumType.Caption, maxLines = 1) } },
            actions = listOf(SheetAction(Icon.Plus, "New playlist…", onClick = onNewPlaylist)) +
                playlists.filter { it.source == app.celium.music.data.LOCAL }.map { pl -> SheetAction(Icon.Queue, "${pl.title} · ${pl.trackCount}") { onAddToPlaylist(pl.id) } },
        )
        return
    }
    ActionSheet(
        onDismiss,
        header = { SongHeader(song) },
        actions = buildList {
            add(SheetAction(Icon.Next, "Play next", onClick = onPlayNext))
            add(SheetAction(Icon.Queue, "Add to queue", onClick = onAddToQueue))
            add(SheetAction(Icon.PlaylistAdd, "Add to playlist") { choosing = true })
            add(SheetAction(if (liked) Icon.HeartFilled else Icon.Heart, if (liked) "Remove from Liked" else "Like", onClick = onToggleLike))
            onStartRadio?.let { add(SheetAction(Icon.Radio, "Start radio", onClick = it)) }
            onOpenArtist?.let { add(SheetAction(Icon.Person, "Go to artist", onClick = it)) }
            onOpenAlbum?.let { add(SheetAction(Icon.Album, "Go to album", onClick = it)) }
            onDownload?.let { add(SheetAction(if (downloaded) Icon.Trash else Icon.Download, if (downloaded) "Remove download" else "Download", onClick = it)) }
            onShare?.let { add(SheetAction(Icon.Share, "Copy share link", onClick = it)) }
            addAll(extra)
            onNotInterested?.let { ni ->
                add(SheetAction(Icon.Close, "Not interested") { ni(false) })
                song.artists.firstOrNull()?.name?.let { a -> add(SheetAction(Icon.Close, "Don't suggest $a") { ni(true) }) }
            }
        },
    )
}

/** Round icon button with no glass, for list rows (the ⋮ button). */
@Composable
fun RowIconButton(icon: Icon, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = CeliumColors.TextSecondary) = Box(
    modifier.size(Size.touchTarget).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) { LineIcon(icon, size = 20.dp, color = tint) }
