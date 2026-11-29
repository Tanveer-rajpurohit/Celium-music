package app.celium.music.sources.ytmusic

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

class VisitorDataException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Gets a guest visitorData issued by YouTube. It cannot be made up locally: YouTube rejects
 * random strings. Parsing follows Echo Music's YouTube.visitorData() (GPL-3.0).
 */
object VisitorData {
    private val VISITOR_DATA = Regex("^Cg[ts]")

    /** Parses the body of music.youtube.com/sw.js_data, which starts with the XSSI prefix ")]}'". */
    fun parse(swJsData: String): String {
        val json = swJsData.trim().removePrefix(")]}'").trim()
        val root = runCatching { GuestJson.parseToJsonElement(json) }
            .getOrElse { throw VisitorDataException("sw.js_data is not valid JSON", it) }
        return findVisitorData(root) ?: throw VisitorDataException("No visitorData in sw.js_data")
    }

    private fun findVisitorData(element: kotlinx.serialization.json.JsonElement): String? = when (element) {
        is JsonPrimitive -> element.contentOrNull?.takeIf { it.length > 20 && VISITOR_DATA.containsMatchIn(it) }
        is JsonArray -> element.firstNotNullOfOrNull { findVisitorData(it) }
        else -> null
    }

    /** Fetches a fresh guest visitorData. Uses the guest client, so no cookie can be attached. */
    suspend fun fetch(guestHttp: HttpClient): String {
        val response = guestHttp.get(ClientConfig.SW_JS_DATA_URL) {
            header(HttpHeaders.UserAgent, ClientConfig.WEB_USER_AGENT)
        }
        if (!response.status.isSuccess()) throw VisitorDataException("sw.js_data returned HTTP ${response.status.value}")
        return parse(response.bodyAsText())
    }
}
