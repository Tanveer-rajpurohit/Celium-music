package app.celium.music.sources.ytmusic

import io.ktor.client.plugins.api.createClientPlugin

/** One logged request. Holds header NAMES only, never values, and a redacted URL. */
data class NetworkLogEntry(val lane: String, val method: String, val url: String, val headerNames: List<String>)

/** In-memory debug log of recent requests (shown in the debug screen). Thread-safe enough for debugging. */
class NetworkLog(
    private val capacity: Int = 200,
    private val onEntry: ((NetworkLogEntry) -> Unit)? = null,
) {
    private val entries = ArrayDeque<NetworkLogEntry>()

    fun add(entry: NetworkLogEntry) {
        if (entries.size >= capacity) entries.removeFirst()
        entries.addLast(entry)
        onEntry?.invoke(entry)
    }

    fun snapshot(): List<NetworkLogEntry> = entries.toList()
}

internal fun networkLogPlugin(log: NetworkLog, lane: String) = createClientPlugin("NetworkLog-$lane") {
    onRequest { request, _ ->
        log.add(
            NetworkLogEntry(
                lane = lane,
                method = request.method.value,
                url = Redact.url(request.url.buildString()),
                headerNames = request.headers.names().sorted(),
            ),
        )
    }
}
