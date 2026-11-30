package app.celium.music.android

import android.app.Application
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
            httpEngine = OkHttp.create(),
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
            debugNetworkLog = if (debuggable) { e -> Log.d("CeliumNet", "${e.lane} ${e.method} ${e.url} headers=${e.headerNames}") } else null,
        )
        container.onAppStart { e -> Log.w("Celium", "Guest session setup failed: ${e.message}") }
    }
}
