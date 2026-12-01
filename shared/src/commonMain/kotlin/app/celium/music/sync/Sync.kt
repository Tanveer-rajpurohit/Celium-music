package app.celium.music.sync

import app.celium.music.data.BackupManager
import app.celium.music.data.SettingsStore
import app.celium.music.sources.ytmusic.MusicItem
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Phone ↔ PC sync over the home Wi-Fi (F110). No account, no internet, no server outside the LAN. */
object SyncProtocol {
    const val HTTP_PORT = 48231
    const val DISCOVERY_PORT = 48232
    const val PROBE = "SONA?"
    const val TOKEN_HEADER = "X-Sona-Token"
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
}

/** A PC found on the network. */
data class FoundPc(val name: String, val host: String, val port: Int)

@Serializable data class PairRequest(val code: String, val device: String)
@Serializable data class PairResponse(val token: String, val name: String)

/** What's playing, handed between devices. */
@Serializable data class Handoff(val songs: List<MusicItem.Song>, val index: Int, val positionMs: Long)

/** Asks the LAN who is running Sona for desktop (UDP broadcast). */
expect suspend fun discoverPcs(timeoutMs: Long = 2_000): List<FoundPc>

/** Shown in Settings on the PC: its name, the current pairing code and how many phones are paired. */
interface SyncHost {
    val name: String
    val code: String
    val pairedCount: Int
}

/** The phone side: pairs with a PC once, then syncs the library both ways and hands off playback. */
class SyncClient(private val http: HttpClient, private val settings: SettingsStore, private val backup: BackupManager, private val deviceName: String) {
    data class Paired(val name: String, val host: String, val port: Int, val token: String)

    suspend fun paired(): Paired? {
        val host = settings.get(K_HOST)?.takeIf { it.isNotBlank() } ?: return null
        return Paired(settings.get(K_NAME).orEmpty(), host, settings.get(K_PORT)?.toIntOrNull() ?: SyncProtocol.HTTP_PORT, settings.get(K_TOKEN).orEmpty())
    }

    /** Pairs with [pc] using the code shown on it. Throws with a readable message on failure. */
    suspend fun pair(pc: FoundPc, code: String): Paired {
        val res = http.post("http://${pc.host}:${pc.port}/pair") {
            contentType(ContentType.Application.Json)
            setBody(SyncProtocol.json.encodeToString(PairRequest.serializer(), PairRequest(code.trim(), deviceName)))
        }
        if (res.status.value == 403) throw IllegalStateException("Wrong code. Check the code in Sona on your PC (Settings > Connections).")
        if (!res.status.isSuccess()) throw IllegalStateException("The PC refused to pair (HTTP ${res.status.value}).")
        val r = SyncProtocol.json.decodeFromString(PairResponse.serializer(), res.bodyAsText())
        settings.put(K_HOST, pc.host); settings.put(K_PORT, pc.port.toString()); settings.put(K_TOKEN, r.token); settings.put(K_NAME, r.name)
        return Paired(r.name, pc.host, pc.port, r.token)
    }

    suspend fun unpair() { listOf(K_HOST, K_PORT, K_TOKEN, K_NAME).forEach { settings.put(it, "") } }

    /** Merges libraries both ways: PC → phone, then phone → PC. Returns what came in from the PC. */
    suspend fun syncNow(): app.celium.music.data.RestoreResult {
        val p = paired() ?: throw IllegalStateException("Not paired with a PC yet.")
        val fromPc = http.get(url(p, "/backup")) { header(SyncProtocol.TOKEN_HEADER, p.token) }
        check(fromPc.status.isSuccess()) { if (fromPc.status.value == 401) "The PC no longer knows this phone. Pair again." else "Couldn't sync (HTTP ${fromPc.status.value})." }
        val incoming = backup.import(fromPc.bodyAsText(), replace = false, includeSettings = false)
        val toPc = http.post(url(p, "/backup")) {
            header(SyncProtocol.TOKEN_HEADER, p.token); contentType(ContentType.Application.Json)
            setBody(backup.export(includeSettings = false))
        }
        check(toPc.status.isSuccess()) { "The PC didn't accept this phone's library (HTTP ${toPc.status.value})." }
        return incoming
    }

    suspend fun sendHandoff(h: Handoff) {
        val p = paired() ?: throw IllegalStateException("Not paired with a PC yet.")
        val res = http.post(url(p, "/handoff")) {
            header(SyncProtocol.TOKEN_HEADER, p.token); contentType(ContentType.Application.Json)
            setBody(SyncProtocol.json.encodeToString(Handoff.serializer(), h))
        }
        check(res.status.isSuccess()) { "The PC didn't take over (HTTP ${res.status.value})." }
    }

    suspend fun fetchHandoff(): Handoff? {
        val p = paired() ?: throw IllegalStateException("Not paired with a PC yet.")
        val res = http.get(url(p, "/nowplaying")) { header(SyncProtocol.TOKEN_HEADER, p.token) }
        if (res.status.value == 204) return null
        check(res.status.isSuccess()) { "Couldn't reach the PC (HTTP ${res.status.value})." }
        return SyncProtocol.json.decodeFromString(Handoff.serializer(), res.bodyAsText())
    }

    private fun url(p: Paired, path: String) = "http://${p.host}:${p.port}$path"

    private companion object {
        const val K_HOST = "sync_host"; const val K_PORT = "sync_port"; const val K_TOKEN = "sync_token"; const val K_NAME = "sync_name"
    }
}
