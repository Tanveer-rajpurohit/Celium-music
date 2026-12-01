package app.celium.music.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.celium.music.AppContainer
import app.celium.music.data.AudioQuality
import app.celium.music.sources.ytmusic.Languages
import app.celium.music.ui.components.APP_NAME
import app.celium.music.ui.components.CeliumSwitch
import app.celium.music.ui.components.Icon
import app.celium.music.ui.components.LineIcon
import app.celium.music.ui.components.ScreenTitle
import app.celium.music.ui.components.SheetAction
import app.celium.music.ui.components.TopBar
import app.celium.music.ui.theme.AccentChoice
import app.celium.music.ui.theme.CeliumColors
import app.celium.music.ui.theme.CeliumType
import app.celium.music.ui.theme.FontChoice
import app.celium.music.ui.theme.GlassLevel
import app.celium.music.ui.theme.PlayerBackground
import app.celium.music.ui.theme.Space
import app.celium.music.ui.theme.ThemeMode
import kotlinx.coroutines.launch

/** Regions offered for charts (F033). "" = follow the device. */
private val REGIONS = listOf("" to "Device", "IN" to "India", "US" to "United States", "GB" to "United Kingdom", "PK" to "Pakistan", "CA" to "Canada", "AU" to "Australia", "AE" to "UAE", "DE" to "Germany", "BR" to "Brazil", "MX" to "Mexico", "KR" to "South Korea", "JP" to "Japan")

private enum class Page(val title: String, val icon: Icon) {
    Appearance("Appearance", Icon.Palette), Music("Your music", Icon.Sparkle), Playback("Playback", Icon.Play),
    Lyrics("Lyrics", Icon.Lyrics), Connections("Connections", Icon.Radio), Storage("Storage & backup", Icon.Download), About("About", Icon.Album),
}

