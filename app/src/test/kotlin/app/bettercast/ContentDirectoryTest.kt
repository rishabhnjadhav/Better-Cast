package app.bettercast

import app.bettercast.media.MediaSource
import app.bettercast.media.ReadableMedia
import app.bettercast.media.SharedItem
import app.bettercast.upnp.ContentDirectoryService
import app.bettercast.upnp.Soap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentDirectoryTest {
    private val items = listOf(
        SharedItem("a1", "content://a", "Holiday <1> & 2.mp4", "video/mp4", 100),
        SharedItem("b2", "content://b", "Photo.jpg", "image/jpeg", 50),
        SharedItem("c3", "content://c", "Song.flac", "audio/flac", 10),
    )
    private val source = object : MediaSource {
        override fun items() = items
        override fun find(id: String) = items.firstOrNull { it.id == id }
        override fun open(item: SharedItem): ReadableMedia? = null
    }
    private val cd = ContentDirectoryService(source, "Better Cast")

    private fun browse(id: String, flag: String, start: Int = 0, count: Int = 0) =
        cd.handle(
            "Browse",
            "<s:Envelope><s:Body><u:Browse><ObjectID>$id</ObjectID><BrowseFlag>$flag</BrowseFlag><Filter>*</Filter>" +
                "<StartingIndex>$start</StartingIndex><RequestedCount>$count</RequestedCount><SortCriteria></SortCriteria></u:Browse></s:Body></s:Envelope>",
            "http://192.168.1.5:8200",
        )

    @Test fun rootChildrenListsAll() {
        val r = browse("0", "BrowseDirectChildren")
        assertEquals(200, r.status)
        assertTrue(r.xml.contains("<NumberReturned>3</NumberReturned>"))
        assertTrue(r.xml.contains("<TotalMatches>3</TotalMatches>"))
    }

    @Test fun pagingRespectsStartAndCount() {
        val r = browse("0", "BrowseDirectChildren", start = 1, count = 1)
        assertTrue(r.xml.contains("<NumberReturned>1</NumberReturned>"))
        assertTrue(r.xml.contains("<TotalMatches>3</TotalMatches>"))
        assertTrue(r.xml.contains("Photo.jpg"))
    }

    @Test fun titlesAreEscaped() {
        val xml = browse("0", "BrowseDirectChildren").xml
        assertTrue(!xml.contains("Holiday <1>"))
        assertTrue(xml.contains("Holiday &amp;lt;1&amp;gt; &amp;amp; 2.mp4"))
    }

    @Test fun metadataForItemAndRoot() {
        assertEquals(200, browse("b2", "BrowseMetadata").status)
        assertEquals(200, browse("0", "BrowseMetadata").status)
    }

    @Test fun unknownObjectIs701() {
        val r = browse("nope", "BrowseMetadata")
        assertEquals(500, r.status); assertTrue(r.xml.contains("<errorCode>701</errorCode>"))
        assertTrue(browse("a1", "BrowseDirectChildren").xml.contains("701"))
    }

    @Test fun unknownActionIs401() = assertTrue(cd.handle("Bogus", "", "http://x").xml.contains("401"))

    @Test fun actionNameParsing() {
        assertEquals("Browse", Soap.actionName("\"urn:schemas-upnp-org:service:ContentDirectory:1#Browse\""))
        assertEquals(null, Soap.actionName(null))
    }
}
