package app.bettercast.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import app.bettercast.media.MediaSource
import app.bettercast.media.ReadableMedia
import app.bettercast.media.SharedItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest

/**
 * The files the user chose to share, held as persisted Storage Access Framework URIs.
 * Only these files are ever reachable by clients.
 */
class LibraryStore(private val context: Context) : MediaSource {
    private val prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)
    private val state = MutableStateFlow<List<SharedItem>>(emptyList())
    val itemsFlow: StateFlow<List<SharedItem>> = state.asStateFlow()

    override fun items(): List<SharedItem> = state.value
    override fun find(id: String): SharedItem? = state.value.firstOrNull { it.id == id }

    override fun open(item: SharedItem): ReadableMedia? = try {
        context.contentResolver.openFileDescriptor(Uri.parse(item.uri), "r")?.let { PfdMedia(it, item.size) }
    } catch (e: Exception) {
        null // file removed, permission revoked, provider gone
    }

    suspend fun load() = withContext(Dispatchers.IO) {
        val stored = prefs.getString(KEY, "").orEmpty().split('\n').filter { it.isNotBlank() }
        val resolved = stored.mapNotNull { describe(Uri.parse(it)) }
        state.value = resolved
        if (resolved.size != stored.size) persist(resolved)
    }

    suspend fun add(uris: List<Uri>) = withContext(Dispatchers.IO) {
        val added = uris.mapNotNull { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            describe(uri)
        }
        state.update { current ->
            val known = current.map { it.id }.toSet()
            (current + added.filter { it.id !in known }).also { persist(it) }
        }
    }

    suspend fun remove(id: String) = withContext(Dispatchers.IO) {
        val item = find(id) ?: return@withContext
        runCatching {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(item.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        state.update { cur -> cur.filter { it.id != id }.also { persist(it) } }
    }

    private fun persist(list: List<SharedItem>) {
        prefs.edit().putString(KEY, list.joinToString("\n") { it.uri }).apply()
    }

    private fun describe(uri: Uri): SharedItem? {
        var name: String? = null
        var size = -1L
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { c ->
                    if (!c.moveToFirst()) return null
                    val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val s = c.getColumnIndex(OpenableColumns.SIZE)
                    if (n >= 0) name = c.getString(n)
                    if (s >= 0 && !c.isNull(s)) size = c.getLong(s)
                } ?: return null
        } catch (e: Exception) {
            return null
        }
        val displayName = name ?: uri.lastPathSegment ?: "file"
        if (size < 0) size = try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
        } catch (e: Exception) { -1L }
        val provided = context.contentResolver.getType(uri)
        val mime = provided?.takeIf { it != "application/octet-stream" }
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(displayName.substringAfterLast('.', "").lowercase())
            ?: provided
            ?: "application/octet-stream"
        return SharedItem(idFor(uri), uri.toString(), displayName, mime, size)
    }

    private fun idFor(uri: Uri): String =
        MessageDigest.getInstance("SHA-1").digest(uri.toString().toByteArray())
            .take(8).joinToString("") { "%02x".format(it) }

    private companion object { const val KEY = "uris" }
}

/** Seekable, buffer-free reader over a content URI's file descriptor. */
private class PfdMedia(private val pfd: ParcelFileDescriptor, fallbackLength: Long) : ReadableMedia {
    private val stream = FileInputStream(pfd.fileDescriptor)
    private val channel: FileChannel = stream.channel
    override val length: Long = pfd.statSize.takeIf { it >= 0 } ?: fallbackLength

    override fun seek(position: Long) { channel.position(position) }
    override fun read(buf: ByteArray, off: Int, len: Int): Int = channel.read(ByteBuffer.wrap(buf, off, len))
    override fun close() {
        runCatching { channel.close() }
        runCatching { stream.close() }
        runCatching { pfd.close() }
    }
}
