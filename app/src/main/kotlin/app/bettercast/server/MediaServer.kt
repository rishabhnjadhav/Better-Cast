package app.bettercast.server

import app.bettercast.http.HttpParseException
import app.bettercast.http.HttpRequest
import app.bettercast.http.HttpRequestParser
import app.bettercast.http.PeerPolicy
import app.bettercast.http.RangeParser
import app.bettercast.http.RangeResult
import app.bettercast.media.MediaSource
import app.bettercast.media.SharedItem
import app.bettercast.upnp.ConnectionManagerService
import app.bettercast.upnp.ContentDirectoryService
import app.bettercast.upnp.DeviceDescription
import app.bettercast.upnp.Soap
import app.bettercast.util.xmlEscape
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * HTTP/1.1 server for the UPnP description, SOAP control, a small browser player and byte-range
 * media delivery. Pure JVM (no Android classes) so it can be tested on a laptop.
 *
 * Streaming never holds a file in memory: each stream owns one fixed buffer of at most
 * [maxChunkBytes]. There is no session timer: a connection lives as long as the client keeps it.
 */
class MediaServer(
    private val source: MediaSource,
    private val uuid: String,
    private val friendlyName: String,
    private val serverHeader: String,
    private val maxChunkBytes: Int = 256 * 1024,
    private val readTimeoutMs: Int = 10_000,
    private val maxConnections: Int = 64,
    private val stallEvictAfterMs: Long = 120_000,
    private val log: (String) -> Unit = {},
) {
    private companion object {
        const val BACKLOG = 50
        const val ROOT_TITLE = "Better Cast"
        val HOST_PATTERN = Regex("^(\\d{1,3}(\\.\\d{1,3}){3}|\\[[0-9a-zA-Z:.%]+\\])(:\\d{1,5})?$")
        val HTML_HEADERS = mapOf(
            "Content-Security-Policy" to "default-src 'none'; style-src 'unsafe-inline'",
            "X-Content-Type-Options" to "nosniff",
        )
        val WATCH_HEADERS = mapOf(
            "Content-Security-Policy" to "default-src 'none'; media-src 'self'; img-src 'self'; " +
                "style-src 'unsafe-inline'; script-src 'unsafe-inline'",
            "X-Content-Type-Options" to "nosniff",
        )
    }

    private class Conn(val socket: Socket) {
        @Volatile var lastProgressMs: Long = System.currentTimeMillis()
    }

    private val contentDirectory = ContentDirectoryService(source, ROOT_TITLE)
    private var serverSocket: ServerSocket? = null
    private var executor: ExecutorService? = null
    private var scope: CoroutineScope? = null
    private val connections = ConcurrentHashMap<Socket, Conn>()
    private val admitLock = Any()

    val activeStreams = AtomicInteger(0)
    val bytesServed = AtomicLong(0)

    @Volatile var port: Int = 0
        private set

    /** Binds all interfaces. Tries [preferredPort] first, then any free port. Returns the bound port. */
    @Synchronized
    fun start(preferredPort: Int): Int {
        check(serverSocket == null) { "already started" }
        val ss = try { bind(preferredPort) } catch (e: IOException) { bind(0) }
        val ex = Executors.newCachedThreadPool { r -> Thread(r, "bettercast-http").apply { isDaemon = true } }
        val sc = CoroutineScope(SupervisorJob() + ex.asCoroutineDispatcher())
        serverSocket = ss; executor = ex; scope = sc
        port = ss.localPort
        sc.launch {
            var failures = 0
            while (!ss.isClosed) {
                val s = try {
                    ss.accept().also { failures = 0 }
                } catch (e: IOException) {
                    if (ss.isClosed) break
                    // e.g. EMFILE or a transient network error: keep listening instead of dying
                    log("accept failed: ${e.message}")
                    delay(minOf(1000L, 50L * (++failures)))
                    continue
                }
                if (!admit(s)) { runCatching { s.close() }; continue }
                // Direct child of the supervisor: one failing connection can never cancel the others.
                sc.launch {
                    try {
                        handle(s)
                    } catch (e: Exception) {
                        log("connection error: $e")
                    } finally {
                        connections.remove(s); runCatching { s.close() }
                    }
                }
            }
        }
        return port
    }

    @Synchronized
    fun stop() {
        runCatching { serverSocket?.close() }
        connections.keys.forEach { runCatching { it.close() } } // unblocks streams stuck in write()
        connections.clear()
        scope?.cancel(); executor?.shutdownNow()
        serverSocket = null; executor = null; scope = null
    }

    private fun bind(p: Int): ServerSocket {
        val s = ServerSocket()
        try { s.reuseAddress = true; s.bind(InetSocketAddress(p), BACKLOG) } catch (e: IOException) { s.close(); throw e }
        return s
    }

    /**
     * Normally refuses new sockets beyond [maxConnections]. A client that stopped reading (paused
     * player, TV that went to sleep without closing) only loses its slot when a new client needs it
     * and it has made no progress for [stallEvictAfterMs]; healthy sessions are never cut.
     */
    private fun admit(s: Socket): Boolean = synchronized(admitLock) {
        if (connections.size >= maxConnections) {
            val now = System.currentTimeMillis()
            val victim = connections.values
                .filter { now - it.lastProgressMs > stallEvictAfterMs }
                .minByOrNull { it.lastProgressMs } ?: return false
            log("evicting stalled connection to make room")
            runCatching { victim.socket.close() }
            connections.remove(victim.socket)
        }
        connections[s] = Conn(s)
        true
    }

    private fun handle(s: Socket) {
        val conn = connections[s] ?: return
        try {
            s.soTimeout = readTimeoutMs; s.tcpNoDelay = true; s.keepAlive = true
            val out = s.getOutputStream()
            if (!PeerPolicy.isAllowed(s.inetAddress)) { respond(out, 403, "text/plain", "Forbidden".toByteArray()); return }
            val req = try {
                HttpRequestParser.parse(BufferedInputStream(s.getInputStream(), 8192)) ?: return
            } catch (e: HttpParseException) {
                respond(out, 400, "text/plain", "Bad Request".toByteArray()); return
            }
            conn.lastProgressMs = System.currentTimeMillis()
            route(req, s, conn, out)
        } catch (_: IOException) {
            // client went away mid-response: normal for seeking/stopping players
        }
    }

    private fun baseUrl(s: Socket): String {
        val h = s.localAddress.hostAddress.substringBefore('%')
        return "http://${if (h.contains(':')) "[$h]" else h}:$port"
    }

    /**
     * Rejects hostname-based Host headers (DNS-rebinding defence): UPnP/DLNA clients and normal LAN
     * browsing use the phone's IP literal, a rebinding page in a browser uses its own hostname.
     */
    private fun hostAllowed(req: HttpRequest): Boolean =
        req.header("host")?.let { HOST_PATTERN.matches(it.trim()) } ?: true

    private fun route(req: HttpRequest, s: Socket, conn: Conn, out: OutputStream) {
        if (!hostAllowed(req)) return respond(out, 403, "text/plain", "Forbidden".toByteArray())
        val head = req.method == "HEAD"
        val get = req.method == "GET" || head
        val path = req.path
        when {
            get && path == "/" -> respond(out, 200, "text/html; charset=utf-8", libraryPage().toByteArray(), head, HTML_HEADERS)
            get && path.startsWith("/watch/") -> {
                val item = source.find(path.removePrefix("/watch/").substringBefore('.'))
                if (item == null) notFound(out)
                else respond(out, 200, "text/html; charset=utf-8", watchPage(item).toByteArray(), head, WATCH_HEADERS)
            }
            get && path == "/description.xml" ->
                respond(out, 200, "text/xml; charset=\"utf-8\"", DeviceDescription.deviceXml(uuid, friendlyName).toByteArray(), head)
            get && path == "/cd/scpd.xml" ->
                respond(out, 200, "text/xml; charset=\"utf-8\"", DeviceDescription.contentDirectoryScpd.toByteArray(), head)
            get && path == "/cm/scpd.xml" ->
                respond(out, 200, "text/xml; charset=\"utf-8\"", DeviceDescription.connectionManagerScpd.toByteArray(), head)
            req.method == "POST" && (path == "/cd/control" || path == "/cm/control") -> {
                val action = Soap.actionName(req.header("soapaction"))
                val result = if (path == "/cd/control")
                    contentDirectory.handle(action, String(req.body, Charsets.UTF_8), baseUrl(s))
                else ConnectionManagerService.handle(action)
                respond(out, result.status, "text/xml; charset=\"utf-8\"", result.xml.toByteArray(), false, mapOf("EXT" to ""))
            }
            req.method == "SUBSCRIBE" && (path == "/cd/event" || path == "/cm/event") ->
                respond(out, 200, null, ByteArray(0), false, mapOf("SID" to "uuid:${UUID.randomUUID()}", "TIMEOUT" to "Second-1800"))
            req.method == "UNSUBSCRIBE" && (path == "/cd/event" || path == "/cm/event") ->
                respond(out, 200, null, ByteArray(0))
            get && path.startsWith("/media/") -> serveMedia(req, conn, out, head)
            else -> respond(out, if (get || req.method == "POST") 404 else 405, "text/plain", "Not Found".toByteArray())
        }
    }

    private fun notFound(out: OutputStream) = respond(out, 404, "text/plain", "Not Found".toByteArray())

    private fun matchesNoneMatch(header: String?, etag: String): Boolean =
        header != null && header.split(',').any { val t = it.trim().removePrefix("W/"); t == "*" || t == etag }

    private fun serveMedia(req: HttpRequest, conn: Conn, out: OutputStream, head: Boolean) {
        val id = req.path.removePrefix("/media/").substringBefore('.')
        val item = source.find(id) ?: return notFound(out)
        val media = try { source.open(item) } catch (e: Exception) { null } ?: return notFound(out)
        media.use {
            val len = it.length
            if (len < 0) return respond(out, 500, "text/plain", "Unknown length".toByteArray())

            // Validators let browsers resume and revalidate correctly (If-Range / If-None-Match).
            val etag = "\"${item.id}-$len\""
            val rangeHeader = req.header("range")
            if (rangeHeader == null && matchesNoneMatch(req.header("if-none-match"), etag)) {
                writeHead(out, 304, null, mapOf("ETag" to etag, "Cache-Control" to "no-cache"))
                out.flush(); return
            }
            val ifRange = req.header("if-range")?.trim()
            val range = RangeParser.parse(if (ifRange != null && ifRange != etag) null else rangeHeader, len)

            val isImage = item.mime.startsWith("image/")
            val headers = LinkedHashMap<String, String>()
            headers["Accept-Ranges"] = "bytes"
            headers["ETag"] = etag
            headers["Cache-Control"] = "no-cache"
            headers["transferMode.dlna.org"] = if (isImage) "Interactive" else "Streaming"
            headers["contentFeatures.dlna.org"] = if (isImage) "DLNA.ORG_OP=00" else "DLNA.ORG_OP=01;DLNA.ORG_CI=0"
            headers["X-Content-Type-Options"] = "nosniff"

            val status: Int; val start: Long; val end: Long
            when (range) {
                RangeResult.Full -> { status = 200; start = 0; end = len - 1 }
                is RangeResult.Partial -> {
                    status = 206; start = range.start; end = range.end
                    headers["Content-Range"] = "bytes $start-$end/$len"
                }
                RangeResult.Unsatisfiable ->
                    return respond(out, 416, null, ByteArray(0), false, mapOf("Content-Range" to "bytes */$len"))
            }
            val count = if (len == 0L) 0L else end - start + 1
            headers["Content-Length"] = count.toString()
            writeHead(out, status, item.mime, headers)
            if (head || count == 0L) { out.flush(); return }

            val tuner = StreamTuner(
                minBytes = minOf(32 * 1024, maxChunkBytes), maxBytes = maxChunkBytes,
                startBytes = minOf(64 * 1024, maxChunkBytes),
            )
            val buf = ByteArray(maxChunkBytes)
            var remaining = count
            it.seek(start)
            activeStreams.incrementAndGet()
            try {
                while (remaining > 0) {
                    val n = it.read(buf, 0, minOf(tuner.chunk.toLong(), remaining).toInt())
                    if (n < 0) break
                    val t0 = System.nanoTime()
                    out.write(buf, 0, n)
                    tuner.onWrite(n, System.nanoTime() - t0)
                    conn.lastProgressMs = System.currentTimeMillis()
                    bytesServed.addAndGet(n.toLong())
                    remaining -= n
                }
                out.flush()
            } finally {
                activeStreams.decrementAndGet()
            }
        }
    }

    private fun libraryPage(): String {
        val rows = source.items().joinToString("") {
            """<li><a href="/watch/${it.id.xmlEscape()}">${it.name.xmlEscape()}</a> """ +
                """<small><a href="${it.path.xmlEscape()}">direct link</a></small></li>"""
        }
        return "<!doctype html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
            "<title>$ROOT_TITLE</title></head><body><h1>$ROOT_TITLE</h1><ul>$rows</ul></body></html>"
    }

    /**
     * In-browser player with custom controls (no native <video controls>, no autoplay).
     *
     * Root cause of the "permanently muted" bug: the old page set `autoplay` on the media element
     * without `muted`. Browsers that allow autoplay-with-sound only under strict conditions handle
     * that combination by silently starting the element muted at the engine level, with nothing in
     * the page aware of or exposing that state — the native control's mute button toggles script-
     * visible `muted`, but on several in-app/TV WebViews that binding does not reach the autoplay-
     * imposed mute, so the button appears to do nothing and audio never returns.
     *
     * Fix: no autoplay. Playback only starts from a real user gesture (tap on the big play button,
     * or a keyboard shortcut), so the browser never has a reason to impose its own mute, and every
     * control below reads and writes `media.muted`/`media.volume` directly, so state can't drift.
     */
    private fun watchPage(item: SharedItem): String {
        val src = item.path.xmlEscape()
        val title = item.name.xmlEscape()
        val isVideo = item.mime.startsWith("video/")
        val isAudio = item.mime.startsWith("audio/")
        val isImage = item.mime.startsWith("image/")

        if (!isVideo && !isAudio && !isImage) {
            return "<!doctype html><html><head><meta charset=\"utf-8\">" +
                "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>$title</title>" +
                "<style>${WatchAssets.BASE_CSS}</style></head><body><div class=\"bc-wrap\">" +
                "<p>$title can't be played in a browser.</p>" +
                "<p><a class=\"bc-link\" href=\"$src\">Open the direct link</a> in VLC or another media player.</p>" +
                "<p><a class=\"bc-link\" href=\"/\">Back to library</a></p></div></body></html>"
        }
        if (isImage) {
            return "<!doctype html><html><head><meta charset=\"utf-8\">" +
                "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>$title</title>" +
                "<style>${WatchAssets.BASE_CSS}img{display:block;max-width:100%;max-height:92vh;margin:auto;background:#000}" +
                "</style></head><body><div class=\"bc-wrap\"><img src=\"$src\" alt=\"$title\">" +
                "<p>$title</p><p><a class=\"bc-link\" href=\"/\">Back to library</a></p></div></body></html>"
        }

        val tag = if (isVideo) "video" else "audio"
        val mediaAttrs = if (isVideo) "playsinline preload=\"metadata\"" else "preload=\"metadata\""
        return "<!doctype html><html><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,viewport-fit=cover\">" +
            "<title>$title</title><style>${WatchAssets.BASE_CSS}${WatchAssets.PLAYER_CSS}</style></head>" +
            "<body><div class=\"bc-wrap\"><div class=\"bc-player\" id=\"bcPlayer\" data-kind=\"$tag\">" +
            "<$tag id=\"bcMedia\" $mediaAttrs src=\"$src\"></$tag>" +
            WatchAssets.overlayAndControlsHtml(isVideo, src) +
            "</div><p class=\"bc-title\">$title</p>" +
            "<p class=\"bc-hint\">Having trouble? <a class=\"bc-link\" href=\"$src\">Open the direct link</a> in VLC.</p>" +
            "<p><a class=\"bc-link\" href=\"/\">Back to library</a></p></div>" +
            "<script>${WatchAssets.playerJs()}</script></body></html>"
    }

    private fun respond(
        out: OutputStream, status: Int, contentType: String?, body: ByteArray,
        headOnly: Boolean = false, extra: Map<String, String> = emptyMap(),
    ) {
        val headers = LinkedHashMap(extra)
        headers["Content-Length"] = body.size.toString()
        writeHead(out, status, contentType, headers)
        if (!headOnly) out.write(body)
        out.flush()
    }

    private fun writeHead(out: OutputStream, status: Int, contentType: String?, headers: Map<String, String>) {
        val sb = StringBuilder("HTTP/1.1 $status ${reason(status)}\r\n")
        sb.append("SERVER: ").append(serverHeader).append("\r\n")
        sb.append("DATE: ").append(DateTimeFormatter.RFC_1123_DATE_TIME.format(ZonedDateTime.now(ZoneOffset.UTC))).append("\r\n")
        sb.append("Connection: close\r\n")
        if (contentType != null) sb.append("Content-Type: ").append(clean(contentType)).append("\r\n")
        for ((k, v) in headers) sb.append(clean(k)).append(": ").append(clean(v)).append("\r\n")
        sb.append("\r\n")
        out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
    }

    private fun clean(v: String) = v.replace("\r", "").replace("\n", "")

    private fun reason(code: Int) = when (code) {
        200 -> "OK"; 206 -> "Partial Content"; 304 -> "Not Modified"; 400 -> "Bad Request"; 403 -> "Forbidden"
        404 -> "Not Found"; 405 -> "Method Not Allowed"; 416 -> "Range Not Satisfiable"; 500 -> "Internal Server Error"
        else -> "Status"
    }
}
