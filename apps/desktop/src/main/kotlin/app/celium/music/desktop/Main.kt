package app.celium.music.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.celium.music.App
import app.celium.music.AppContainer
import app.celium.music.data.createDesktopDatabase
import app.celium.music.player.UnavailableAudioPlayer
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.Dispatchers

/** Space play/pause, Ctrl+→/← next/previous, Ctrl+↑/↓ seek ±10 s, and the keyboard's media keys. */
private fun handleShortcut(e: KeyEvent, c: AppContainer): Boolean {
    val p = c.playback
    val pos = c.audioPlayer.state.value.positionMs
    when {
        e.key == Key.Spacebar || e.key == Key.MediaPlayPause -> p.togglePause()
        e.key == Key.MediaNext || (e.isCtrlPressed && e.key == Key.DirectionRight) -> p.next()
        e.key == Key.MediaPrevious || (e.isCtrlPressed && e.key == Key.DirectionLeft) -> p.previous()
        e.isCtrlPressed && e.key == Key.DirectionUp -> p.seekTo(pos + 10_000)
        e.isCtrlPressed && e.key == Key.DirectionDown -> p.seekTo((pos - 10_000).coerceAtLeast(0))
        else -> return false
    }
    return true
}

fun main() {
    val debugNetwork = System.getProperty("celium.debugNetwork") == "true"
    val container = AppContainer(
        database = createDesktopDatabase(),
        httpEngine = OkHttp.create {
            // Home loads ~30 pages from one host at launch. OkHttp's default of 5 per host queued
            // most of them; HTTP/2 carries them all on one connection, so let them run together.
            config { dispatcher(okhttp3.Dispatcher().apply { maxRequestsPerHost = 16; maxRequests = 64 }) }
        },
        io = Dispatchers.IO,
        audioPlayer = VlcAudioPlayer.createOrNull() ?: UnavailableAudioPlayer(),
        isDebug = System.getProperty("celium.debug") != "false",
        appVersion = System.getProperty("celium.version") ?: "dev",
        downloadsDir = java.io.File(app.celium.music.data.desktopDataDir(), "downloads").absolutePath,
        deviceRegion = java.util.Locale.getDefault().country.ifBlank { "US" },
        secrets = app.celium.music.account.FileSecretStore(app.celium.music.data.desktopDataDir()),
        debugNetworkLog = if (debugNetwork) { e -> println("[net] ${e.lane} ${e.method} ${e.url} headers=${e.headerNames}") } else null,
    )
    // Phones on the same Wi-Fi can pair, sync and hand off playback (Settings > Connections).
    val sync = SyncServer(container)
    try { sync.start(); container.syncHost = sync } catch (e: java.net.BindException) {
        System.err.println("Wi-Fi sync is off: port ${app.celium.music.sync.SyncProtocol.HTTP_PORT} is in use.")
    }
    container.accounts.auth = DesktopAuthBridge()
    container.onAppStart { e -> System.err.println("Guest session setup failed: ${e.message}") }

    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Sona",
            icon = app.celium.music.ui.components.appIconPainter(),
            state = rememberWindowState(width = 1280.dp, height = 820.dp),
            // Shortcuts (F054). onKeyEvent runs only if nothing focused used the key, so typing a space in search still works.
            onKeyEvent = { e -> e.type == KeyEventType.KeyDown && handleShortcut(e, container) },
        ) {
            App(container, DialogFilePorter())
        }
    }
}
