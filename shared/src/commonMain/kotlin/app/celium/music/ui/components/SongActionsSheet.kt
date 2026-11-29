package app.celium.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.style.TextOverflow
import app.celium.music.data.LocalPlaylist
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.ui.home.displayTitle
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space

/** Long-press actions for a song. Becomes a glass sheet in the design pass. */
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
) {
    var choosing by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxSize().background(CeliumColors.Scrim)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier.safeDrawingPadding().padding(Space.s).fillMaxWidth().heightIn(max = Size.cardWide * 2).clip(RoundedCornerShape(Radius.l))
                .background(CeliumColors.SurfaceRaised).verticalScroll(rememberScrollState()).padding(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            BasicText(displayTitle(song), style = CeliumType.Headline, maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText(song.artistLine, style = CeliumType.Caption, maxLines = 1)
            if (!choosing) {
                ActionButton("Play next", Modifier.fillMaxWidth(), onClick = onPlayNext)
                ActionButton("Add to queue", Modifier.fillMaxWidth(), onClick = onAddToQueue)
                ActionButton(if (liked) "Remove from Liked" else "Like", Modifier.fillMaxWidth(), onClick = onToggleLike)
                ActionButton("Add to playlist…", Modifier.fillMaxWidth()) { choosing = true }
            } else {
                BasicText("Add to playlist", style = CeliumType.Caption)
                playlists.forEach { pl -> ActionButton(pl.title, Modifier.fillMaxWidth()) { onAddToPlaylist(pl.id) } }
                ActionButton("+ New playlist", Modifier.fillMaxWidth(), onClick = onNewPlaylist)
            }
            ActionButton("Cancel", Modifier.fillMaxWidth(), onClick = onDismiss)
        }
    }
}
