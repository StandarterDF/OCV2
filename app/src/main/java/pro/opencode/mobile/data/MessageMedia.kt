package pro.opencode.mobile.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Replaces inline base64 blobs in a raw message JSON with local file references
 * ([LocalMedia.PREFIX]) before the message is cached, fingerprinted or parsed.
 * Runs on a background thread (file writes) and is idempotent.
 */
object MessageMedia {
    fun sanitizeMessage(o: JSONObject) {
        sanitizeFileArray(o.optJSONArray("files"))
        val content = o.optJSONArray("content") ?: return
        for (i in 0 until content.length()) {
            val part = content.optJSONObject(i) ?: continue
            if (part.optString("type") != "tool") continue
            val state = part.optJSONObject("state") ?: continue
            sanitizeFileArray(state.optJSONArray("content"))
        }
    }

    private fun sanitizeFileArray(arr: JSONArray?) {
        if (arr == null) return
        for (i in 0 until arr.length()) {
            val entry = arr.optJSONObject(i) ?: continue
            sanitizeFileEntry(entry)
        }
    }

    private fun sanitizeFileEntry(entry: JSONObject) {
        val mime = entry.optString("mime").ifBlank { entry.optString("mediaType") }.ifBlank { null }
        for (key in listOf("uri", "url")) {
            val value = entry.optString(key)
            if (value.startsWith("data:", ignoreCase = true)) {
                LocalMedia.storeBase64(value, mime)?.let { entry.put(key, it) }
            }
        }
        val data = entry.optString("data")
        if (data.isNotEmpty() && !LocalMedia.isRef(data)) {
            val ref = when {
                data.startsWith("data:", ignoreCase = true) -> LocalMedia.storeBase64(data, mime)
                LocalMedia.looksLikeBase64Blob(data) -> LocalMedia.storeBase64(data, mime)
                else -> null
            }
            if (ref != null) entry.put("data", ref)
        }
    }
}
