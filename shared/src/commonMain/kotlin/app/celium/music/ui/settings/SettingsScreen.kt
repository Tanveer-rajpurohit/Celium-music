package app.celium.music.ui.settings

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.celium.music.AppContainer
import app.celium.music.data.AudioQuality
import app.celium.music.sources.ytmusic.Languages
import app.celium.music.ui.components.ActionButton
import app.celium.music.ui.components.ButtonStyle
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.LineIcon
import app.celium.music.ui.components.SwitchRow
import app.celium.music.ui.components.TopBar
import app.celium.music.ui.components.glassCard
import app.celium.music.ui.theme.AccentChoice
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.FontChoice
import app.celium.music.ui.theme.GlassLevel
import app.celium.music.ui.theme.PlayerBackground
import app.celium.music.ui.theme.Radius
import app.celium.music.ui.theme.Space
import app.celium.music.ui.theme.ThemeMode
import kotlinx.coroutines.launch

/** Regions offered for charts (F033). "" = follow the device. */
private val REGIONS = listOf("" to "Device", "IN" to "India", "US" to "United States", "GB" to "United Kingdom", "PK" to "Pakistan", "CA" to "Canada", "AU" to "Australia", "AE" to "UAE", "DE" to "Germany", "BR" to "Brazil", "MX" to "Mexico", "KR" to "South Korea", "JP" to "Japan")

