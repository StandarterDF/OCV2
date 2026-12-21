package pro.opencode.mobile.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer

/**
 * Decodes QR codes from camera frames (YUV) and gallery images.
 * ZXing hints: QR only, TRY_HARDER and ALSO_INVERTED (light-on-dark codes work too).
 */
object QrDecoder {

    private val HINTS: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.ALSO_INVERTED to true,
        DecodeHintType.CHARACTER_SET to "UTF-8",
    )

    fun decodeLuminance(source: LuminanceSource): String? {
        val reader = MultiFormatReader().apply { setHints(HINTS) }
        val binarizers = listOf(HybridBinarizer(source), GlobalHistogramBinarizer(source))
        for (binarizer in binarizers) {
            val text = try {
                reader.decodeWithState(BinaryBitmap(binarizer)).text
            } catch (_: NotFoundException) {
                null
            } catch (_: Exception) {
                null
            } finally {
                reader.reset()
            }
            if (!text.isNullOrBlank()) return text.trim()
        }
        return null
    }

    fun decodeYuvPlane(buffer: java.nio.ByteBuffer, width: Int, height: Int, rowStride: Int, pixelStride: Int): String? {
        if (width <= 0 || height <= 0) return null
        val expected = width * height
        val data = ByteArray(expected)
        buffer.rewind()
        if (pixelStride == 1 && rowStride == width) {
            buffer.get(data, 0, minOf(expected, buffer.remaining()))
        } else {
            val row = ByteArray(rowStride.coerceAtLeast(width))
            var offset = 0
            for (y in 0 until height) {
                val toRead = minOf(row.size, buffer.remaining())
                if (toRead <= 0) break
                buffer.get(row, 0, toRead)
                var x = 0
                while (x < width && x * pixelStride < toRead) {
                    data[offset + x] = row[x * pixelStride]
                    x++
                }
                offset += width
            }
        }
        return decodeLuminance(PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false))
    }

    fun decodePixels(pixels: IntArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return null
        return decodeLuminance(RGBLuminanceSource(width, height, pixels))
    }

    fun decodeBitmap(bitmap: Bitmap): String? {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return null
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        decodePixels(pixels, width, height)?.let { return it }

        val attempts = listOf(1200, 800, 512)
        for (side in attempts) {
            val scale = side.toFloat() / maxOf(width, height)
            if (scale >= 1f) continue
            val w = (width * scale).toInt().coerceAtLeast(1)
            val h = (height * scale).toInt().coerceAtLeast(1)
            val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
            val scaled = IntArray(w * h)
            small.getPixels(scaled, 0, w, 0, 0, w, h)
            decodePixels(scaled, w, h)?.let { return it }
        }
        return null
    }

    fun decodeImage(context: Context, uri: Uri): String? {
        val bitmap = loadBitmap(context, uri) ?: return null
        return try {
            decodeBitmap(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private fun loadBitmap(context: Context, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2

        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        }.getOrNull()
    }
}
