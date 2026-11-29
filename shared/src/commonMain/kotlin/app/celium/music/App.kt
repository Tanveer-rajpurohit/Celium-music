package app.celium.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.lifecycle.viewmodel.compose.viewModel
import app.celium.music.ui.diagnostics.DiagnosticsScreen
import app.celium.music.ui.diagnostics.DiagnosticsViewModel
import app.celium.music.ui.home.HomeScreen
import app.celium.music.ui.theme.CeliumColors

private enum class Screen { Home, Diagnostics }

/** Root of the app, shared by Android and desktop. Opens on Home. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class) // BackHandler
@Composable
fun App(container: AppContainer) {
    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    val modifier = Modifier.fillMaxSize().background(CeliumColors.Background)
    when (screen) {
        Screen.Home -> HomeScreen(
            modifier,
            onOpenDiagnostics = if (container.isDebug) ({ screen = Screen.Diagnostics }) else null,
        )
        Screen.Diagnostics -> {
            BackHandler { screen = Screen.Home }
            DiagnosticsScreen(viewModel { DiagnosticsViewModel(container) }, onBack = { screen = Screen.Home })
        }
    }
}
