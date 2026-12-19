package app.bettercast.server

/**
 * Picks the size of each read/write chunk from how the client is actually draining the socket.
 * A write that returns almost instantly means the socket buffer had room (network is keeping up),
 * so larger chunks save syscalls and FUSE round-trips; a write that blocks for long means the
 * client or Wi-Fi is the bottleneck, so smaller chunks keep memory and cancellation latency low.
 */
class StreamTuner(
    private val minBytes: Int = 32 * 1024,
    private val maxBytes: Int = 256 * 1024,
    startBytes: Int = 64 * 1024,
) {
    init { require(minBytes in 1..maxBytes) }

    var chunk: Int = startBytes.coerceIn(minBytes, maxBytes)
        private set

    fun onWrite(bytes: Int, nanos: Long) {
        val ms = nanos / 1_000_000
        chunk = when {
            ms > SLOW_MS -> maxOf(minBytes, chunk / 2)
            ms < FAST_MS && bytes >= chunk -> minOf(maxBytes, chunk * 2)
            else -> chunk
        }
    }

    private companion object {
        const val FAST_MS = 10L
        const val SLOW_MS = 400L
    }
}
