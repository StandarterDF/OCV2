package pro.opencode.mobile.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight

private val imageMarkerRegex = Regex("\\[Image (\\d+)]")

private data class MarkerCacheKey(val text: String, val color: Long)
private object MarkerCache {
    private const val MAX_CHARS = 300_000
    private data class Entry(val value: AnnotatedString, val size: Int)
    private val map = LinkedHashMap<MarkerCacheKey, Entry>(32, 0.75f, true)
    private var total = 0

    @Synchronized
    fun get(key: MarkerCacheKey): AnnotatedString? = map[key]?.value

    @Synchronized
    fun put(key: MarkerCacheKey, value: AnnotatedString) {
        val size = key.text.length
        if (size > MAX_CHARS / 2) return
        map.remove(key)?.let { total -= it.size }
        map[key] = Entry(value, size)
        total += size
        val it = map.entries.iterator()
        while (total > MAX_CHARS && it.hasNext()) {
            val eldest = it.next()
            total -= eldest.value.size
            it.remove()
        }
    }
}

/** Styled text with every `[Image N]` marker highlighted in the accent colour. */
fun highlightImageMarkers(text: String, markerColor: Color = DefaultAccent): AnnotatedString {
    if (text.isEmpty()) return AnnotatedString("")
    val key = MarkerCacheKey(text, markerColor.value.toLong())
    MarkerCache.get(key)?.let { return it }
    val built = buildAnnotatedString {
        append(text)
        imageMarkerRegex.findAll(text).forEach { m ->
            addStyle(SpanStyle(color = markerColor, fontWeight = FontWeight.SemiBold), m.range.first, m.range.last + 1)
        }
    }
    MarkerCache.put(key, built)
    return built
}

/** Emoji-free attachment marker inserted into the composer text for the N-th image in a message. */
fun imageMarker(number: Int): String = "[Image $number]"

/** Inserts `[Image N]` at [cursor] with word separation; returns the new text and cursor position. */
fun insertImageMarker(text: String, cursor: Int, number: Int): Pair<String, Int> {
    val pos = cursor.coerceIn(0, text.length)
    val before = text.substring(0, pos)
    val after = text.substring(pos)
    val token = imageMarker(number)
    val prefix = if (before.isNotEmpty() && !before.last().isWhitespace()) " " else ""
    val suffix = if (after.isNotEmpty() && !after.first().isWhitespace()) " " else ""
    val insert = prefix + token + suffix
    return (before + insert + after) to (pos + insert.length)
}

/** Removes `[Image N]` and renumbers later image markers in the same message down by one. */
fun removeImageMarker(text: String, number: Int): String {
    val token = imageMarker(number)
    var out = text
    val idx = out.indexOf(token)
    if (idx >= 0) {
        var start = idx
        var end = idx + token.length
        if (end < out.length && out[end] == ' ') {
            end++
        } else if (start > 0 && out[start - 1] == ' ') {
            start--
        }
        out = out.removeRange(start, end)
    }
    val renumbered = imageMarkerRegex.replace(out) { m ->
        val k = m.groupValues[1].toIntOrNull() ?: return@replace m.value
        if (k > number) imageMarker(k - 1) else m.value
    }
    return renumbered.replace(Regex(" {2,}"), " ")
}