/**
 * Settings (F114), minimal (reference: Celium / Mihon): a list of categories with a one-line
 * summary, each opening a page of plain rows. Choices open the app's bottom sheet ([onMenu]).
 * Every option changes behaviour; appearance applies instantly.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun SettingsScreen(
    c: AppContainer,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onFeedChanged: () -> Unit,
    onToast: (String) -> Unit,
    onEditArtists: () -> Unit = {},
    onOpenDiagnostics: (() -> Unit)? = null,
    onMenu: (String, List<SheetAction>) -> Unit = { _, _ -> },
    /** Asks for text (title, initial value) and returns it to the callback. */
    onPrompt: (String, String, (String) -> Unit) -> Unit = { _, _, _ -> },
    onEditLanguages: () -> Unit = {},
    onExportBackup: (() -> Unit)? = null,
    onImportBackup: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val look by c.appearance.state.collectAsState()
    var page by rememberSaveable { mutableStateOf<Page?>(null) }
    var langs by remember { mutableStateOf<List<String>>(emptyList()) }
    var region by remember { mutableStateOf("") }
    var wifi by remember { mutableStateOf(AudioQuality.High) }
    var mobile by remember { mutableStateOf(AudioQuality.Normal) }
    var normalize by remember { mutableStateOf(true) }
    var autoplay by remember { mutableStateOf(true) }
    var speed by remember { mutableStateOf(1f) }
    var skipSilence by remember { mutableStateOf(false) }
    var eq by remember { mutableStateOf<Int?>(null) }
    var bass by remember { mutableStateOf(0) }
    var fade by remember { mutableStateOf(0L) }
    var favs by remember { mutableStateOf<List<String>>(emptyList()) }
    var lbUser by remember { mutableStateOf<String?>(null) }
    var pairedPc by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }
    var showLicense by remember { mutableStateOf(false) }
    val downloadBytes by c.downloads.totalBytes.collectAsState(0L)
    val accounts by c.accounts.state.collectAsState()
    var spotifyId by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        langs = c.settings.languages(c.region).map { it.code }
        region = c.settings.regionOverride().orEmpty()
        wifi = c.settings.quality(metered = false); mobile = c.settings.quality(metered = true)
        normalize = c.settings.normalize(); autoplay = c.settings.autoplay()
        speed = c.settings.speed(); skipSilence = c.settings.skipSilence()
        eq = c.settings.equalizer(); bass = c.settings.bassBoost(); fade = c.settings.fadeMs()
        favs = c.settings.favouriteArtists()
        lbUser = c.settings.listenBrainzUser()
        pairedPc = c.syncClient.paired()?.name
        spotifyId = c.accounts.spotifyClientId()
    }
    BackHandler(enabled = page != null) { page = null }

    fun <T> choose(title: String, options: List<T>, label: (T) -> String, current: T, onPick: (T) -> Unit) =
        onMenu(title, options.map { o -> SheetAction(if (o == current) Icon.Check else Icon.ChevronRight, label(o)) { onPick(o) } })

    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item { TopBar(onBack = { if (page != null) page = null else onBack() }) }
        item { ScreenTitle(page?.title ?: "Settings", Modifier.padding(horizontal = Space.m, vertical = Space.s)) }
        when (page) {
            null -> {
                val summary = mapOf(
                    Page.Appearance to "${look.theme.label} · ${if (look.dynamicAccent) "Album colours" else look.accent.label} · ${look.font.label}",
                    Page.Music to "${langs.mapNotNull(Languages::byCode).joinToString { it.label }}${if (favs.isNotEmpty()) " · ${favs.size} artists" else ""}",
                    Page.Playback to "${wifi.label.substringBefore(" (")} on Wi-Fi · ${if (speed == 1f) "Normal speed" else "${speed}x"}",
                    Page.Lyrics to "Text size ${(look.lyricsScale * 100).toInt()}% · LRCLIB, YouTube Music",
                    Page.Connections to listOfNotNull(
                        accounts.youtube.name?.takeIf { accounts.youtube.connected }?.let { "YouTube Music: $it" },
                        accounts.spotify.name?.takeIf { accounts.spotify.connected }?.let { "Spotify: $it" },
                        c.syncHost?.let { "Phones pair with code ${it.code}" } ?: (pairedPc?.let { "Synced with $it" } ?: "Phone & PC sync"),
                        lbUser?.let { "ListenBrainz: $it" },
                    ).joinToString(" · "),
                    Page.Storage to "Backup & restore · downloads use ${formatBytes(downloadBytes)}",
                    Page.About to "$APP_NAME ${c.appVersion}",
                )
                Page.entries.forEach { p -> item(p.name) { CategoryRow(p.icon, p.title, summary[p].orEmpty()) { page = p } } }
            }
            Page.Appearance -> {
                heading("Look")
                item { Row("Theme", look.theme.label) { choose("Theme", ThemeMode.entries, { it.label }, look.theme) { v -> c.appearance.update { it.copy(theme = v) } } } }
                item { Row("Accent colour", if (look.dynamicAccent) "From album art" else look.accent.label) {
                    onMenu("Accent colour", listOf(SheetAction(if (look.dynamicAccent) Icon.Check else Icon.Sparkle, "From album art") { c.appearance.update { it.copy(dynamicAccent = true) } }) +
                        AccentChoice.entries.map { a -> SheetAction(if (!look.dynamicAccent && a == look.accent) Icon.Check else Icon.Palette, a.label) { c.appearance.update { it.copy(accent = a, dynamicAccent = false) } } })
                } }
                item { Row("Headings font", look.font.label) { choose("Headings font", FontChoice.entries, { it.label }, look.font) { v -> c.appearance.update { it.copy(font = v) } } } }
                heading("Surfaces")
                item { Row("Glass", look.glass.label) { choose("Glass", GlassLevel.entries, { it.label }, look.glass) { v -> c.appearance.update { it.copy(glass = v) } } } }
                item { Row("Player background", look.playerBackground.label) { choose("Player background", PlayerBackground.entries, { it.label }, look.playerBackground) { v -> c.appearance.update { it.copy(playerBackground = v) } } } }
                item { Toggle("Film grain", "Subtle texture over the background", look.grain) { v -> c.appearance.update { it.copy(grain = v) } } }
                heading("Motion")
                item { Toggle("Breathing album art", "Art gently pulses while music plays", look.breathingArt) { v -> c.appearance.update { it.copy(breathingArt = v) } } }
                item { Toggle("Swipe actions on songs", "Right: play next · Left: remove", look.swipeActions) { v -> c.appearance.update { it.copy(swipeActions = v) } } }
                item { Toggle("Reduce motion", "Fewer animations, still planets", look.reduceMotion) { v -> c.appearance.update { it.copy(reduceMotion = v) } } }
            }
            Page.Music -> {
                heading("Taste")
                item { Row("Languages", langs.mapNotNull(Languages::byCode).joinToString { it.label }, onClick = onEditLanguages) }
                item { Row("Favourite artists", if (favs.isEmpty()) "None picked yet" else favs.take(4).joinToString() + if (favs.size > 4) " +${favs.size - 4}" else "", onClick = onEditArtists) }
                item { Row("Region", REGIONS.firstOrNull { it.first == region }?.second ?: "Device") {
                    choose("Region for charts", REGIONS, { it.second }, REGIONS.firstOrNull { it.first == region } ?: REGIONS.first()) { (code, name) ->
                        region = code
                        scope.launch { c.settings.setRegion(code.ifEmpty { null }); c.applyRegion(); onFeedChanged(); onToast("Region: $name") }
                    }
                } }
                heading("Suggestions")
                item { Row("Reset \"Not interested\"", "Hidden songs and artists can be suggested again") { scope.launch { c.settings.clearNotInterested(); onToast("Done. Hidden songs can come back.") } } }
            }
            Page.Playback -> {
                heading("Quality")
                item { Row("On Wi-Fi", wifi.label) { choose("Quality on Wi-Fi", AudioQuality.entries, { it.label }, wifi) { v -> wifi = v; scope.launch { c.settings.setQuality(false, v) } } } }
                item { Row("On mobile data", mobile.label) { choose("Quality on mobile data", AudioQuality.entries, { it.label }, mobile) { v -> mobile = v; scope.launch { c.settings.setQuality(true, v) } } } }
                item { Note("High plays the best stream YouTube Music offers a guest.") }
                heading("Playing")
                item { Row("Speed", if (speed == 1f) "Normal" else "${speed}x") {
                    choose("Speed", listOf(0.5f, 0.75f, 0.9f, 1f, 1.1f, 1.25f, 1.5f, 2f), { if (it == 1f) "Normal" else "${it}x" }, speed) { v ->
                        speed = v; c.audioPlayer.setSpeed(v); scope.launch { c.settings.setSpeed(v) }
                    }
                } }
                item { Row("Fade between songs", if (fade == 0L) "Off" else "${fade / 1000} s") {
                    choose("Fade between songs", listOf(0L, 2_000L, 4_000L, 6_000L, 8_000L), { if (it == 0L) "Off" else "${it / 1000} seconds" }, fade) { v ->
                        fade = v; c.playback.fadeMs = v; scope.launch { c.settings.setFadeMs(v) }
                    }
                } }
                item { Toggle("Skip silence", "Cuts quiet gaps in songs", skipSilence) { v -> skipSilence = v; c.audioPlayer.setSkipSilence(v); scope.launch { c.settings.setSkipSilence(v) } } }
                val presets = c.audioPlayer.equalizerPresets
                heading("Sound")
                if (presets.isEmpty()) item { Note("This device doesn't offer an equaliser to apps.") }
                else item { Row("Equaliser", eq?.let { presets.getOrNull(it) } ?: "Off") {
                    val options: List<Int?> = listOf<Int?>(null) + presets.indices.toList()
                    choose("Equaliser", options, { i -> i?.let { presets[it] } ?: "Off" }, eq) { v -> eq = v; c.audioPlayer.setEqualizer(v); scope.launch { c.settings.setEqualizer(v) } }
                } }
                item { Row("Bass boost", when (bass) { 0 -> "Off"; in 1..400 -> "Light"; in 401..750 -> "Medium"; else -> "Strong" }) {
                    choose("Bass boost", listOf(0, 300, 600, 1000), { when (it) { 0 -> "Off"; 300 -> "Light"; 600 -> "Medium"; else -> "Strong" } }, bass) { v -> bass = v; c.audioPlayer.setBassBoost(v); scope.launch { c.settings.setBassBoost(v) } }
                } }
                item { Toggle("Even out volume", "Songs play at a similar loudness", normalize) { v -> normalize = v; c.playback.normalize = v; scope.launch { c.settings.setNormalize(v) } } }
                item { Toggle("Autoplay similar songs", "Keep playing when the queue ends", autoplay) { v -> autoplay = v; c.playback.autoplay = v; scope.launch { c.settings.setAutoplay(v) } } }
            }
            Page.Lyrics -> {
                heading("Display")
                item { Row("Text size", "${(look.lyricsScale * 100).toInt()}%") {
                    choose("Lyrics text size", listOf(0.8f, 1f, 1.2f, 1.4f, 1.6f), { "${(it * 100).toInt()}%" }, look.lyricsScale) { v -> c.appearance.update { it.copy(lyricsScale = v) } }
                } }
                item { Note("Synced lyrics come from LRCLIB; when it has none, Sona shows YouTube Music's own lyrics (not synced). Tap a line to jump there; Full screen follows the song.") }
            }
            Page.Connections -> {
                heading("Accounts")
                val yt = accounts.youtube
                val bridge = c.accounts.auth
                when {
                    yt.connected -> item { Row("YouTube Music", accountLine(yt)) {
                        onMenu("YouTube Music · ${yt.name.orEmpty()}", listOf(
                            SheetAction(Icon.Radio, "Sync now") { c.accounts.syncYouTube() },
                            SheetAction(Icon.Close, "Sign out") { scope.launch { c.accounts.signOutYouTube(); onToast("Signed out. YouTube playlists and likes were removed; your own stay.") } },
                        ))
                    } }
                    bridge?.canSignInYouTube == true -> item { Row("YouTube Music", yt.progress ?: "Sign in to bring in your playlists, liked songs and personal home") {
                        scope.launch { c.accounts.signInYouTube() }
                    } }
                    else -> item { Row("YouTube Music", "Sign in on your phone. Your YouTube playlists and likes reach this PC with Phone & PC sync.") {} }
                }
                yt.error?.let { e -> item { Note(e) } }

                val sp = accounts.spotify
                if (sp.connected) {
                    item { Row("Spotify", accountLine(sp)) {
                        onMenu("Spotify · ${sp.name.orEmpty()}", listOf(
                            SheetAction(Icon.Radio, "Sync now") { c.accounts.syncSpotify() },
                            SheetAction(Icon.Close, "Disconnect") { scope.launch { c.accounts.disconnectSpotify(); onToast("Spotify disconnected. Its playlists and likes were removed.") } },
                        ))
                    } }
                } else {
                    item { Row("Spotify", sp.progress ?: if (spotifyId.isBlank()) "Add a client ID below first" else "Connect to bring in all your playlists and liked songs") {
                        if (spotifyId.isBlank()) onToast("Add your Spotify client ID first.") else scope.launch { c.accounts.connectSpotify() }
                    } }
                    item { Row("Spotify client ID", spotifyId.ifBlank { "Not set" }) {
                        onPrompt("Spotify client ID", spotifyId) { id -> scope.launch { c.accounts.setSpotifyClientId(id); spotifyId = c.accounts.spotifyClientId() } }
                    } }
                    item { Note("Create a free app at developer.spotify.com, add the redirect URIs ${app.celium.music.sources.spotify.SpotifyConfig.ANDROID_REDIRECT} and ${app.celium.music.sources.spotify.SpotifyConfig.DESKTOP_REDIRECT}, add your Spotify email under User Management, then paste its client ID here.") }
                }
                sp.error?.let { e -> item { Note(e) } }
                item { Note("Accounts only bring your library in. Songs always play as a guest, so your accounts are never used for playback.") }

                heading("Phone & PC")
                val host = c.syncHost
                if (host != null) {
                    item { Row("This PC", host.name) {} }
                    item { Row("Pairing code", host.code) {} }
                    item { Row("Paired phones", if (host.pairedCount == 0) "None yet" else "${host.pairedCount}") {} }
                    item { Note("On your phone: Settings > Connections > Connect to PC, with both on the same Wi-Fi. Likes, playlists and history then sync, and you can hand songs over.") }
                } else if (pairedPc != null) {
                    item { Row("Connected to ${pairedPc}", "Likes, playlists and history sync over Wi-Fi") {} }
                    item { Row("Sync now", "Same Wi-Fi as the PC, with Sona open there") {
                        scope.launch {
                            try { val r = c.syncClient.syncNow(); onToast("Synced. From the PC: ${r.liked} likes, ${r.playlists} playlists, ${r.plays} plays.") }
                            catch (e: kotlinx.coroutines.CancellationException) { throw e }
                            catch (e: IllegalStateException) { onToast(e.message ?: "Couldn't sync.") }
                            catch (e: Exception) { onToast("Couldn't reach the PC. Is Sona open there and on the same Wi-Fi?") }
                        }
                    } }
                    item { Row("Disconnect PC", null) { scope.launch { c.syncClient.unpair(); pairedPc = null; onToast("Disconnected from the PC") } } }
                } else {
                    item { Row(if (searching) "Looking for PCs…" else "Connect to PC", "Open Sona on your PC, same Wi-Fi") {
                        if (searching) return@Row
                        searching = true
                        scope.launch {
                            val found = try { app.celium.music.sync.discoverPcs() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { emptyList() }
                            searching = false
                            if (found.isEmpty()) { onToast("No PC found. Open Sona on the PC and check both are on the same Wi-Fi."); return@launch }
                            onMenu("Choose your PC", found.map { pc ->
                                SheetAction(Icon.Radio, "${pc.name} · ${pc.host}") {
                                    onPrompt("Code shown on ${pc.name} (Settings > Connections)", "") { code ->
                                        scope.launch {
                                            try {
                                                val p = c.syncClient.pair(pc, code); pairedPc = p.name
                                                val r = c.syncClient.syncNow()
                                                onToast("Paired with ${p.name}. From the PC: ${r.liked} likes, ${r.playlists} playlists.")
                                            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                            catch (e: IllegalStateException) { onToast(e.message ?: "Couldn't pair.") }
                                            catch (e: Exception) { onToast("Couldn't reach ${pc.name}. Check the Wi-Fi and try again.") }
                                        }
                                    }
                                }
                            })
                        }
                    } }
                }
                heading("Scrobbling")
                item { Row("ListenBrainz", lbUser?.let { "Connected as $it · tap to change" } ?: "Paste your user token (listenbrainz.org > Settings)") {
                    onPrompt("ListenBrainz user token", "") { token ->
                        scope.launch {
                            val user = try { c.listenBrainz.validate(token) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { onToast("Couldn't reach ListenBrainz. Check your connection."); return@launch }
                            if (user == null) onToast("That token isn't valid. Copy it again from listenbrainz.org > Settings.")
                            else { c.settings.setListenBrainzToken(token.trim()); c.settings.setListenBrainzUser(user); lbUser = user; onToast("Scrobbling to ListenBrainz as $user") }
                        }
                    }
                } }
                if (lbUser != null) item { Row("Disconnect ListenBrainz", null) { scope.launch { c.settings.setListenBrainzToken(null); c.settings.setListenBrainzUser(null); lbUser = null; onToast("ListenBrainz disconnected") } } }
                item { Note("A song counts when you finish it or play at least half (up to 4 minutes). The token stays on this device.") }
            }
            Page.Storage -> {
                heading("Backup")
                onExportBackup?.let { item { Row("Export backup", "Likes, playlists, history and settings as one JSON file", onClick = it) } }
                onImportBackup?.let { item { Row("Import backup", "Restore from a Sona backup file (merge or replace)", onClick = it) } }
                item { Note("Use a backup to move to a new phone or to your PC. Tokens are never included.") }
                heading("Downloads")
                item { Row("Space used", formatBytes(downloadBytes)) {} }
                item { Row("Delete all downloads", "Frees ${formatBytes(downloadBytes)}") { scope.launch { c.downloads.removeAll(); onToast("Downloads deleted") } } }
                heading("History")
                item { Row("Clear listening history", "Resets Recently played and your stats") { scope.launch { c.library.clearHistory(); onToast("History cleared") } } }
                item { Row("Clear search history", null) { scope.launch { c.settings.clearRecentSearches(); onToast("Search history cleared") } } }
            }
            Page.About -> {
                item { Note("$APP_NAME ${c.appVersion}. Plays YouTube Music as a guest; your account is never used for playback. Not affiliated with Google or YouTube.") }
                item { Row(if (showLicense) "Hide licenses" else "Licenses", "GPL-3.0 and third-party credits") { showLicense = !showLicense } }
                if (showLicense) item { Note(LICENSES) }
                onOpenDiagnostics?.let { open -> item { Row("Diagnostics", "Network and playback checks", onClick = open) } }
            }
        }
    }
}

private fun LazyListScope.heading(text: String) = item("h:$text") {
    BasicText(text.uppercase(), Modifier.padding(start = Space.l, end = Space.l, top = Space.l, bottom = Space.xs).semantics { heading() }, style = CeliumType.Kicker.copy(color = CeliumColors.Accent))
}

/** Category on the main page: outlined icon, title, summary of current values, chevron. */
@Composable
private fun CategoryRow(icon: Icon, title: String, summary: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.l, vertical = Space.m),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) { LineIcon(icon, size = 20.dp) }
    Column(Modifier.padding(start = Space.m).weight(1f)) {
        BasicText(title, style = CeliumType.Headline)
        BasicText(summary, style = CeliumType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    LineIcon(Icon.ChevronRight, size = 18.dp, color = CeliumColors.TextSecondary)
}

/** A plain row: title, current value / hint underneath. */
@Composable
private fun Row(title: String, value: String?, onClick: () -> Unit) = Column(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = Space.l, vertical = Space.s + 2.dp),
    verticalArrangement = Arrangement.Center,
) {
    BasicText(title, style = CeliumType.Body)
    value?.takeIf { it.isNotBlank() }?.let { BasicText(it, style = CeliumType.Caption, maxLines = 2, overflow = TextOverflow.Ellipsis) }
}

@Composable
private fun Toggle(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) = androidx.compose.foundation.layout.Row(
    Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!checked) }.heightIn(min = 56.dp).padding(horizontal = Space.l, vertical = Space.s),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(end = Space.m)) {
        BasicText(title, style = CeliumType.Body)
        BasicText(hint, style = CeliumType.Caption)
    }
    CeliumSwitch(checked)
}

