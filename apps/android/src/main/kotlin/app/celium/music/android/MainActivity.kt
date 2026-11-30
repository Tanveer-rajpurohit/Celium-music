package app.celium.music.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.celium.music.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { App((application as CeliumApp).container) }
    }

    override fun onResume() {
        super.onResume()
        (application as CeliumApp).container.onResume()
    }
}
