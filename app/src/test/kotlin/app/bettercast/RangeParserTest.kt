package app.bettercast

import app.bettercast.http.RangeParser
import app.bettercast.http.RangeResult
import org.junit.Assert.assertEquals
import org.junit.Test

class RangeParserTest {
    private val len = 1000L

    @Test fun noHeaderIsFull() = assertEquals(RangeResult.Full, RangeParser.parse(null, len))
    @Test fun closedRange() = assertEquals(RangeResult.Partial(0, 99), RangeParser.parse("bytes=0-99", len))
    @Test fun openEnded() = assertEquals(RangeResult.Partial(900, 999), RangeParser.parse("bytes=900-", len))
    @Test fun suffix() = assertEquals(RangeResult.Partial(900, 999), RangeParser.parse("bytes=-100", len))
    @Test fun suffixLargerThanFile() = assertEquals(RangeResult.Partial(0, 999), RangeParser.parse("bytes=-5000", len))
    @Test fun endClamped() = assertEquals(RangeResult.Partial(500, 999), RangeParser.parse("bytes=500-5000", len))
    @Test fun startBeyondEnd() = assertEquals(RangeResult.Unsatisfiable, RangeParser.parse("bytes=1000-", len))
    @Test fun zeroSuffix() = assertEquals(RangeResult.Unsatisfiable, RangeParser.parse("bytes=-0", len))
    @Test fun reversedIsIgnored() = assertEquals(RangeResult.Full, RangeParser.parse("bytes=50-10", len))
    @Test fun multiRangeFallsBackToFull() = assertEquals(RangeResult.Full, RangeParser.parse("bytes=0-1,5-6", len))
    @Test fun garbageIsFull() = assertEquals(RangeResult.Full, RangeParser.parse("bytes=abc-def", len))
    @Test fun otherUnitIsFull() = assertEquals(RangeResult.Full, RangeParser.parse("items=0-1", len))
    @Test fun emptyFileIsFull() = assertEquals(RangeResult.Full, RangeParser.parse("bytes=0-1", 0))
    @Test fun largeOffsets() =
        assertEquals(RangeResult.Partial(5_000_000_000L, 5_000_000_999L), RangeParser.parse("bytes=5000000000-5000000999", 6_000_000_000L))
}