@Composable
private fun Note(text: String) = BasicText(text, Modifier.padding(horizontal = Space.l, vertical = Space.s), style = CeliumType.Caption)

/** "Signed in as X · 12 playlists · 340 liked songs · synced 5 min ago", or live progress. */
private fun accountLine(a: app.celium.music.account.AccountStatus): String = a.progress ?: listOfNotNull(
    a.name?.let { "Signed in as $it" },
    a.summary,
    a.lastSyncAt.takeIf { it > 0 }?.let { "synced ${ago(it)}" },
).joinToString(" · ")

private fun ago(t: Long): String {
    val min = (kotlin.time.Clock.System.now().toEpochMilliseconds() - t) / 60_000
    return when {
        min < 1 -> "just now"
        min < 60 -> "$min min ago"
        min < 24 * 60 -> "${min / 60} h ago"
        else -> "${min / (24 * 60)} days ago"
    }
}

private fun formatBytes(b: Long): String = when {
    b >= 1_073_741_824L -> "${(b / 107_374_182L) / 10.0} GB"
    b >= 1_048_576L -> "${b / 1_048_576L} MB"
    b > 0 -> "${b / 1024L} KB"
    else -> "nothing"
}

private val LICENSES = """
$APP_NAME is free software under the GNU General Public License v3.0.

Built with code and ideas from: Echo Music and Metrolist (GPL-3.0), Echo by brahmkshatriya (Unabandon Public License), NewPipeExtractor (GPL-3.0).
Libraries: Kotlin, kotlinx.coroutines, kotlinx.serialization, Compose Multiplatform, Ktor, Coil, SQLDelight, AndroidX Media3, Kyant Backdrop (Apache-2.0).
Fonts: Space Grotesk, Inter and Jersey 10 (SIL Open Font License 1.1). Pixel art and photos supplied for this app.
Lyrics: LRCLIB. Music: YouTube Music, accessed as a guest.
Full texts: LICENSE and CREDITS.md in the source repository.
""".trim()
