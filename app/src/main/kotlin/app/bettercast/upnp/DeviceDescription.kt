package app.bettercast.upnp

import app.bettercast.util.xmlEscape

object DeviceDescription {
    fun deviceXml(uuid: String, friendlyName: String): String =
        """<?xml version="1.0"?><root xmlns="urn:schemas-upnp-org:device-1-0" xmlns:dlna="urn:schemas-dlna-org:device-1-0">""" +
            """<specVersion><major>1</major><minor>0</minor></specVersion><device>""" +
            """<dlna:X_DLNADOC>DMS-1.50</dlna:X_DLNADOC>""" +
            """<deviceType>${UpnpConstants.DEVICE_TYPE}</deviceType>""" +
            """<friendlyName>${friendlyName.xmlEscape()}</friendlyName>""" +
            """<manufacturer>Better Cast</manufacturer><modelName>Better Cast</modelName><modelNumber>2.0</modelNumber>""" +
            """<UDN>uuid:$uuid</UDN><serviceList>""" +
            service(UpnpConstants.CD_TYPE, "urn:upnp-org:serviceId:ContentDirectory", "cd") +
            service(UpnpConstants.CM_TYPE, "urn:upnp-org:serviceId:ConnectionManager", "cm") +
            """</serviceList></device></root>"""

    private fun service(type: String, id: String, p: String) =
        """<service><serviceType>$type</serviceType><serviceId>$id</serviceId>""" +
            """<SCPDURL>/$p/scpd.xml</SCPDURL><controlURL>/$p/control</controlURL><eventSubURL>/$p/event</eventSubURL></service>"""

    private fun arg(name: String, dir: String, rel: String) =
        "<argument><name>$name</name><direction>$dir</direction><relatedStateVariable>$rel</relatedStateVariable></argument>"

    private fun action(name: String, vararg args: String) =
        "<action><name>$name</name>" +
            (if (args.isNotEmpty()) "<argumentList>${args.joinToString("")}</argumentList>" else "") + "</action>"

    private fun sv(name: String, type: String, events: Boolean = false, allowed: List<String> = emptyList()): String {
        val ev = if (events) "yes" else "no"
        val av = if (allowed.isEmpty()) "" else
            "<allowedValueList>" + allowed.joinToString("") { "<allowedValue>$it</allowedValue>" } + "</allowedValueList>"
        return "<stateVariable sendEvents=\"$ev\"><name>$name</name><dataType>$type</dataType>$av</stateVariable>"
    }

    private fun doc(actions: String, vars: String) =
        """<?xml version="1.0"?><scpd xmlns="urn:schemas-upnp-org:service-1-0"><specVersion><major>1</major><minor>0</minor></specVersion>""" +
            """<actionList>$actions</actionList><serviceStateTable>$vars</serviceStateTable></scpd>"""

    val contentDirectoryScpd: String = doc(
        action("GetSearchCapabilities", arg("SearchCaps", "out", "SearchCapabilities")) +
            action("GetSortCapabilities", arg("SortCaps", "out", "SortCapabilities")) +
            action("GetSystemUpdateID", arg("Id", "out", "SystemUpdateID")) +
            action(
                "Browse",
                arg("ObjectID", "in", "A_ARG_TYPE_ObjectID"),
                arg("BrowseFlag", "in", "A_ARG_TYPE_BrowseFlag"),
                arg("Filter", "in", "A_ARG_TYPE_Filter"),
                arg("StartingIndex", "in", "A_ARG_TYPE_Index"),
                arg("RequestedCount", "in", "A_ARG_TYPE_Count"),
                arg("SortCriteria", "in", "A_ARG_TYPE_SortCriteria"),
                arg("Result", "out", "A_ARG_TYPE_Result"),
                arg("NumberReturned", "out", "A_ARG_TYPE_Count"),
                arg("TotalMatches", "out", "A_ARG_TYPE_Count"),
                arg("UpdateID", "out", "A_ARG_TYPE_UpdateID"),
            ),
        sv("A_ARG_TYPE_ObjectID", "string") +
            sv("A_ARG_TYPE_BrowseFlag", "string", allowed = listOf("BrowseMetadata", "BrowseDirectChildren")) +
            sv("A_ARG_TYPE_Filter", "string") + sv("A_ARG_TYPE_Index", "ui4") + sv("A_ARG_TYPE_Count", "ui4") +
            sv("A_ARG_TYPE_SortCriteria", "string") + sv("A_ARG_TYPE_Result", "string") +
            sv("A_ARG_TYPE_UpdateID", "ui4") + sv("SearchCapabilities", "string") +
            sv("SortCapabilities", "string") + sv("SystemUpdateID", "ui4", events = true),
    )

    val connectionManagerScpd: String = doc(
        action("GetProtocolInfo", arg("Source", "out", "SourceProtocolInfo"), arg("Sink", "out", "SinkProtocolInfo")) +
            action("GetCurrentConnectionIDs", arg("ConnectionIDs", "out", "CurrentConnectionIDs")) +
            action(
                "GetCurrentConnectionInfo",
                arg("ConnectionID", "in", "A_ARG_TYPE_ConnectionID"),
                arg("RcsID", "out", "A_ARG_TYPE_RcsID"),
                arg("AVTransportID", "out", "A_ARG_TYPE_AVTransportID"),
                arg("ProtocolInfo", "out", "A_ARG_TYPE_ProtocolInfo"),
                arg("PeerConnectionManager", "out", "A_ARG_TYPE_ConnectionManager"),
                arg("PeerConnectionID", "out", "A_ARG_TYPE_ConnectionID"),
                arg("Direction", "out", "A_ARG_TYPE_Direction"),
                arg("Status", "out", "A_ARG_TYPE_ConnectionStatus"),
            ),
        sv("SourceProtocolInfo", "string", events = true) + sv("SinkProtocolInfo", "string", events = true) +
            sv("CurrentConnectionIDs", "string", events = true) +
            sv("A_ARG_TYPE_ConnectionStatus", "string", allowed = listOf("OK", "ContentFormatMismatch", "InsufficientBandwidth", "UnreliableChannel", "Unknown")) +
            sv("A_ARG_TYPE_ConnectionManager", "string") + sv("A_ARG_TYPE_Direction", "string", allowed = listOf("Input", "Output")) +
            sv("A_ARG_TYPE_ProtocolInfo", "string") + sv("A_ARG_TYPE_ConnectionID", "i4") +
            sv("A_ARG_TYPE_AVTransportID", "i4") + sv("A_ARG_TYPE_RcsID", "i4"),
    )
}
