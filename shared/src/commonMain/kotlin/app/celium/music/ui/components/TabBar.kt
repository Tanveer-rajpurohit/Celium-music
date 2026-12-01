package app.celium.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.celium.music.Tab
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Space

/**
 * Floating tab bar (reference: Universe / Mira): the active tab is a glass capsule holding a lime
 * circle and its name; the others are glass circles. Glass refracts the content behind it.
 */
@Composable
fun TabBar(current: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier, activeDot: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(vertical = Space.s),
        horizontalArrangement = Arrangement.spacedBy(Space.s, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { t ->
            val on = t == current
            val icon = when (t) { Tab.Home -> Icon.Home; Tab.Search -> Icon.Search; Tab.Library -> Icon.Library }
            Row(
                Modifier.height(60.dp).glass(RoundedCornerShape(50)).glassCard(RoundedCornerShape(50))
                    .clickable(role = Role.Tab) { onSelect(t) }
                    .semantics(mergeDescendants = true) { selected = on; contentDescription = t.label }
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    (if (on) activeDot else Modifier).size(48.dp).clip(CircleShape).background(if (on) CeliumColors.Accent else androidx.compose.ui.graphics.Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) { LineIcon(icon, size = 22.dp, color = if (on) CeliumColors.OnAccent else CeliumColors.TextPrimary) }
                AnimatedVisibility(on, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                    BasicText(t.label, Modifier.padding(start = Space.s + 2.dp, end = Space.m), style = CeliumType.Body.copy(fontWeight = FontWeight.Medium))
                }
            }
        }
    }
}

/** The tab bar folded into one glass circle showing the current tab (bar merged with the mini player). */
@Composable
fun CompactTab(current: Tab, onExpand: () -> Unit, modifier: Modifier = Modifier, dot: Modifier = Modifier) {
    val icon = when (current) { Tab.Home -> Icon.Home; Tab.Search -> Icon.Search; Tab.Library -> Icon.Library }
    Box(
        modifier.size(56.dp).glass(CircleShape).glassCard(CircleShape).clickable(role = Role.Button, onClick = onExpand)
            .semantics { contentDescription = "${current.label}. Show tabs" }.padding(5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(dot.size(46.dp).clip(CircleShape).background(CeliumColors.Accent), contentAlignment = Alignment.Center) {
            LineIcon(icon, size = 20.dp, color = CeliumColors.OnAccent)
        }
    }
}
