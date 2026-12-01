package app.celium.music.android

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.celium.music.account.AuthBridge
import app.celium.music.sources.spotify.SpotifyConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

/**
 * Android sign-in: YouTube through [YtLoginActivity]; Spotify in the browser, which returns to
 * [SpotifyConfig.ANDROID_REDIRECT] and lands in MainActivity (see [deliverSpotify]).
 */
class AndroidAuthBridge(private val app: Context) : AuthBridge {
    override val canSignInYouTube = true
    override val spotifyRedirect = SpotifyConfig.ANDROID_REDIRECT

    override suspend fun signInYouTube(): String? {
        val wait = CompletableDeferred<String?>().also { pendingYouTube = it }
        withContext(Dispatchers.Main) { start(Intent(app, YtLoginActivity::class.java)) }
        return wait.await()
    }

    override suspend fun clearYouTubeLogin() = withContext(Dispatchers.Main) { YtLoginActivity.clearWebLogin() }

    override suspend fun authorize(url: String): String? {
        val wait = CompletableDeferred<String?>().also { pendingSpotify = it }
        withContext(Dispatchers.Main) { start(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        return wait.await()
    }

    private fun start(intent: Intent) {
        val activity = current?.get()
        if (activity != null && !activity.isFinishing) activity.startActivity(intent)
        else app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    companion object {
        private var pendingYouTube: CompletableDeferred<String?>? = null
        private var pendingSpotify: CompletableDeferred<String?>? = null
        /** The visible activity, so sign-in screens open in the app's own task. */
        var current: WeakReference<Activity>? = null

        fun deliverYouTube(cookie: String?) { pendingYouTube?.complete(cookie); pendingYouTube = null }

        /** Handles the browser's return to sona://spotify-callback. Returns true if it was one. */
        fun deliverSpotify(intent: Intent?): Boolean {
            val data = intent?.data?.toString() ?: return false
            if (!data.startsWith(SpotifyConfig.ANDROID_REDIRECT)) return false
            pendingSpotify?.complete(data); pendingSpotify = null
            return true
        }

        /** The user came back to the app without finishing the browser login. */
        fun cancelSpotifyIfWaiting() { pendingSpotify?.complete(null); pendingSpotify = null }
    }
}
