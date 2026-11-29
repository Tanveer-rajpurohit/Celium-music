package app.celium.music.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import app.celium.music.sources.ytmusic.Languages
import app.celium.music.sources.ytmusic.MusicLanguage
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space

/** First-launch language picker (F123). Skipping keeps the region defaults. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanguageScreen(initial: List<MusicLanguage>, onDone: (List<String>?) -> Unit) {
    val picked = remember { mutableStateListOf(*initial.map { it.code }.toTypedArray()) }
    Column(
        Modifier.fillMaxSize().background(CeliumColors.Background).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        BasicText("What do you listen to?", Modifier.semantics { heading() }, style = CeliumType.Display)
        BasicText("Pick your languages. Celium builds your feed from them. You can change this later.", style = CeliumType.Body.copy(color = CeliumColors.TextSecondary))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Languages.ALL.forEach { lang ->
                val on = lang.code in picked
                BasicText(
                    lang.label,
                    Modifier.clip(RoundedCornerShape(Radius.l))
                        .background(if (on) CeliumColors.Accent else CeliumColors.Surface)
                        .clickable(role = Role.Checkbox) { if (on) picked.remove(lang.code) else picked.add(lang.code) }
                        .semantics { selected = on }
                        .heightIn(min = Size.touchTarget)
                        .padding(horizontal = Space.m, vertical = Space.s + Space.xs),
                    style = CeliumType.Body,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            ActionButton("Continue", enabled = picked.isNotEmpty()) { onDone(picked.toList()) }
            ActionButton("Skip") { onDone(null) }
        }
    }
}
