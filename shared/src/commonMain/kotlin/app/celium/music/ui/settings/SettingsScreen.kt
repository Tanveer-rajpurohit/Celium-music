package app.celium.music.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.celium.music.AppContainer
import app.celium.music.data.AudioQuality
import app.celium.music.sources.ytmusic.Languages
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Size
import app.celium.music.ui.theme.Space
import kotlinx.coroutines.launch

/** Regions offered for charts (F033). "" = follow the device. */
private val REGIONS = listOf("" to "Device", "IN" to "India", "US" to "United States", "GB" to "United Kingdom", "PK" to "Pakistan", "CA" to "Canada", "AU" to "Australia", "AE" to "UAE", "DE" to "Germany", "BR" to "Brazil", "MX" to "Mexico", "KR" to "South Korea", "JP" to "Japan")

/** Settings (F114): languages, region, playback, storage, about. Every option changes behaviour. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(c: AppContainer, contentPadding: PaddingValues, onBack: () -> Unit, onFeedChanged: () -> Unit, onToast: (String) -> Unit, onEditArtists: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val langs = remember { mutableStateListOf<String>() }
    var region by remember { mutableStateOf("") }
    var wifi by remember { mutableStateOf(AudioQuality.High) }
    var mobile by remember { mutableStateOf(AudioQuality.Normal) }
    var normalize by remember { mutableStateOf(true) }
    var autoplay by remember { mutableStateOf(true) }
    var showLicense by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        langs.clear(); langs.addAll(c.settings.languages(c.region).map { it.code })
        region = c.settings.regionOverride().orEmpty()
        wifi = c.settings.quality(metered = false); mobile = c.settings.quality(metered = true)
        normalize = c.settings.normalize(); autoplay = c.settings.autoplay()
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.m)) {
        item { Row(Modifier.padding(horizontal = Space.m), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            ActionButton("‹ Back", onClick = onBack); BasicText("Settings", Modifier.semantics { heading() }, style = CeliumType.Title)
        } }

        item { Section("Languages", "Your Home mixes are built from these.") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Languages.ALL.forEach { l -> Chip(l.label, l.code in langs) { if (l.code in langs) { if (langs.size > 1) langs.remove(l.code) } else langs.add(l.code) } }
            }
            ActionButton("Save languages") { scope.launch { c.settings.setLanguages(langs.toList()); onFeedChanged(); onToast("Languages saved. Home is refreshing.") } }
        } }

        item { Section("Favourite artists", "Your \"Made for you\" mix is built from them.") {
            var favs by remember { mutableStateOf<List<String>>(emptyList()) }
            LaunchedEffect(Unit) { favs = c.settings.favouriteArtists() }
            BasicText(if (favs.isEmpty()) "None picked yet." else favs.joinToString(", "), style = CeliumType.Body)
            ActionButton("Change favourite artists", onClick = onEditArtists)
        } }

        item { Section("Region", "Used for charts and new releases.") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                REGIONS.forEach { (code, name) -> Chip(name, region == code) {
                    region = code
                    scope.launch { c.settings.setRegion(code.ifEmpty { null }); c.applyRegion(); onFeedChanged(); onToast("Region: $name") }
                } }
            }
        } }

        item { Section("Playback", null) {
            Toggle("Wi-Fi quality", wifi.label) { wifi = AudioQuality.entries[(wifi.ordinal + 1) % AudioQuality.entries.size]; scope.launch { c.settings.setQuality(false, wifi) } }
            Toggle("Mobile data quality", mobile.label) { mobile = AudioQuality.entries[(mobile.ordinal + 1) % AudioQuality.entries.size]; scope.launch { c.settings.setQuality(true, mobile) } }
            Toggle("Even out volume", if (normalize) "On" else "Off") { normalize = !normalize; c.playback.normalize = normalize; scope.launch { c.settings.setNormalize(normalize) } }
            Toggle("Autoplay similar songs", if (autoplay) "On" else "Off") { autoplay = !autoplay; c.playback.autoplay = autoplay; scope.launch { c.settings.setAutoplay(autoplay) } }
            BasicText("Quality changes apply from the next song.", style = CeliumType.Caption)
        } }

        item { Section("Storage", null) {
            ActionButton("Clear listening history") { scope.launch { c.library.clearHistory(); onToast("History cleared") } }
        } }

        item { Section("About", null) {
            BasicText("Celium Music ${c.appVersion}", style = CeliumType.Body)
            BasicText("Plays YouTube Music as a guest; your account is never used for playback. Not affiliated with Google or YouTube.", style = CeliumType.Caption)
            ActionButton(if (showLicense) "Hide licenses" else "Licenses") { showLicense = !showLicense }
            if (showLicense) BasicText(LICENSES, style = CeliumType.Caption)
        } }
    }
}

@Composable
private fun Section(title: String, subtitle: String?, content: @Composable () -> Unit) = Column(
    Modifier.padding(horizontal = Space.m).fillMaxWidth().clip(RoundedCornerShape(Radius.m)).background(CeliumColors.Surface).padding(Space.m),
    verticalArrangement = Arrangement.spacedBy(Space.s),
) {
    BasicText(title, Modifier.semantics { heading() }, style = CeliumType.Headline)
    subtitle?.let { BasicText(it, style = CeliumType.Caption) }
    content()
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) = BasicText(
    label,
    Modifier.clip(RoundedCornerShape(Radius.l)).background(if (on) CeliumColors.Accent else CeliumColors.SurfaceRaised)
        .clickable(role = Role.Checkbox, onClick = onClick).semantics { selected = on }
        .heightIn(min = Size.touchTarget).padding(horizontal = Space.m, vertical = Space.s + Space.xs),
    style = CeliumType.Body,
)

@Composable
private fun Toggle(label: String, value: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.s)).clickable(role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) { stateDescription = value }.heightIn(min = Size.touchTarget).padding(vertical = Space.s),
    verticalAlignment = Alignment.CenterVertically,
) {
    BasicText(label, Modifier.weight(1f), style = CeliumType.Body)
    BasicText(value, style = CeliumType.Body.copy(color = CeliumColors.Accent))
}

private val LICENSES = """
Celium Music is free software under the GNU General Public License v3.0.

Built with code and ideas from: Echo Music and Metrolist (GPL-3.0), Echo by brahmkshatriya (Unabandon Public License), NewPipeExtractor (GPL-3.0).
Libraries: Kotlin, kotlinx.coroutines, kotlinx.serialization, Compose Multiplatform, Ktor, Coil, SQLDelight, AndroidX Media3, Kyant Backdrop (Apache-2.0).
Fonts: Space Grotesk and Inter (SIL Open Font License 1.1).
Lyrics: LRCLIB. Music: YouTube Music, accessed as a guest.
Full texts: LICENSE and CREDITS.md in the source repository.
""".trim()
