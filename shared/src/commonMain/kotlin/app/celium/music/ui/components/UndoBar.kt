package app.celium.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Space

/** A short confirmation, with Undo when the action can be undone. */
data class Toast(val message: String, val undo: (() -> Unit)? = null, val id: Long)

@Composable
fun ToastBar(toast: Toast, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.m)).background(CeliumColors.TextPrimary).padding(horizontal = Space.m, vertical = Space.xs)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(toast.message, Modifier.weight(1f).padding(vertical = Space.s), style = CeliumType.Body.copy(color = CeliumColors.Background))
        if (toast.undo != null) ActionButton("Undo", onClick = onUndo)
    }
}
