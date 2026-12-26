package pro.opencode.mobile.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pro.opencode.mobile.UiAttachment
import pro.opencode.mobile.data.LocalMedia
import java.io.ByteArrayOutputStream

private const val MAX_IMAGE_DIM = 1600
private const val MAX_FILE_BYTES = 10 * 1024 * 1024

fun displayName(context: Context, uri: Uri): String? {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx)
            }
        }
    }
    return uri.lastPathSegment
}

/**
 * Read a photo picked from the gallery. On a remote connection [compress] is true: the picture is
 * scaled to 1600 px and re-encoded as JPEG 82 to save mobile traffic. On the local network the
 * original file is sent untouched (unless it exceeds the 10 MB attachment limit).
 */
suspend fun loadImageAttachment(context: Context, uri: Uri, compress: Boolean = true): UiAttachment? = withContext(Dispatchers.IO) {
    runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
        val name = displayName(context, uri) ?: "image.jpg"
        if (!compress && raw.size <= MAX_FILE_BYTES) {
            val mime = context.contentResolver.getType(uri)?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
            return@runCatching UiAttachment(name, mime, Base64.encodeToString(raw, Base64.NO_WRAP))
        }
        val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size)
        if (bmp != null) {
            val maxSide = maxOf(bmp.width, bmp.height)
            val scaled = if (maxSide > MAX_IMAGE_DIM) {
                val k = MAX_IMAGE_DIM.toFloat() / maxSide
                Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1), true)
            } else bmp
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            val bytes = out.toByteArray()
            if (bytes.size > 12 * 1024 * 1024) return@runCatching null
            UiAttachment(
                name = name.substringBeforeLast('.').ifBlank { "image" } + ".jpg",
                mime = "image/jpeg",
                base64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
            )
        } else {
            if (raw.size > MAX_FILE_BYTES) return@runCatching null
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            UiAttachment(name, mime, Base64.encodeToString(raw, Base64.NO_WRAP))
        }
    }.getOrNull()
}

suspend fun loadFileAttachment(context: Context, uri: Uri, compress: Boolean = true): UiAttachment? = withContext(Dispatchers.IO) {
    runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
        if (raw.size > MAX_FILE_BYTES) return@runCatching null
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        if (mime.startsWith("image/")) {
            loadImageAttachment(context, uri, compress)
        } else {
            UiAttachment(displayName(context, uri) ?: "file", mime, Base64.encodeToString(raw, Base64.NO_WRAP))
        }
    }.getOrNull()
}

/** Encode a (possibly marker-edited) bitmap back into an attachment, replacing the original. */
fun attachmentFromBitmap(original: UiAttachment, bmp: Bitmap, quality: Int = 90): UiAttachment {
    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
    var bytes = out.toByteArray()
    if (bytes.size > 8 * 1024 * 1024) {
        val out2 = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 75, out2)
        bytes = out2.toByteArray()
    }
    val base = original.name.substringBeforeLast('.').ifBlank { "image" }
    return original.copy(
        name = "$base.jpg",
        mime = "image/jpeg",
        base64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
    )
}

/**
 * Decode a base64 image from a message. [maxSide] limits the decoded size (thumbnails); pass null
 * (default) for the full-resolution image, e.g. in the fullscreen viewer.
 */
fun decodeBase64Image(data: String?, maxSide: Int? = null): Bitmap? {
    if (data.isNullOrBlank()) return null
    return runCatching {
        val bytes = if (LocalMedia.isRef(data)) LocalMedia.readBytes(data) else Base64.decode(data, Base64.DEFAULT)
        if (bytes == null || bytes.isEmpty()) return@runCatching null
        if (maxSide == null) return@runCatching BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxSide || bounds.outHeight / sample > maxSide) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()
}

// Chat rows are disposed when scrolled out of LazyColumn; re-decoding the same attachment on
// every scroll back into view made photo-heavy chats stutter. Keep decoded bitmaps within a
// byte budget instead of a tiny fixed entry count.
private const val DECODED_IMAGE_CACHE_BYTES = 20 * 1024 * 1024
private val decodedImageCache = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
    var totalBytes = 0
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean {
        if (totalBytes <= DECODED_IMAGE_CACHE_BYTES) return false
        totalBytes -= eldest?.value?.byteCount ?: 0
        return true
    }
}
private val decodedImageLock = Any()

private fun decodedImageKey(data: String, maxSide: Int?): String =
    "${maxSide ?: "full"}|${data.length}|${data.hashCode()}"

fun cachedBase64Image(data: String?, maxSide: Int? = null): Bitmap? {
    if (data.isNullOrBlank()) return null
    val key = decodedImageKey(data, maxSide)
    return synchronized(decodedImageLock) { decodedImageCache[key] }
}

fun decodeBase64ImageCached(data: String?, maxSide: Int? = null): Bitmap? {
    if (data.isNullOrBlank()) return null
    val key = decodedImageKey(data, maxSide)
    synchronized(decodedImageLock) { decodedImageCache[key] }?.let { return it }
    val bmp = decodeBase64Image(data, maxSide) ?: return null
    synchronized(decodedImageLock) {
        decodedImageCache.remove(key)?.let { decodedImageCache.totalBytes -= it.byteCount }
        decodedImageCache[key] = bmp
        decodedImageCache.totalBytes += bmp.byteCount
    }
    return bmp
}