/**
 * Settings (F114). Appearance changes apply instantly and are saved; every option changes
 * behaviour (no placeholders).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    c: AppContainer,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onFeedChanged: () -> Unit,
    onToast: (String) -> Unit,
    onEditArtists: () -> Unit = {},
    onOpenDiagnostics: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val look by c.appearance.state.collectAsState()
    val langs = remember { mutableStateListOf<String>() }
    var region by remember { mutableStateOf("") }
    var wifi by remember { mutableStateOf(AudioQuality.High) }
    var mobile by remember { mutableStateOf(AudioQuality.Normal) }
    var normalize by remember { mutableStateOf(true) }
    var autoplay by remember { mutableStateOf(true) }
    var favs by remember { mutableStateOf<List<String>>(emptyList()) }
    var showLicense by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        langs.clear(); langs.addAll(c.settings.languages(c.region).map { it.code })
        region = c.settings.regionOverride().orEmpty()
        wifi = c.settings.quality(metered = false); mobile = c.settings.quality(metered = true)
        normalize = c.settings.normalize(); autoplay = c.settings.autoplay()
        favs = c.settings.favouriteArtists()
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.m)) {
        item { TopBar(onBack) }
        item { app.celium.music.ui.components.ScreenTitle("Settings", Modifier.padding(horizontal = Space.m)) }

        item { Section(Icon.Palette, "Appearance") {
            Label("Theme")
            Chips(ThemeMode.entries, look.theme, { it.label }) { v -> c.appearance.update { it.copy(theme = v) } }
            Label("Accent colour")
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                AccentChoice.entries.forEach { a ->
                    Swatch(Color(a.argb), a.label, on = !look.dynamicAccent && look.accent == a) { c.appearance.update { it.copy(accent = a, dynamicAccent = false) } }
                }
            }
            SwitchRow("Match album art", look.dynamicAccent, "Accent takes the colour of the song that's playing") { v -> c.appearance.update { it.copy(dynamicAccent = v) } }
            Label("Glass")
            Chips(GlassLevel.entries, look.glass, { it.label }) { v -> c.appearance.update { it.copy(glass = v) } }
            Label("Player background")
            Chips(PlayerBackground.entries, look.playerBackground, { it.label }) { v -> c.appearance.update { it.copy(playerBackground = v) } }
            Label("Headings font")
            Chips(FontChoice.entries, look.font, { it.label }) { v -> c.appearance.update { it.copy(font = v) } }
            Label("Lyrics size")
            Chips(listOf(0.8f, 1f, 1.2f, 1.4f, 1.6f), look.lyricsScale, { "${(it * 100).toInt()}%" }) { v -> c.appearance.update { it.copy(lyricsScale = v) } }
            SwitchRow("Film grain", look.grain, "Subtle texture over the background") { v -> c.appearance.update { it.copy(grain = v) } }
            SwitchRow("Breathing album art", look.breathingArt, "Art gently pulses while music plays") { v -> c.appearance.update { it.copy(breathingArt = v) } }
            SwitchRow("Swipe actions on songs", look.swipeActions, "Swipe right to play next, left to remove") { v -> c.appearance.update { it.copy(swipeActions = v) } }
            SwitchRow("Reduce motion", look.reduceMotion, "Fewer animations") { v -> c.appearance.update { it.copy(reduceMotion = v) } }
        } }

        item { Section(Icon.Sparkle, "Your music") {
            Label("Languages")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Languages.ALL.forEach { l -> Chip(l.native, l.code in langs) { if (l.code in langs) { if (langs.size > 1) langs.remove(l.code) } else langs.add(l.code) } }
            }
            ActionButton("Save languages", icon = Icon.Check) { scope.launch { c.settings.setLanguages(langs.toList()); onFeedChanged(); onToast("Languages saved. Home is refreshing.") } }
            Label("Favourite artists")
            BasicText(if (favs.isEmpty()) "None picked yet." else favs.joinToString(", "), style = CeliumType.Body)
            ActionButton("Change artists", icon = Icon.Person, onClick = onEditArtists)
        } }

        item { Section(Icon.Radio, "Region") {
            BasicText("Used for charts and new releases.", style = CeliumType.Caption)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                REGIONS.forEach { (code, name) -> Chip(name, region == code) {
                    region = code
                    scope.launch { c.settings.setRegion(code.ifEmpty { null }); c.applyRegion(); onFeedChanged(); onToast("Region: $name") }
                } }
            }
        } }

        item { Section(Icon.Play, "Playback") {
            Label("Wi-Fi quality")
            Chips(AudioQuality.entries, wifi, { it.label.substringBefore(" (") }) { v -> wifi = v; scope.launch { c.settings.setQuality(false, v) } }
            Label("Mobile data quality")
            Chips(AudioQuality.entries, mobile, { it.label.substringBefore(" (") }) { v -> mobile = v; scope.launch { c.settings.setQuality(true, v) } }
            BasicText("High = best available · Normal ≈ 128 kbps · Data saver ≈ 64 kbps. Applies from the next song.", style = CeliumType.Caption)
            SwitchRow("Even out volume", normalize, "Songs play at a similar loudness") { v -> normalize = v; c.playback.normalize = v; scope.launch { c.settings.setNormalize(v) } }
            SwitchRow("Autoplay similar songs", autoplay, "Keep playing when the queue ends") { v -> autoplay = v; c.playback.autoplay = v; scope.launch { c.settings.setAutoplay(v) } }
        } }

        item { Section(Icon.Trash, "Storage") {
            ActionButton("Clear listening history", icon = Icon.Timer) { scope.launch { c.library.clearHistory(); onToast("History cleared") } }
            ActionButton("Clear search history", icon = Icon.Search) { scope.launch { c.settings.clearRecentSearches(); onToast("Search history cleared") } }
            ActionButton("Reset \"Not interested\"", icon = Icon.Close) { scope.launch { c.settings.clearNotInterested(); onToast("Hidden songs and artists can be suggested again") } }
        } }

        item { Section(Icon.Album, "About") {
            BasicText("${app.celium.music.ui.components.APP_NAME} ${c.appVersion}", style = CeliumType.Body)
            BasicText("Plays YouTube Music as a guest; your account is never used for playback. Not affiliated with Google or YouTube.", style = CeliumType.Caption)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                ActionButton(if (showLicense) "Hide licenses" else "Licenses", style = ButtonStyle.Glass) { showLicense = !showLicense }
                onOpenDiagnostics?.let { ActionButton("Diagnostics", style = ButtonStyle.Glass, onClick = it) }
            }
            if (showLicense) BasicText(LICENSES, style = CeliumType.Caption)
        } }
    }
}

@Composable
private fun Section(icon: Icon, title: String, content: @Composable () -> Unit) = Column(
    Modifier.padding(horizontal = Space.m).fillMaxWidth().then(Modifier.glassCard()).padding(Space.m),
    verticalArrangement = Arrangement.spacedBy(Space.s),
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(CeliumColors.Accent), contentAlignment = Alignment.Center) { LineIcon(icon, size = 16.dp, color = CeliumColors.OnAccent) }
        BasicText(title, Modifier.semantics { heading() }, style = CeliumType.Title)
    }
    content()
}

@Composable
private fun Label(text: String) = BasicText(text, Modifier.padding(top = Space.s), style = CeliumType.Caption)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Chips(options: List<T>, current: T, label: (T) -> String, onPick: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
        options.forEach { o -> Chip(label(o), o == current) { onPick(o) } }
    }

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) =
    ActionButton(label, icon = if (on) Icon.Check else null, style = if (on) ButtonStyle.Accent else ButtonStyle.Glass, onClick = onClick)

/** Colour dot; the picked one grows a ring. */
@Composable
private fun Swatch(color: Color, label: String, on: Boolean, onClick: () -> Unit) {
    val ring by animateDpAsState(if (on) 3.dp else 0.dp, spring(dampingRatio = 0.5f, stiffness = 500f))
    Box(
        Modifier.size(40.dp).clip(CircleShape).border(ring, CeliumColors.TextPrimary, CircleShape).padding(5.dp).clip(CircleShape).background(color)
            .clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on; contentDescription = label },
    )
}

private val LICENSES = """
Celium Music is free software under the GNU General Public License v3.0.

Built with code and ideas from: Echo Music and Metrolist (GPL-3.0), Echo by brahmkshatriya (Unabandon Public License), NewPipeExtractor (GPL-3.0).
Libraries: Kotlin, kotlinx.coroutines, kotlinx.serialization, Compose Multiplatform, Ktor, Coil, SQLDelight, AndroidX Media3, Kyant Backdrop (Apache-2.0).
Fonts: Space Grotesk, Inter and Jersey 10 (SIL Open Font License 1.1).
Lyrics: LRCLIB. Music: YouTube Music, accessed as a guest.
Full texts: LICENSE and CREDITS.md in the source repository.
""".trim()
