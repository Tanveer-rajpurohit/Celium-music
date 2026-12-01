package app.celium.music.desktop

import app.celium.music.account.AuthBridge
import app.celium.music.sources.spotify.SpotifyConfig
import io.ktor.http.ContentType
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.uri
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.Desktop
import java.net.URI

/**
 * Desktop sign-in. Spotify: opens the browser and catches the login reply on
 * 127.0.0.1:[SpotifyConfig.DESKTOP_PORT] (only while waiting). YouTube has no login page on
 * desktop; its library arrives from the phone through Phone & PC sync.
 */
class DesktopAuthBridge : AuthBridge {
    override val canSignInYouTube = false
    override suspend fun signInYouTube(): String? = null
    override suspend fun clearYouTubeLogin() = Unit
    override val spotifyRedirect = SpotifyConfig.DESKTOP_REDIRECT

    override suspend fun authorize(url: String): String? {
        val reply = CompletableDeferred<String>()
        val server = embeddedServer(CIO, port = SpotifyConfig.DESKTOP_PORT, host = "127.0.0.1") {
            routing {
                get("/callback") {
                    call.respondText(DONE_PAGE, ContentType.Text.Html)
                    reply.complete("http://127.0.0.1:${SpotifyConfig.DESKTOP_PORT}${call.request.uri}")
                }
            }
        }
        try {
            withContext(Dispatchers.IO) { server.start(wait = false) }
        } catch (e: java.net.BindException) {
            throw IllegalStateException("Port ${SpotifyConfig.DESKTOP_PORT} is in use, so Spotify can't reply. Close the app using it and try again.")
        }
        try {
            withContext(Dispatchers.IO) {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) Desktop.getDesktop().browse(URI(url))
                else throw IllegalStateException("Couldn't open a browser. Open this link to log in: $url")
            }
            return withTimeoutOrNull(5 * 60_000) { reply.await() } // abandoned logins give up after 5 min
        } finally {
            withContext(Dispatchers.IO) { server.stop(500, 1_000) }
        }
    }

    private companion object {
        const val DONE_PAGE = "<!doctype html><meta charset=utf-8><title>Sona</title>" +
            "<body style=\"font-family:sans-serif;padding:48px;background:#f7f8f7;color:#111413\">" +
            "<h2>Spotify is connected</h2><p>You can close this tab and go back to Sona.</p></body>"
    }
}
