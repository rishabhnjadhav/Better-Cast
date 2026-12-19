package app.bettercast.media

import java.io.Closeable

data class SharedItem(
    val id: String,
    val uri: String,
    val name: String,
    val mime: String,
    val size: Long,
) {
    private val extension: String
        get() = name.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }.take(5)

    /** Path clients fetch. The extension is cosmetic (some TVs sniff it); lookup uses only [id]. */
    val path: String get() = if (extension.isEmpty()) "/media/$id" else "/media/$id.$extension"
}

/** Random-access reader over one shared file. Implementations must not load the file into memory. */
interface ReadableMedia : Closeable {
    val length: Long
    fun seek(position: Long)
    fun read(buf: ByteArray, off: Int, len: Int): Int
}

interface MediaSource {
    fun items(): List<SharedItem>
    fun find(id: String): SharedItem?
    fun open(item: SharedItem): ReadableMedia?
}
