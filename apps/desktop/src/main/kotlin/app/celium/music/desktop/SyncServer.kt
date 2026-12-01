package app.celium.music.desktop

import app.celium.music.AppContainer
import app.celium.music.sync.Handoff
import app.celium.music.sync.PairRequest
import app.celium.music.sync.PairResponse
import app.celium.music.sync.SyncHost
import app.celium.music.sync.SyncProtocol
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.concurrent.thread

/**
 * The PC side of Wi-Fi sync (F110): answers discovery broadcasts, pairs phones with a 6-digit
 * code shown in Settings, exchanges libraries and takes or gives playback (handoff). Listens only
 * on the local network ports; every call after pairing needs the phone's token.
 */
class SyncServer(private val c: AppContainer) : SyncHost {
    override val name: String = runCatching { InetAddress.getLocalHost().hostName }.getOrNull()?.takeIf { it.isNotBlank() } ?: "This PC"
    override val code: String = (100_000..999_999).random().toString()
    private val tokens = mutableSetOf<String>()
    override val pairedCount get() = tokens.size

    fun start() {
        runBlocking { c.settings.get(K_TOKENS)?.split('\n')?.filter { it.isNotBlank() }?.let { tokens += it } }
        embeddedServer(CIO, port = SyncProtocol.HTTP_PORT) {
            routing {
                post("/pair") {
                    val req = SyncProtocol.json.decodeFromString(PairRequest.serializer(), call.receiveText())
                    if (req.code != code) { call.respond(HttpStatusCode.Forbidden, ""); return@post }
                    val token = java.util.UUID.randomUUID().toString()
                    tokens += token
                    c.settings.put(K_TOKENS, tokens.joinToString("\n"))
                    call.respondText(SyncProtocol.json.encodeToString(PairResponse.serializer(), PairResponse(token, name)), ContentType.Application.Json)
                }
                get("/backup") {
                    if (!authorised(call)) return@get
                    call.respondText(c.backup.export(includeSettings = false), ContentType.Application.Json)
                }
                post("/backup") {
                    if (!authorised(call)) return@post
                    val r = c.backup.import(call.receiveText(), replace = false, includeSettings = false)
                    call.respondText("""{"liked":${r.liked},"playlists":${r.playlists},"plays":${r.plays}}""", ContentType.Application.Json)
                }
                post("/handoff") {
                    if (!authorised(call)) return@post
                    val h = SyncProtocol.json.decodeFromString(Handoff.serializer(), call.receiveText())
                    if (h.songs.isEmpty()) { call.respond(HttpStatusCode.BadRequest, ""); return@post }
                    c.playback.playAll(h.songs, h.index.coerceIn(0, h.songs.lastIndex))
                    // Seek once the stream has started.
                    c.scope.launch { delay(2_500); c.playback.seekTo(h.positionMs) }
                    call.respondText("{}", ContentType.Application.Json)
                }
                get("/nowplaying") {
                    if (!authorised(call)) return@get
                    val q = c.playback.queue
                    if (q.isEmpty) { call.respond(HttpStatusCode.NoContent, ""); return@get }
                    val h = Handoff(q.entries.map { it.song }, q.index.coerceAtLeast(0), c.audioPlayer.state.value.positionMs)
                    call.respondText(SyncProtocol.json.encodeToString(Handoff.serializer(), h), ContentType.Application.Json)
                }
            }
        }.start(wait = false)
        thread(isDaemon = true, name = "sona-discovery") { answerDiscovery() }
    }

    private suspend fun authorised(call: ApplicationCall): Boolean {
        val ok = call.request.headers[SyncProtocol.TOKEN_HEADER] in tokens
        if (!ok) call.respond(HttpStatusCode.Unauthorized, "")
        return ok
    }

    /** Replies "SONA|<name>|<port>" to every "SONA?" broadcast from a phone on the LAN. */
    private fun answerDiscovery() {
        DatagramSocket(SyncProtocol.DISCOVERY_PORT).use { socket ->
            val buf = ByteArray(64)
            while (true) {
                val p = DatagramPacket(buf, buf.size)
                socket.receive(p)
                if (String(p.data, 0, p.length) != SyncProtocol.PROBE) continue
                val reply = "SONA|$name|${SyncProtocol.HTTP_PORT}".toByteArray()
                socket.send(DatagramPacket(reply, reply.size, p.address, p.port))
            }
        }
    }

    private companion object { const val K_TOKENS = "sync_tokens" }
}
