package app.celium.music.android

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * Google's own login page for YouTube Music. Once music.youtube.com opens signed in, its cookie
 * is handed to [AndroidAuthBridge] (which stores it encrypted) and wiped from the WebView, so the
 * only copy is the encrypted one. Back cancels.
 */
class YtLoginActivity : ComponentActivity() {
    private var delivered = false

    @SuppressLint("SetJavaScriptEnabled") // Google's login page needs JavaScript
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        clearWebLogin()
        val web = WebView(this)
        ViewCompat.setOnApplyWindowInsetsListener(web) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.updatePadding(top = bars.top, bottom = bars.bottom); insets
        }
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        // Google refuses sign-in from pages that announce an embedded WebView ("; wv").
        web.settings.userAgentString = web.settings.userAgentString.replace("; wv", "")
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                if (delivered || !url.startsWith("https://music.youtube.com")) return
                val cookie = CookieManager.getInstance().getCookie(url) ?: return
                if ("SAPISID=" !in cookie && "__Secure-3PAPISID=" !in cookie) return // not signed in yet
                delivered = true
                AndroidAuthBridge.deliverYouTube(cookie)
                clearWebLogin()
                finish()
            }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (web.canGoBack()) web.goBack() else finish() }
        })
        setContentView(web)
        web.loadUrl(LOGIN_URL)
    }

    override fun onDestroy() {
        if (!delivered) AndroidAuthBridge.deliverYouTube(null)
        super.onDestroy()
    }

    companion object {
        private const val LOGIN_URL = "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com%2F"

        /** Removes every WebView cookie and stored page data (login copies). */
        fun clearWebLogin() {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
        }
    }
}
