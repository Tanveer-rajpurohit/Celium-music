package app.celium.music.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException

actual suspend fun discoverPcs(timeoutMs: Long): List<FoundPc> = withContext(Dispatchers.IO) {
    val found = mutableMapOf<String, FoundPc>()
    DatagramSocket().use { socket ->
        socket.broadcast = true
        socket.soTimeout = 300
        val probe = SyncProtocol.PROBE.toByteArray()
        socket.send(DatagramPacket(probe, probe.size, InetAddress.getByName("255.255.255.255"), SyncProtocol.DISCOVERY_PORT))
        val end = System.currentTimeMillis() + timeoutMs
        val buf = ByteArray(512)
        while (System.currentTimeMillis() < end) {
            val packet = DatagramPacket(buf, buf.size)
            try { socket.receive(packet) } catch (e: SocketTimeoutException) { continue }
            // Reply format: "SONA|<name>|<port>"
            val parts = String(packet.data, 0, packet.length).split('|')
            if (parts.size == 3 && parts[0] == "SONA") {
                val host = packet.address.hostAddress ?: continue
                found[host] = FoundPc(parts[1], host, parts[2].toIntOrNull() ?: SyncProtocol.HTTP_PORT)
            }
        }
    }
    found.values.toList()
}
