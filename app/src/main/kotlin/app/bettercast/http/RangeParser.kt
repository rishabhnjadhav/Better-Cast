package app.bettercast.http

sealed interface RangeResult {
    /** Serve the whole entity with 200. */
    data object Full : RangeResult

    /** Serve bytes [start, end] inclusive with 206. */
    data class Partial(val start: Long, val end: Long) : RangeResult

    /** Respond 416. */
    data object Unsatisfiable : RangeResult
}

/** RFC 9110 single byte-range handling. Multi-range and malformed headers fall back to a full response. */
object RangeParser {
    fun parse(header: String?, length: Long): RangeResult {
        if (header == null || length <= 0) return RangeResult.Full
        val h = header.trim()
        if (!h.startsWith("bytes=", ignoreCase = true)) return RangeResult.Full
        val spec = h.substring(6).trim()
        if (spec.contains(',')) return RangeResult.Full
        val dash = spec.indexOf('-')
        if (dash < 0) return RangeResult.Full
        val first = spec.substring(0, dash).trim()
        val last = spec.substring(dash + 1).trim()

        if (first.isEmpty()) { // suffix range: last N bytes
            val n = last.toLongOrNull() ?: return RangeResult.Full
            if (n <= 0) return RangeResult.Unsatisfiable
            return RangeResult.Partial(maxOf(0L, length - n), length - 1)
        }
        val start = first.toLongOrNull()?.takeIf { it >= 0 } ?: return RangeResult.Full
        if (start >= length) return RangeResult.Unsatisfiable
        val end = if (last.isEmpty()) length - 1 else {
            val e = last.toLongOrNull() ?: return RangeResult.Full
            if (e < start) return RangeResult.Full
            minOf(e, length - 1)
        }
        return RangeResult.Partial(start, end)
    }
}
