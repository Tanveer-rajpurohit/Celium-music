package app.celium.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.celium.music.Tab
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space

/** Floating glass tab bar; the active tab sits in a filled lime circle (reference: dark nav pill). */
@Composable
fun TabBar(current: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s).height(Size.tabBar + Space.s)
            .glass(shape).border(1.dp, Color.White.copy(alpha = 0.3f), shape).padding(horizontal = Space.s),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { t ->
            val on = t == current
            val icon = when (t) { Tab.Home -> Icon.Home; Tab.Search -> Icon.Search; Tab.Library -> Icon.Library }
            Row(
                Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Tab) { onSelect(t) }
                    .semantics(mergeDescendants = true) { selected = on; contentDescription = t.label }
                    .padding(Space.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(Size.glassButton).clip(CircleShape).background(if (on) CeliumColors.Accent else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) { LineIcon(icon, size = 22.dp, color = if (on) CeliumColors.OnAccent else CeliumColors.TextPrimary) }
                if (on) BasicText(t.label, Modifier.padding(start = Space.s, end = Space.s), style = CeliumType.Body)
            }
        }
    }
}
