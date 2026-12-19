package app.bettercast.http

import java.io.InputStream

class HttpParseException(message: String) : Exception(message)

class HttpRequest(
    val method: String,
    val target: String,
    val headers: Map<String, String>,
    val body: ByteArray,
) {
    val path: String get() = target.substringBefore('?')
    fun header(name: String): String? = headers[name.lowercase()]
}

/** Minimal, bounded HTTP/1.x request parser. Rejects anything oversized or malformed. */
object HttpRequestParser {
    const val MAX_LINE = 8 * 1024
    const val MAX_HEADERS = 64
    const val MAX_BODY = 256 * 1024

    /** Returns null if the peer closed the connection before sending anything. */
    fun parse(input: InputStream): HttpRequest? {
        val requestLine = readLine(input) ?: return null
        val parts = requestLine.split(' ')
        if (parts.size != 3 || !parts[2].startsWith("HTTP/")) throw HttpParseException("Malformed request line")

        val headers = HashMap<String, String>()
        while (true) {
            val line = readLine(input) ?: throw HttpParseException("Unexpected end of headers")
            if (line.isEmpty()) break
            if (headers.size >= MAX_HEADERS) throw HttpParseException("Too many headers")
            val idx = line.indexOf(':')
            if (idx <= 0) throw HttpParseException("Malformed header")
            headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
        }

        if (headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true) {
            throw HttpParseException("Chunked request bodies are not supported")
        }
        val length = headers["content-length"]?.let {
            it.toIntOrNull()?.takeIf { n -> n >= 0 } ?: throw HttpParseException("Bad Content-Length")
        } ?: 0
        if (length > MAX_BODY) throw HttpParseException("Body too large")

        val body = ByteArray(length)
        var off = 0
        while (off < length) {
            val n = input.read(body, off, length - off)
            if (n < 0) throw HttpParseException("Truncated body")
            off += n
        }
        return HttpRequest(parts[0].uppercase(), parts[1], headers, body)
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        var count = 0
        while (true) {
            val b = input.read()
            if (b < 0) {
                if (count == 0) return null
                throw HttpParseException("Unexpected end of stream")
            }
            count++
            if (b == '\n'.code) {
                if (sb.isNotEmpty() && sb[sb.length - 1] == '\r') sb.setLength(sb.length - 1)
                return sb.toString()
            }
            if (count > MAX_LINE) throw HttpParseException("Line too long")
            sb.append(b.toChar())
        }
    }
}
