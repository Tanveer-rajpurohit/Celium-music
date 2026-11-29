package app.celium.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space

/** Small dialog asking for one line of text (playlist name). */
@Composable
fun TextPrompt(title: String, initial: String, confirmLabel: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(
        Modifier.fillMaxSize().background(CeliumColors.Scrim).clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.safeDrawingPadding().padding(Space.l).widthIn(max = Size.cardWide * 2).fillMaxWidth()
                .clip(RoundedCornerShape(Radius.l)).background(CeliumColors.SurfaceRaised)
                .clickable(remember { MutableInteractionSource() }, null) {}.padding(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            BasicText(title, style = CeliumType.Headline)
            Box(Modifier.fillMaxWidth().heightIn(min = Size.touchTarget).clip(RoundedCornerShape(Radius.s)).background(CeliumColors.Surface).padding(horizontal = Space.m), contentAlignment = Alignment.CenterStart) {
                BasicTextField(text, { text = it }, singleLine = true, textStyle = CeliumType.Body, cursorBrush = SolidColor(CeliumColors.Accent), modifier = Modifier.fillMaxWidth().focusRequester(focus))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                ActionButton(confirmLabel, enabled = text.isNotBlank()) { onConfirm(text.trim()) }
                ActionButton("Cancel", onClick = onDismiss)
            }
        }
    }
}
