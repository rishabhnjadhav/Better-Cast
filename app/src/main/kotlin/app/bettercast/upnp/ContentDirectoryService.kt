package app.bettercast.upnp

import app.bettercast.media.MediaSource

/** Flat library: container "0" holds every shared item. */
class ContentDirectoryService(private val source: MediaSource, private val rootTitle: String) {

    private fun updateId(): Int = source.items().hashCode() and 0x7fffffff

    fun handle(action: String?, body: String, baseUrl: String): SoapResult = when (action) {
        "Browse" -> browse(body, baseUrl)
        "GetSystemUpdateID" -> Soap.ok(UpnpConstants.CD_TYPE, "GetSystemUpdateID", "Id" to updateId().toString())
        "GetSearchCapabilities" -> Soap.ok(UpnpConstants.CD_TYPE, "GetSearchCapabilities", "SearchCaps" to "")
        "GetSortCapabilities" -> Soap.ok(UpnpConstants.CD_TYPE, "GetSortCapabilities", "SortCaps" to "")
        else -> Soap.fault(401, "Invalid Action")
    }

    private fun browse(body: String, baseUrl: String): SoapResult {
        val objectId = Soap.arg(body, "ObjectID") ?: return Soap.fault(402, "Invalid Args")
        val flag = Soap.arg(body, "BrowseFlag") ?: return Soap.fault(402, "Invalid Args")
        val start = Soap.arg(body, "StartingIndex")?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val count = Soap.arg(body, "RequestedCount")?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val items = source.items()

        val (didl, returned, total) = when (flag) {
            "BrowseMetadata" -> {
                if (objectId == "0") Triple(Didl.rootContainer(items.size, rootTitle), 1, 1)
                else {
                    val item = items.firstOrNull { it.id == objectId } ?: return Soap.fault(701, "No such object")
                    Triple(Didl.item(item, baseUrl), 1, 1)
                }
            }
            "BrowseDirectChildren" -> {
                if (objectId != "0") return Soap.fault(701, "No such object")
                val rest = items.drop(start)
                val page = if (count > 0) rest.take(count) else rest
                Triple(page.joinToString("") { Didl.item(it, baseUrl) }, page.size, items.size)
            }
            else -> return Soap.fault(402, "Invalid Args")
        }
        return Soap.ok(
            UpnpConstants.CD_TYPE, "Browse",
            "Result" to Didl.wrap(didl),
            "NumberReturned" to returned.toString(),
            "TotalMatches" to total.toString(),
            "UpdateID" to updateId().toString(),
        )
    }
}

object ConnectionManagerService {
    private val SOURCE_PROTOCOLS = listOf(
        "video/mp4", "video/x-matroska", "video/x-msvideo", "video/webm", "video/mpeg",
        "audio/mpeg", "audio/mp4", "audio/flac", "audio/x-wav", "image/jpeg", "image/png",
    ).joinToString(",") { "http-get:*:$it:*" }

    fun handle(action: String?): SoapResult = when (action) {
        "GetProtocolInfo" -> Soap.ok(UpnpConstants.CM_TYPE, "GetProtocolInfo", "Source" to SOURCE_PROTOCOLS, "Sink" to "")
        "GetCurrentConnectionIDs" -> Soap.ok(UpnpConstants.CM_TYPE, "GetCurrentConnectionIDs", "ConnectionIDs" to "0")
        "GetCurrentConnectionInfo" -> Soap.ok(
            UpnpConstants.CM_TYPE, "GetCurrentConnectionInfo",
            "RcsID" to "-1", "AVTransportID" to "-1", "ProtocolInfo" to "",
            "PeerConnectionManager" to "", "PeerConnectionID" to "-1",
            "Direction" to "Output", "Status" to "OK",
        )
        else -> Soap.fault(401, "Invalid Action")
    }
}
