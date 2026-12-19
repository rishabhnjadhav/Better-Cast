package app.bettercast

import app.bettercast.media.MediaSource
import app.bettercast.media.ReadableMedia
import app.bettercast.media.SharedItem
import app.bettercast.server.MediaServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Generates bytes from the offset, so a 5 GiB "file" costs no memory or disk. */
private class PatternMedia(override val length: Long) : ReadableMedia {
    private var pos = 0L
    override fun seek(position: Long) { pos = position }
    override fun read(buf: ByteArray, off: Int, len: Int): Int {
        if (pos >= length) return -1
        val n = minOf(len.toLong(), length - pos).toInt()
        for (i in 0 until n) buf[off + i] = pattern(pos + i)
        pos += n
        return n
    }
    override fun close() {}
    companion object { fun pattern(p: Long): Byte = (p % 251).toByte() }
}

private const val BIG = 5L * 1024 * 1024 * 1024

private class TestSource(private val explode: Boolean = false) : MediaSource {
    val item = SharedItem("abc123", "content://x", "Movie.mp4", "video/mp4", BIG)
    val image = SharedItem("img001", "content://y", "Pic.jpg", "image/jpeg", 1000)
    override fun items() = listOf(item, image)
    override fun find(id: String): SharedItem? {
        if (explode && id == "boom") throw IllegalStateException("simulated bug")
        return items().firstOrNull { it.id == id }
    }
    override fun open(item: SharedItem): ReadableMedia = PatternMedia(item.size)
}

class MediaServerTest {
    private val source = TestSource()
    private val server = MediaServer(source, "test-uuid", "Test", "Test/1.0", maxChunkBytes = 16 * 1024)
    private var port = 0

    @Before fun start() { port = server.start(0) }
    @After fun stop() { server.stop() }

