package app.celium.music.sources.ytmusic

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/** Thrown when anything tries to send account credentials through the guest lane. */
class GuestCredentialLeak(header: String) :
    IllegalStateException("Guest lane must never send '$header'. See the two-lane rule in SPEC §5.")

/** Headers that would tie a request to a Google account. */
internal val CREDENTIAL_HEADERS = listOf(HttpHeaders.Cookie, HttpHeaders.Authorization, "X-Goog-AuthUser")

/**
 * Fails any request that carries credentials. Installed as the last plugin, so it sees the final
 * headers, including anything a later change might add.
 */
internal val NoCredentialsGuard = createClientPlugin("NoCredentialsGuard") {
    onRequest { request, _ ->
        CREDENTIAL_HEADERS.firstOrNull { request.headers.contains(it) }?.let { throw GuestCredentialLeak(it) }
    }
}

val GuestJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}

/**
 * HTTP client for the playback lane. It deliberately has no cookie store (no HttpCookies plugin)
 * and refuses credential headers. Never add either.
 */
fun createGuestHttpClient(
    engine: HttpClientEngine,
    networkLog: NetworkLog? = null,
): HttpClient = HttpClient(engine) {
    expectSuccess = false
    followRedirects = true
    install(ContentNegotiation) { json(GuestJson) }
    defaultRequest {
        headers.append(HttpHeaders.Origin, ClientConfig.ORIGIN)
        headers.append(HttpHeaders.Referrer, ClientConfig.ORIGIN + "/")
    }
    networkLog?.let { log -> install(networkLogPlugin(log, lane = "guest")) }
    install(NoCredentialsGuard)
}
