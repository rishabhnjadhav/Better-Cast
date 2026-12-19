package app.bettercast.net

import android.content.Context
import android.net.ConnectivityManager
import java.net.Inet4Address
import java.net.NetworkInterface

class LocalAddress(val ip: String, val iface: NetworkInterface?)

object NetworkFinder {
    /** Finds this phone's private IPv4 on Wi-Fi, falling back to any up multicast-capable interface (e.g. hotspot). */
    fun find(context: Context): LocalAddress? {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val active = cm?.activeNetwork?.let { cm.getLinkProperties(it) }
        active?.linkAddresses?.map { it.address }
            ?.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
            ?.let { a ->
                return LocalAddress(a.hostAddress!!, runCatching { NetworkInterface.getByInetAddress(a) }.getOrNull())
            }
        val ifaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList() }.getOrNull().orEmpty()
        return ifaces
            .filter { it.isUp && !it.isLoopback && it.supportsMulticast() && !it.name.startsWith("rmnet") && !it.name.startsWith("tun") }
            .sortedBy { if (it.name.startsWith("wlan") || it.name.startsWith("ap") || it.name.startsWith("swlan")) 0 else 1 }
            .firstNotNullOfOrNull { ni ->
                ni.inetAddresses.toList().firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
                    ?.let { LocalAddress(it.hostAddress!!, ni) }
            }
    }
}
