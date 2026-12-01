package app.celium.music.android

import android.app.Application
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.util.Log
import app.celium.music.AppContainer
import app.celium.music.data.createAndroidDatabase
import app.celium.music.player.ExoAudioPlayer
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.Dispatchers

class CeliumApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        container = AppContainer(
            database = createAndroidDatabase(this),
            httpEngine = OkHttp.create {
            // Home loads ~30 pages from one host at launch. OkHttp's default of 5 per host queued
            // most of them; HTTP/2 carries them all on one connection, so let them run together.
            config { dispatcher(okhttp3.Dispatcher().apply { maxRequestsPerHost = 16; maxRequests = 64 }) }
        },
            io = Dispatchers.IO,
            audioPlayer = ExoAudioPlayer(this) { startService(Intent(this, PlaybackService::class.java)) },
            isDebug = debuggable,
            isOnline = {
                val cm = getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
                cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            },
            isMetered = { (getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager).isActiveNetworkMetered },
            appVersion = packageManager.getPackageInfo(packageName, 0).versionName ?: "dev",
            downloadsDir = java.io.File(filesDir, "downloads").absolutePath,
            deviceRegion = java.util.Locale.getDefault().country.ifBlank { "US" },
            secrets = app.celium.music.account.KeystoreSecretStore(this),
            debugNetworkLog = if (debuggable) { e -> Log.d("CeliumNet", "${e.lane} ${e.method} ${e.url} headers=${e.headerNames}") } else null,
        )
        // Keep the home-screen widget in step with what's playing (title, artist, play/pause icon).
        kotlinx.coroutines.MainScope().launch {
            container.playback.nowPlaying
                .map { np -> np?.let { Triple(it.song.videoId, it.player.status == app.celium.music.player.PlaybackStatus.Playing, it.song.title) } to np }
                .distinctUntilChangedBy { it.first }
                .collect { (_, np) -> NowPlayingWidget.render(this@CeliumApp, np) }
        }
        container.accounts.auth = AndroidAuthBridge(this)
        container.onAppStart { e -> Log.w("Celium", "Guest session setup failed: ${e.message}") }
    }
}
