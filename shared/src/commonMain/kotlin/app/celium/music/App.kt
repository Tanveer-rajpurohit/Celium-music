package app.celium.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.celium.music.ui.home.HomeScreen

/** Root of the app, shared by Android and desktop. Opens on Home. */
@Composable
fun App() {
    HomeScreen(Modifier.fillMaxSize().background(Color(0xFF0B0B0F)))
}
