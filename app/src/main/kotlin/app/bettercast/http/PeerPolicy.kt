package app.bettercast.http

import java.net.InetAddress

/** Only loopback and private-network peers may talk to the server (never the public internet). */
object PeerPolicy {
    fun isAllowed(a: InetAddress): Boolean {
        if (a.isLoopbackAddress || a.isLinkLocalAddress || a.isSiteLocalAddress) return true
        val b = a.address
        return b.size == 16 && (b[0].toInt() and 0xFE) == 0xFC // IPv6 unique-local fc00::/7
    }
}
