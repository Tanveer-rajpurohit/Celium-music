package app.celium.music.desktop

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

fun main() {
    val debugNetwork = System.getProperty("celium.debugNetwork") == "true"
    val container = AppContainer(
        database = createDesktopDatabase(),
        httpEngine = OkHttp.create(),
        io = Dispatchers.IO,
        audioPlayer = UnavailableAudioPlayer(),
        isDebug = System.getProperty("celium.debug") != "false",
        debugNetworkLog = if (debugNetwork) { e -> println("[net] ${e.lane} ${e.method} ${e.url} headers=${e.headerNames}") } else null,
    )
    container.region = java.util.Locale.getDefault().country.ifBlank { "US" }
    container.onAppStart { e -> System.err.println("Guest session setup failed: ${e.message}") }

    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Celium Music",
            state = rememberWindowState(width = 1280.dp, height = 820.dp),
        ) {
            App(container)
        }
    }
}
