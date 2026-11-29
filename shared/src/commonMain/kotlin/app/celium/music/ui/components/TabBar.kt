package app.celium.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import app.celium.music.Tab
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space

/** Bottom tabs: Home, Search, Library (F052). Becomes the liquid-glass tab bar in the design pass. */
@Composable
fun TabBar(current: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(Space.s).height(Size.tabBar).glass(RoundedCornerShape(Radius.l)),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { t ->
            val on = t == current
            Box(
                Modifier.weight(1f).height(Size.tabBar).clickable(role = Role.Tab) { onSelect(t) }.semantics { selected = on },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(t.label, style = CeliumType.Body.copy(color = if (on) CeliumColors.Accent else CeliumColors.TextPrimary, fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.SemiBold else null))
            }
        }
    }
}
