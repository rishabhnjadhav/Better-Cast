package app.bettercast.upnp

import app.bettercast.http.PeerPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.SocketAddress
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.random.Random

/**
 * SSDP presence for a UPnP MediaServer: answers M-SEARCH and sends alive/byebye NOTIFY.
 * Replies only to private-network senders so it cannot be used for internet reflection.
 */
class SsdpAdvertiser(
    private val uuid: String,
    private val serverHeader: String,
    private val iface: NetworkInterface?,
    private val location: () -> String,
) {
    private companion object {
        const val PORT = 1900
        const val MAX_AGE = 1800
        const val REANNOUNCE_MS = 300_000L
        val GROUP: InetAddress = InetAddress.getByName("239.255.255.250")
    }

    private val targets = listOf(
        "upnp:rootdevice", "uuid:$uuid", UpnpConstants.DEVICE_TYPE, UpnpConstants.CD_TYPE, UpnpConstants.CM_TYPE,
    )
    private var socket: MulticastSocket? = null

    /** False once the listener gave up (repeated socket errors); the owner should restart discovery. */
    @Volatile var alive: Boolean = false
        private set
    private var scope: CoroutineScope? = null

    /** @throws IOException if port 1900 or the multicast group cannot be used. */
    @Synchronized
    fun start() {
        check(socket == null) { "already started" }
        val s = MulticastSocket(null as SocketAddress?)
        try {
            s.reuseAddress = true
            s.bind(InetSocketAddress(PORT))
            s.timeToLive = 4
            if (iface != null) {
                s.networkInterface = iface
                s.joinGroup(InetSocketAddress(GROUP, PORT), iface)
            } else {
                @Suppress("DEPRECATION") s.joinGroup(GROUP)
            }
        } catch (e: IOException) {
            s.close(); throw e
        }
        socket = s
        alive = true
        val sc = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = sc
        sc.launch { receiveLoop(s, sc) }
        sc.launch {
            repeat(3) { runCatching { notify(s, "ssdp:alive") }; delay(400) }
            while (true) { delay(REANNOUNCE_MS); runCatching { notify(s, "ssdp:alive") } }
        }
    }

    @Synchronized
    fun stop() {
        val s = socket ?: return
        alive = false
        runCatching { notify(s, "ssdp:byebye") }
        scope?.cancel(); scope = null
        runCatching { s.close() } // unblocks receive()
        socket = null
    }

    private fun receiveLoop(s: MulticastSocket, sc: CoroutineScope) {
        val buf = ByteArray(2048)
        var failures = 0
        while (!s.isClosed) {
            val p = DatagramPacket(buf, buf.size)
            try {
                s.receive(p); failures = 0
            } catch (e: IOException) {
                if (s.isClosed) return
                if (++failures >= 20) { alive = false; return } // owner restarts discovery
                try { Thread.sleep(200) } catch (_: InterruptedException) { return }
                continue
            }
            try { handlePacket(s, sc, p) } catch (e: Exception) { /* one malformed packet must not end discovery */ }
        }
    }

    private fun handlePacket(s: MulticastSocket, sc: CoroutineScope, p: DatagramPacket) {
        if (!PeerPolicy.isAllowed(p.address)) return
        val text = String(p.data, p.offset, p.length, Charsets.US_ASCII)
        val lines = text.split("\r\n")
        if (!lines[0].startsWith("M-SEARCH", ignoreCase = true)) return
        val headers = lines.drop(1).mapNotNull {
            val i = it.indexOf(':')
            if (i > 0) it.substring(0, i).trim().uppercase() to it.substring(i + 1).trim() else null
        }.toMap()
        if (headers["MAN"]?.trim('"') != "ssdp:discover") return
        val st = headers["ST"] ?: return
        val mx = headers["MX"]?.toIntOrNull()?.coerceIn(1, 5) ?: 1
        val matches = if (st == "ssdp:all") targets else targets.filter { it.equals(st, ignoreCase = true) }
        if (matches.isEmpty()) return
        val to = p.address; val port = p.port
        sc.launch {
            delay(Random.nextLong(0, minOf(mx * 1000L, 2000L)))
            for (t in matches) send(s, response(t), to, port)
        }
    }

    private fun usn(t: String) = if (t == "uuid:$uuid") t else "uuid:$uuid::$t"

    private fun date(): String = DateTimeFormatter.RFC_1123_DATE_TIME.format(ZonedDateTime.now(ZoneOffset.UTC))

    private fun response(st: String) =
        "HTTP/1.1 200 OK\r\nCACHE-CONTROL: max-age=$MAX_AGE\r\nDATE: ${date()}\r\nEXT:\r\n" +
            "LOCATION: ${location()}\r\nSERVER: $serverHeader\r\nST: $st\r\nUSN: ${usn(st)}\r\n\r\n"

    private fun notify(s: MulticastSocket, nts: String) {
        for (t in targets) {
            val msg = if (nts == "ssdp:alive")
                "NOTIFY * HTTP/1.1\r\nHOST: 239.255.255.250:$PORT\r\nCACHE-CONTROL: max-age=$MAX_AGE\r\n" +
                    "LOCATION: ${location()}\r\nNT: $t\r\nNTS: $nts\r\nSERVER: $serverHeader\r\nUSN: ${usn(t)}\r\n\r\n"
            else
                "NOTIFY * HTTP/1.1\r\nHOST: 239.255.255.250:$PORT\r\nNT: $t\r\nNTS: $nts\r\nUSN: ${usn(t)}\r\n\r\n"
            send(s, msg, GROUP, PORT)
        }
    }

    private fun send(s: MulticastSocket, msg: String, to: InetAddress, port: Int) {
        val b = msg.toByteArray(Charsets.US_ASCII)
        try { s.send(DatagramPacket(b, b.size, to, port)) } catch (_: IOException) { /* network may be changing */ }
    }
}
