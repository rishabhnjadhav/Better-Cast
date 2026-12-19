package app.bettercast

import app.bettercast.server.StreamTuner
import org.junit.Assert.assertEquals
import org.junit.Test

class StreamTunerTest {
    private val ms = 1_000_000L

    @Test fun growsWhileWritesAreFastAndStopsAtMax() {
        val t = StreamTuner(32 * 1024, 256 * 1024, 64 * 1024)
        repeat(10) { t.onWrite(t.chunk, 1 * ms) }
        assertEquals(256 * 1024, t.chunk)
    }

    @Test fun shrinksWhenClientIsSlowAndStopsAtMin() {
        val t = StreamTuner(32 * 1024, 256 * 1024, 256 * 1024)
        repeat(10) { t.onWrite(t.chunk, 900 * ms) }
        assertEquals(32 * 1024, t.chunk)
    }

    @Test fun shortFinalWriteDoesNotGrow() {
        val t = StreamTuner(32 * 1024, 256 * 1024, 64 * 1024)
        t.onWrite(1000, 1 * ms)
        assertEquals(64 * 1024, t.chunk)
    }

    @Test fun middlingWritesKeepSize() {
        val t = StreamTuner(32 * 1024, 256 * 1024, 64 * 1024)
        t.onWrite(64 * 1024, 100 * ms)
        assertEquals(64 * 1024, t.chunk)
    }
}
