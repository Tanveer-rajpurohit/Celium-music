package app.celium.music.ui.home

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.celium.music.sources.ytmusic.MusicItem
import app.celium.music.sources.ytmusic.TitleCleaner
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.components.GradedArt
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.RowIconButton
import app.celium.music.ui.components.SwipeRow
import app.celium.music.ui.components.glassCard
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Space

/** A failure with a retry button, on glass. */
@Composable
fun ErrorRow(message: String, onRetry: () -> Unit) = Row(
    Modifier.padding(horizontal = Space.m).fillMaxWidth().glassCard().padding(Space.s),
    verticalAlignment = Alignment.CenterVertically,
) {
    BasicText(message, Modifier.weight(1f).padding(start = Space.s), style = CeliumType.Body)
    ActionButton("Retry", primary = true, onClick = onRetry)
}

/**
 * A song (or other item) row: art, title, subtitle, then ⋯ and, when [liked] is given, a lime heart
 * (reference: Universe track list). Swipe right / left when the callbacks are set.
 */
@Composable
fun SongRow(
    item: MusicItem,
    onItem: (MusicItem) -> Unit,
    index: Int? = null,
    onLongPress: ((MusicItem) -> Unit)? = null,
    onSwipeRight: ((MusicItem) -> Unit)? = null,
    onSwipeLeft: (() -> Unit)? = null,
    leftLabel: String = "Remove",
    trailing: (@Composable () -> Unit)? = null,
    liked: Boolean? = null,
    onToggleLike: ((MusicItem.Song) -> Unit)? = null,
) {
    SwipeRow(
        onSwipeRight = if (item is MusicItem.Song) onSwipeRight?.let { { it(item) } } else null,
        onSwipeLeft = onSwipeLeft,
        leftLabel = leftLabel,
    ) { SongRowContent(item, onItem, index, onLongPress, trailing, liked, onToggleLike) }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SongRowContent(
    item: MusicItem, onItem: (MusicItem) -> Unit, index: Int?, onLongPress: ((MusicItem) -> Unit)?,
    trailing: (@Composable () -> Unit)?, liked: Boolean?, onToggleLike: ((MusicItem.Song) -> Unit)?,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .combinedClickable(role = Role.Button, onLongClick = onLongPress?.let { { it(item) } }) { onItem(item) }
            .padding(vertical = Space.xs + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "Play ${displayTitle(item)}, ${subtitleOf(item)}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            index?.let { BasicText("$it", Modifier.widthIn(min = Space.l + Space.xs), style = CeliumType.Body.copy(color = CeliumColors.TextSecondary)) }
            GradedArt(item.thumbnailUrl, Modifier.size(52.dp), if (item is MusicItem.Artist) CircleShape else RoundedCornerShape(10.dp), sizePx = 144)
            Column(Modifier.padding(start = Space.m).weight(1f)) {
                BasicText(displayTitle(item), style = CeliumType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(subtitleOf(item), style = CeliumType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing?.invoke()
        if (item is MusicItem.Song && onLongPress != null) RowIconButton(Icon.More, "More for ${displayTitle(item)}", { onLongPress(item) }, tint = CeliumColors.TextPrimary)
        if (item is MusicItem.Song && liked != null && onToggleLike != null) RowIconButton(
            if (liked) Icon.HeartFilled else Icon.Heart, if (liked) "Remove from Liked" else "Like", { onToggleLike(item) },
            tint = if (liked) CeliumColors.Accent else CeliumColors.TextSecondary,
        )
    }
}

/** Title for display: music-video noise removed (research §3.3). */
fun displayTitle(item: MusicItem): String = if (item is MusicItem.Song) TitleCleaner.clean(item.title) else item.title

fun subtitleOf(item: MusicItem): String = when (item) {
    is MusicItem.Song -> listOfNotNull(item.artistLine.ifBlank { null }, item.albumTitle).joinToString(" · ")
    is MusicItem.Album -> item.subtitle
    is MusicItem.Playlist -> item.subtitle
    is MusicItem.Artist -> item.subtitle
    is MusicItem.Mood -> "Mood"
}
