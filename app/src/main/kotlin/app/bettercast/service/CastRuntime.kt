package app.bettercast.service

import app.bettercast.data.LibraryStore
import kotlinx.coroutines.flow.MutableStateFlow

enum class DiscoveryStatus { Off, Active, Unavailable }

data class CastState(
    val running: Boolean = false,
    val ip: String? = null,
    val port: Int = 0,
    val httpUrl: String? = null,
    val discovery: DiscoveryStatus = DiscoveryStatus.Off,
    val activeStreams: Int = 0,
    val bytesServed: Long = 0,
    val throughputBps: Long = 0,
    val error: String? = null,
)

/** Process-wide handle shared by the service (writer) and the UI (reader). */
object CastRuntime {
    val state = MutableStateFlow(CastState())
    lateinit var library: LibraryStore
}
