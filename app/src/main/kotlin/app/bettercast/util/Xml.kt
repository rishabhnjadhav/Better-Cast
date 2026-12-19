package app.bettercast.util

/** Escapes text for XML and drops characters that are illegal in XML 1.0. */
fun String.xmlEscape(): String {
    val sb = StringBuilder(length + 16)
    for (c in this) {
        when {
            c == '&' -> sb.append("&amp;")
            c == '<' -> sb.append("&lt;")
            c == '>' -> sb.append("&gt;")
            c == '"' -> sb.append("&quot;")
            c == '\'' -> sb.append("&apos;")
            c.code < 0x20 && c != '\t' && c != '\n' && c != '\r' -> Unit
            else -> sb.append(c)
        }
    }
    return sb.toString()
}

fun String.xmlUnescape(): String =
    replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
