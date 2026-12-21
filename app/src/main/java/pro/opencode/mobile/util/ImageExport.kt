package pro.opencode.mobile.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import pro.opencode.mobile.UiAttachment
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/** A freehand marker stroke in image-normalized coordinates (0..1) and image-width-relative width. */
data class MarkerStroke(
    val colorArgb: Int,
    val widthFraction: Float,
    val points: List<Pair<Float, Float>>,
)

/** Draws [strokes] over a copy of [base] (the original bitmap is left untouched). */
fun renderAnnotatedBitmap(base: Bitmap, strokes: List<MarkerStroke>): Bitmap {
    val out = base.copy(Bitmap.Config.ARGB_8888, true)
    if (strokes.isEmpty()) return out
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    for (s in strokes) {
        if (s.points.isEmpty()) continue
        paint.color = s.colorArgb
        paint.strokeWidth = (s.widthFraction * out.width).coerceAtLeast(1f)
        if (s.points.size == 1) {
            val (nx, ny) = s.points[0]
            canvas.drawCircle(nx * out.width, ny * out.height, paint.strokeWidth / 2f, paint.apply { style = Paint.Style.FILL })
            paint.style = Paint.Style.STROKE
            continue
        }
        val path = Path()
        val (x0, y0) = s.points[0]
        path.moveTo(x0 * out.width, y0 * out.height)
        for (i in 1 until s.points.size) {
            val (x, y) = s.points[i]
            path.lineTo(x * out.width, y * out.height)
        }
        canvas.drawPath(path, paint)
    }
    return out
}

private fun encodeBitmap(bitmap: Bitmap, format: Bitmap.CompressFormat, quality: Int): ByteArray {
    val out = ByteArrayOutputStream()
    bitmap.compress(format, quality, out)
    return out.toByteArray()
}

/** Converts a (possibly edited) bitmap into a chat attachment, compressing when the server is remote. */
fun bitmapToAttachment(bitmap: Bitmap, name: String = "image.jpg", compress: Boolean = false): UiAttachment {
    var bmp = bitmap
    if (compress) {
        val maxSide = maxOf(bmp.width, bmp.height)
        if (maxSide > 1600) {
            val k = 1600f / maxSide
            bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1), true)
        }
    }
    val bytes = encodeBitmap(bmp, Bitmap.CompressFormat.JPEG, if (compress) 82 else 92)
    val clean = name.substringBeforeLast('.').ifBlank { "image" } + ".jpg"
    return UiAttachment(clean, "image/jpeg", Base64.encodeToString(bytes, Base64.NO_WRAP))
}

/** Saves the bitmap into the system gallery (Pictures/OpenCode) and returns the new content URI. */
fun saveBitmapToGallery(context: Context, bitmap: Bitmap, name: String = "opencode_${System.currentTimeMillis()}.jpg"): Uri? {
    val clean = if (name.endsWith(".jpg", true) || name.endsWith(".jpeg", true)) name else "$name.jpg"
    return runCatching {
        val bytes = encodeBitmap(bitmap, Bitmap.CompressFormat.JPEG, 92)
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, clean)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/OpenCode")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching null
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "OpenCode")
            dir.mkdirs()
            val file = File(dir, clean)
            FileOutputStream(file).use { it.write(bytes) }
            MediaStore.Images.Media.insertImage(context.contentResolver, bitmap, clean, null)?.let { Uri.parse(it) } ?: Uri.fromFile(file)
        }
    }.getOrNull()
}

/** Writes the bitmap into cache and opens the system share sheet ("отправить"). */
fun shareBitmap(context: Context, bitmap: Bitmap, name: String = "opencode_${System.currentTimeMillis()}.jpg", title: String = "Поделиться изображением") {
    runCatching {
        val clean = name.substringBeforeLast('.').ifBlank { "image" } + ".jpg"
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, clean)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        shareCachedFile(context, file, "image/jpeg", title)
    }
}
