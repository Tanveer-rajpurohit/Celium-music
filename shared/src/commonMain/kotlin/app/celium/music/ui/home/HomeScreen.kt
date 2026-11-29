package app.celium.music.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.celium.music.ui.diagnostics.ActionButton
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Space

/** Home screen. Feed shelves are added by the feed features (F028+). */
@Composable
fun HomeScreen(modifier: Modifier = Modifier, onOpenDiagnostics: (() -> Unit)? = null) {
    Column(modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = Space.l, vertical = Space.xl)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText("Home", Modifier.semantics { heading() }, style = CeliumType.Display)
            Spacer(Modifier.weight(1f))
            onOpenDiagnostics?.let { ActionButton("Diagnostics", onClick = it) }
        }
    }
}
