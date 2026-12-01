package app.celium.music.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.celium.music.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val files = ActivityFilePorter(this) // must register before the activity starts
        AndroidAuthBridge.deliverSpotify(intent)
        setContent { App((application as CeliumApp).container, files) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        returnedFromSpotify = AndroidAuthBridge.deliverSpotify(intent)
    }

    private var returnedFromSpotify = false

    override fun onResume() {
        super.onResume()
        AndroidAuthBridge.current = java.lang.ref.WeakReference(this)
        // Back in the app without the browser's reply: the Spotify login was abandoned.
        if (!returnedFromSpotify) AndroidAuthBridge.cancelSpotifyIfWaiting()
        returnedFromSpotify = false
        (application as CeliumApp).container.onResume()
    }
}
