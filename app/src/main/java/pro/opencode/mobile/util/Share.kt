package pro.opencode.mobile.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/** Share a cached file through the system share sheet (URI via the app's FileProvider). */
fun shareCachedFile(context: Context, file: File, mime: String, title: String) {
    runCatching {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/**
 * Writes [bytes] into the app cache and opens it with the system handler for [mime]
 * (ACTION_VIEW chooser). Returns false when no activity can handle the type.
 */
fun openFileExternally(context: Context, bytes: ByteArray, fileName: String, mime: String): Boolean {
    return runCatching {
        val dir = File(context.cacheDir, "open").apply { mkdirs() }
        // Keep only the most recent files to avoid unbounded cache growth.
        val existing = dir.listFiles().orEmpty().sortedByDescending { it.lastModified() }
        existing.drop(4).forEach { runCatching { it.delete() } }
        val safeName = fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "file" }
        val file = File(dir, safeName)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val view = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(view, fileName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        true
    }.getOrDefault(false)
}
