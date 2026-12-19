package app.bettercast.upnp

import app.bettercast.media.SharedItem
import app.bettercast.util.xmlEscape

object Didl {
    private const val DLNA_FLAGS = "01700000000000000000000000000000"

    fun upnpClass(mime: String): String = when {
        mime.startsWith("video/") -> "object.item.videoItem"
        mime.startsWith("audio/") -> "object.item.audioItem.musicTrack"
        mime.startsWith("image/") -> "object.item.imageItem.photo"
        else -> "object.item"
    }

    /** DLNA.ORG_OP=01 advertises byte-range (seek) support, which the HTTP server implements. */
    fun protocolInfo(mime: String): String =
        if (mime.startsWith("image/")) "http-get:*:$mime:*"
        else "http-get:*:$mime:DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=$DLNA_FLAGS"

    fun wrap(inner: String): String =
        """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/">$inner</DIDL-Lite>"""

    fun rootContainer(childCount: Int, title: String): String =
        """<container id="0" parentID="-1" restricted="1" searchable="0" childCount="$childCount">""" +
            """<dc:title>${title.xmlEscape()}</dc:title><upnp:class>object.container</upnp:class></container>"""

    fun item(i: SharedItem, baseUrl: String): String =
        """<item id="${i.id.xmlEscape()}" parentID="0" restricted="1">""" +
            """<dc:title>${i.name.xmlEscape()}</dc:title><upnp:class>${upnpClass(i.mime)}</upnp:class>""" +
            """<res protocolInfo="${protocolInfo(i.mime).xmlEscape()}" size="${i.size}">${(baseUrl + i.path).xmlEscape()}</res></item>"""
}
