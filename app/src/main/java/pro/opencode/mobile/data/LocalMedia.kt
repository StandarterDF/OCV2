package pro.opencode.mobile.data

import android.content.Context
import android.util.Base64
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * Stores bulky base64 attachments (tool images, user files) in app-private files and
 * replaces them in messages/cache with a tiny [PREFIX] reference. Keeps cached chats
 * small and lets bitmaps decode lazily only when the row is visible.
 */
object LocalMedia {
    const val PREFIX = "ocv2media:"

    @Volatile private var mediaDir: File? = null

    fun init(context: Context) {
        if (mediaDir != null) return
        synchronized(this) {
            if (mediaDir == null) {
                mediaDir = File(context.applicationContext.filesDir, "chat_media").apply { mkdirs() }
            }
        }
    }

    fun isRef(value: String?): Boolean = value != null && value.startsWith(PREFIX)

    fun ref(value: String?): String? = value?.trim()?.takeIf { isRef(it) }?.takeIf { resolve(it) != null }

    private fun dir(): File? = mediaDir

    private fun resolve(ref: String): File? {
        if (!isRef(ref)) return null
        val dir = dir() ?: return null
        val name = ref.removePrefix(PREFIX).substringAfterLast('/').substringAfterLast('\\')
        if (name.isBlank() || name == "." || name == "..") return null
        return File(dir, name)
    }

    private fun extensionFor(mime: String?): String = when (mime?.trim()?.lowercase(Locale.ROOT)?.substringBefore(';')) {
        "image/png" -> "png"
        "image/jpeg", "image/jpg" -> "jpg"
        "image/webp" -> "webp"
        "image/gif" -> "gif"
        "image/bmp" -> "bmp"
        "image/heic" -> "heic"
        "image/heif" -> "heif"
        "application/pdf" -> "pdf"
        else -> "bin"
    }

    private fun hashName(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) sb.append(String.format(Locale.US, "%02x", b.toInt() and 0xFF))
        return sb.toString()
    }

    fun storeBytes(bytes: ByteArray, mime: String?): String? {
        if (bytes.isEmpty()) return null
        val dir = dir() ?: return null
        return runCatching {
            val name = hashName(bytes) + "." + extensionFor(mime)
            val file = File(dir, name)
            if (!file.isFile || file.length() != bytes.size.toLong()) {
                val tmp = File(dir, "$name.tmp")
                tmp.writeBytes(bytes)
                if (!tmp.renameTo(file)) {
                    file.writeBytes(bytes)
                    tmp.delete()
                }
            }
            PREFIX + name
        }.getOrNull()
    }

    /** Accepts either a `data:...;base64,` URI or a plain base64 payload. */
    fun storeBase64(raw: String, mimeHint: String? = null): String? {
        val t = raw.trim()
        if (t.isEmpty()) return null
        return runCatching {
            var mime = mimeHint
            var payload = t
            if (t.startsWith("data:", ignoreCase = true)) {
                val comma = t.indexOf(',')
                if (comma < 0) return@runCatching null
                val meta = t.substring(5, comma)
                if (!meta.contains(";base64", ignoreCase = true)) return@runCatching null
                mime = meta.substringBefore(';').trim().ifBlank { mimeHint }
                payload = t.substring(comma + 1)
            }
            val bytes = Base64.decode(payload, Base64.DEFAULT)
            storeBytes(bytes, mime)
        }.getOrNull()
    }

    fun readBytes(ref: String): ByteArray? =
        runCatching { resolve(ref)?.takeIf { it.isFile }?.readBytes() }.getOrNull()

    fun readBase64(ref: String): String? =
        readBytes(ref)?.let { Base64.encodeToString(it, Base64.NO_WRAP) }

    /** True for a large, unambiguous base64 payload stored in a raw file entry's `data` field. */
    fun looksLikeBase64Blob(value: String): Boolean {
        if (value.length < 1024) return false
        var checked = 0
        for (ch in value) {
            if (ch == '\n' || ch == '\r') continue
            val ok = ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '+' || ch == '/' || ch == '='
            if (!ok) return false
            checked++
            if (checked >= 256) return true
        }
        return checked >= 256
    }

    fun clear() {
        runCatching { dir()?.listFiles()?.forEach { it.delete() } }
    }
}
