package app.bettercast

import app.bettercast.http.HttpParseException
import app.bettercast.http.HttpRequestParser
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HttpRequestParserTest {
    private fun parse(s: String) = HttpRequestParser.parse(s.toByteArray(Charsets.ISO_8859_1).inputStream())

    @Test fun simpleGet() {
        val r = parse("GET /media/ab.mp4?x=1 HTTP/1.1\r\nHost: tv\r\nRange: bytes=0-9\r\n\r\n")!!
        assertEquals("GET", r.method); assertEquals("/media/ab.mp4", r.path); assertEquals("bytes=0-9", r.header("RANGE"))
    }

    @Test fun postBody() {
        val r = parse("POST /cd/control HTTP/1.1\r\nContent-Length: 5\r\n\r\nhello")!!
        assertArrayEquals("hello".toByteArray(), r.body)
    }

    @Test fun emptyStreamIsNull() = assertNull(parse(""))
    @Test(expected = HttpParseException::class) fun badRequestLine() { parse("NONSENSE\r\n\r\n") }
    @Test(expected = HttpParseException::class) fun oversizedBody() { parse("POST / HTTP/1.1\r\nContent-Length: 99999999\r\n\r\n") }
    @Test(expected = HttpParseException::class) fun truncatedBody() { parse("POST / HTTP/1.1\r\nContent-Length: 10\r\n\r\nabc") }
    @Test(expected = HttpParseException::class) fun chunkedRejected() { parse("POST / HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n") }
    @Test(expected = HttpParseException::class) fun overlongLine() { parse("GET /" + "a".repeat(9000) + " HTTP/1.1\r\n\r\n") }
}
