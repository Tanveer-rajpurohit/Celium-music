package app.celium.music.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import app.celium.music.player.NowPlaying
import app.celium.music.player.PlaybackStatus
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.components.Artwork
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space

/** Simple now-playing bar. Becomes the glass mini player with expand gesture in F023/F049. */
@Composable
fun NowPlayingBar(np: NowPlaying, onTogglePause: () -> Unit, onStop: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = Size.nowPlayingBar).clip(RoundedCornerShape(Radius.m)).background(CeliumColors.SurfaceRaised).padding(Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(np.song.thumbnailUrl, Modifier.size(Size.thumbSmall), sizePx = 144)
        Column(Modifier.weight(1f).padding(horizontal = Space.s)) {
            BasicText(app.celium.music.ui.home.displayTitle(np.song), style = CeliumType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val line = when {
                np.error != null -> np.error
                np.resolving -> "Loading…"
                np.player.status == PlaybackStatus.Buffering -> "Buffering…"
                else -> np.song.artistLine
            }
            BasicText(line, style = CeliumType.Caption.copy(color = if (np.error != null) CeliumColors.Error else CeliumColors.TextSecondary), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (np.error == null && !np.resolving) {
            ActionButton(if (np.player.status == PlaybackStatus.Playing) "Pause" else "Play", onClick = onTogglePause)
        }
        ActionButton("✕", onClick = onStop)
    }
}
