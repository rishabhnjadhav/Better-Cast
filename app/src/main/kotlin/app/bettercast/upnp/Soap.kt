package app.bettercast.upnp

import app.bettercast.util.xmlEscape
import app.bettercast.util.xmlUnescape

class SoapResult(val status: Int, val xml: String)

object Soap {
    fun actionName(header: String?): String? =
        header?.trim()?.trim('"')?.substringAfter('#', "")?.ifEmpty { null }

    fun arg(body: String, name: String): String? {
        val re = Regex(
            "<(?:[\\w.-]+:)?$name(?:\\s[^>]*)?>(.*?)</(?:[\\w.-]+:)?$name\\s*>",
            RegexOption.DOT_MATCHES_ALL,
        )
        return re.find(body)?.groupValues?.get(1)?.xmlUnescape()
    }

    fun ok(serviceType: String, action: String, vararg args: Pair<String, String>): SoapResult {
        val inner = args.joinToString("") { (k, v) -> "<$k>${v.xmlEscape()}</$k>" }
        val xml = """<?xml version="1.0" encoding="utf-8"?>""" +
            """<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">""" +
            """<s:Body><u:${action}Response xmlns:u="$serviceType">$inner</u:${action}Response></s:Body></s:Envelope>"""
        return SoapResult(200, xml)
    }

    fun fault(code: Int, description: String): SoapResult {
        val xml = """<?xml version="1.0" encoding="utf-8"?>""" +
            """<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">""" +
            """<s:Body><s:Fault><faultcode>s:Client</faultcode><faultstring>UPnPError</faultstring><detail>""" +
            """<UPnPError xmlns="urn:schemas-upnp-org:control-1-0"><errorCode>$code</errorCode>""" +
            """<errorDescription>${description.xmlEscape()}</errorDescription></UPnPError></detail></s:Fault></s:Body></s:Envelope>"""
        return SoapResult(500, xml)
    }
}