    private fun conn(path: String, method: String = "GET", range: String? = null, p: Int = port): HttpURLConnection =
        (URL("http://127.0.0.1:$p$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method; readTimeout = 20_000
            if (range != null) setRequestProperty("Range", range)
        }

    private fun rawStatus(p: Int, request: String): String? = Socket("127.0.0.1", p).use { s ->
        s.soTimeout = 5_000
        s.getOutputStream().write(request.toByteArray())
        s.getInputStream().bufferedReader().readLine()
    }

    @Test fun fullHeadersWithoutReadingBody() {
        val c = conn("/media/abc123.mp4", "HEAD")
        assertEquals(200, c.responseCode)
        assertEquals(BIG, c.contentLengthLong)
        assertEquals("bytes", c.getHeaderField("Accept-Ranges"))
        assertEquals("video/mp4", c.contentType)
        assertNotNull(c.getHeaderField("ETag"))
    }

    @Test fun seekDeepIntoHugeFile() {
        val start = 4_999_999_000L
        val c = conn("/media/abc123.mp4", range = "bytes=$start-${start + 999}")
        assertEquals(206, c.responseCode)
        assertEquals("bytes $start-${start + 999}/$BIG", c.getHeaderField("Content-Range"))
        val body = c.inputStream.readBytes()
        assertEquals(1000, body.size)
        assertArrayEquals(ByteArray(1000) { PatternMedia.pattern(start + it) }, body)
    }

    @Test fun browserStyleOpenEndedFirstRequestGets206() {
        val c = conn("/media/abc123.mp4", range = "bytes=0-")
        assertEquals(206, c.responseCode)
        assertEquals("bytes 0-${BIG - 1}/$BIG", c.getHeaderField("Content-Range"))
        c.inputStream.use { it.read(ByteArray(4096)) } // browsers read some, then seek: drop the connection
    }

    @Test fun suffixRange() {
        val c = conn("/media/abc123.mp4", range = "bytes=-10")
        assertEquals(206, c.responseCode)
        assertEquals(10, c.inputStream.readBytes().size)
    }

    @Test fun unsatisfiableRange() {
        val c = conn("/media/abc123.mp4", range = "bytes=$BIG-")
        assertEquals(416, c.responseCode)
        assertEquals("bytes */$BIG", c.getHeaderField("Content-Range"))
    }

    @Test fun ifRangeMismatchServesWholeEntityNotPartial() {
        val c = conn("/media/img001.jpg", range = "bytes=0-9").apply { setRequestProperty("If-Range", "\"stale\"") }
        assertEquals(200, c.responseCode)
        assertEquals(1000, c.inputStream.readBytes().size)
    }

    @Test fun ifRangeMatchHonoursRange() {
        val etag = conn("/media/img001.jpg", "HEAD").getHeaderField("ETag")
        val c = conn("/media/img001.jpg", range = "bytes=0-9").apply { setRequestProperty("If-Range", etag) }
        assertEquals(206, c.responseCode)
        assertEquals(10, c.inputStream.readBytes().size)
    }

    @Test fun conditionalGetReturns304() {
        val etag = conn("/media/img001.jpg", "HEAD").getHeaderField("ETag")
        val c = conn("/media/img001.jpg").apply { setRequestProperty("If-None-Match", etag) }
        assertEquals(304, c.responseCode)
    }

    @Test fun clientDisconnectMidStreamDoesNotBreakServer() {
        val c = conn("/media/abc123.mp4", range = "bytes=0-99999999")
        c.inputStream.use { it.read(ByteArray(1024)) }
        Thread.sleep(300)
        assertEquals(200, conn("/media/abc123.mp4", "HEAD").responseCode)
        repeat(30) { if (server.activeStreams.get() != 0) Thread.sleep(100) }
        assertEquals(0, server.activeStreams.get())
    }

    @Test fun unknownAndTraversalIdsAre404() {
        assertEquals(404, conn("/media/nope.mp4").responseCode)
        assertEquals(404, conn("/media/..%2F..%2Fetc%2Fpasswd").responseCode)
        assertEquals(404, conn("/secret").responseCode)
        assertEquals(404, conn("/watch/nope").responseCode)
    }

    @Test fun deviceDescriptionIsServed() {
        val c = conn("/description.xml")
        assertEquals(200, c.responseCode)
        val xml = c.inputStream.readBytes().decodeToString()
        assertTrue(xml.contains("uuid:test-uuid")); assertTrue(xml.contains("MediaServer:1"))
    }

    @Test fun watchPageEmbedsVideoWithSameOriginSource() {
        val c = conn("/watch/abc123")
        assertEquals(200, c.responseCode)
        val html = c.inputStream.readBytes().decodeToString()
        assertTrue(html.contains("<video")); assertTrue(html.contains("src=\"/media/abc123.mp4\""))
        assertTrue(c.getHeaderField("Content-Security-Policy").contains("media-src 'self'"))
    }

    /** Regression test for the "permanently muted" bug: autoplay-with-sound forced a silent, stuck mute. */
    @Test fun watchPageVideoHasNoAutoplayAndFullCustomControls() {
        val html = conn("/watch/abc123").inputStream.readBytes().decodeToString()
        assertTrue(!html.contains("autoplay"))
        assertTrue(!html.contains("<video controls")) // native controls are replaced, not just styled
        for (id in listOf("bcMedia", "bcPlay", "bcMute", "bcVol", "bcSeek", "bcSpeed", "bcPip", "bcFull", "bcBigPlay", "bcError"))
            assertTrue("missing #$id", html.contains("id=\"$id\""))
    }

    @Test fun watchPageCspAllowsOnlyItsOwnInlineScriptAndStyle() {
        val csp = conn("/watch/abc123").getHeaderField("Content-Security-Policy")
        assertTrue(csp.contains("default-src 'none'"))
        assertTrue(csp.contains("script-src 'unsafe-inline'"))
        assertTrue(csp.contains("style-src 'unsafe-inline'"))
    }

    @Test fun watchPageAudioHasNoVideoOnlyControlsAndNoAutoplay() {
        val audioItem = SharedItem("snd1", "content://s", "Song.mp3", "audio/mpeg", 500)
        val audioSource = object : MediaSource {
            override fun items() = listOf(audioItem)
            override fun find(id: String) = if (id == audioItem.id) audioItem else null
            override fun open(item: SharedItem): ReadableMedia = PatternMedia(item.size)
        }
        val s2 = MediaServer(audioSource, "u", "T", "T/1")
        val p = s2.start(0)
        val html = try {
            val c = conn("/watch/snd1", p = p)
            assertEquals(200, c.responseCode)
            c.inputStream.readBytes().decodeToString()
        } finally { s2.stop() }
        assertTrue(html.contains("<audio")); assertTrue(!html.contains("<audio controls")); assertTrue(!html.contains("autoplay"))
        assertTrue(html.contains("id=\"bcPlay\"")); assertTrue(!html.contains("id=\"bcFull\""))
        assertTrue(!html.contains("id=\"bcPip\""))
    }

    @Test fun watchPageImageHasNoPlayerChrome() {
        val html = conn("/watch/img001").inputStream.readBytes().decodeToString()
        assertTrue(html.contains("<img")); assertTrue(!html.contains("bcMedia"))
    }

    @Test fun soapBrowseReturnsMediaUrl() {
        val c = conn("/cd/control", "POST").apply {
            doOutput = true
            setRequestProperty("SOAPACTION", "\"urn:schemas-upnp-org:service:ContentDirectory:1#Browse\"")
            outputStream.write(
                ("<Envelope><Body><u:Browse><ObjectID>0</ObjectID><BrowseFlag>BrowseDirectChildren</BrowseFlag>" +
                    "<StartingIndex>0</StartingIndex><RequestedCount>0</RequestedCount></u:Browse></Body></Envelope>").toByteArray(),
            )
        }
        assertEquals(200, c.responseCode)
        val xml = c.inputStream.readBytes().decodeToString()
        assertTrue(xml.contains("/media/abc123.mp4")); assertTrue(xml.contains("<NumberReturned>2</NumberReturned>"))
    }

    @Test fun hostnameHostHeaderIsRejected() {
        fun status(host: String) = rawStatus(port, "GET /description.xml HTTP/1.1\r\nHost: $host\r\n\r\n")!!
        assertTrue(status("rebind.attacker.example").contains("403"))
        assertTrue(status("192.168.1.5:8200").contains("200"))
        assertTrue(status("[fe80::1]:8200").contains("200"))
    }

    @Test fun malformedRequestGets400() {
        assertTrue(rawStatus(port, "garbage\r\n\r\n")!!.contains("400"))
    }

    @Test fun manyParallelClientsAllGetCorrectBytesAndCountersReturnToZero() {
        val clients = 8; val each = 8L * 1024 * 1024
        val pool = Executors.newFixedThreadPool(clients)
        val ok = AtomicInteger(0)
        val done = CountDownLatch(clients)
        repeat(clients) { n ->
            pool.execute {
                try {
                    val start = n * 600_000_000L
                    val c = conn("/media/abc123.mp4", range = "bytes=$start-${start + each - 1}")
                    var total = 0L; var good = true
                    c.inputStream.use { ins ->
                        val b = ByteArray(64 * 1024)
                        while (true) {
                            val r = ins.read(b); if (r < 0) break
                            if (b[0] != PatternMedia.pattern(start + total) || b[r - 1] != PatternMedia.pattern(start + total + r - 1)) good = false
                            total += r
                        }
                    }
                    if (good && total == each) ok.incrementAndGet()
                } finally { done.countDown() }
            }
        }
        assertTrue(done.await(60, TimeUnit.SECONDS)); pool.shutdown()
        assertEquals(clients, ok.get())
        repeat(30) { if (server.activeStreams.get() != 0) Thread.sleep(100) }
        assertEquals(0, server.activeStreams.get())
        assertEquals(clients * each, server.bytesServed.get())
    }

    /** Large sequential transfer, never buffered. Prints loopback MB/s (includes synthetic data generation, so a floor for the server itself). */
    @Test fun streamsHalfAGibibyteWithoutBufferingAndReportsThroughput() {
        val big = MediaServer(source, "u", "T", "T/1", maxChunkBytes = 256 * 1024)
        val p = big.start(0)
        try {
            val size = 512L * 1024 * 1024
            val t0 = System.nanoTime()
            val c = conn("/media/abc123.mp4", range = "bytes=0-${size - 1}", p = p)
            var total = 0L
            c.inputStream.use { ins ->
                val b = ByteArray(256 * 1024)
                while (true) { val r = ins.read(b); if (r < 0) break; total += r }
            }
            val secs = (System.nanoTime() - t0) / 1e9
            println("loopback throughput: %.0f MB/s (%d bytes in %.2f s)".format(total / 1e6 / secs, total, secs))
            assertEquals(size, total)
        } finally { big.stop() }
    }

    /** No session timer: a reader slower than the server's read timeout must still finish. */
    @Test fun slowReaderLongerThanReadTimeoutIsNotCut() {
        val s2 = MediaServer(source, "u", "T", "T/1", maxChunkBytes = 16 * 1024, readTimeoutMs = 300)
        val p = s2.start(0)
        try {
            val c = conn("/media/abc123.mp4", range = "bytes=0-${64L * 1024 * 1024 - 1}", p = p)
            var total = 0L
            c.inputStream.use { ins ->
                val b = ByteArray(64 * 1024)
                total += ins.read(b)
                Thread.sleep(1200) // 4x the read timeout while the server is blocked writing (64 MiB exceeds socket buffers)
                while (true) { val r = ins.read(b); if (r < 0) break; total += r }
            }
            assertEquals(64L * 1024 * 1024, total)
        } finally { s2.stop() }
    }

    @Test fun anUnexpectedHandlerErrorDoesNotKillTheListener() {
        val s2 = MediaServer(TestSource(explode = true), "u", "T", "T/1")
        val p = s2.start(0)
        try {
            runCatching { rawStatus(p, "GET /media/boom.mp4 HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n") } // closed without a reply
            assertEquals(200, conn("/description.xml", p = p).responseCode)
            assertEquals(200, conn("/media/abc123.mp4", "HEAD", p = p).responseCode)
        } finally { s2.stop() }
    }

    @Test fun staleConnectionsAreEvictedOnlyWhenTheServerIsFull() {
        val s2 = MediaServer(TestSource(), "u", "T", "T/1", readTimeoutMs = 20_000, maxConnections = 2, stallEvictAfterMs = 500)
        val p = s2.start(0)
        val idle = ArrayList<Socket>()
        try {
            repeat(2) { idle.add(Socket("127.0.0.1", p)) } // connect, send nothing: server is now full
            Thread.sleep(100)
            // fresh connections are healthy: the newcomer is refused rather than evicting them
            val refused = Socket("127.0.0.1", p).use { it.soTimeout = 3000; it.getInputStream().read() }
            assertEquals(-1, refused)
            Thread.sleep(700) // now both idle ones count as stalled
            assertEquals(200, conn("/description.xml", p = p).responseCode)
        } finally { idle.forEach { runCatching { it.close() } }; s2.stop() }
    }
}
