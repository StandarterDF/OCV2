package pro.opencode.mobile.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

// ---------------------------------------------------------------------------
// Pure markdown block parser (unit-testable, no Android dependencies)
// ---------------------------------------------------------------------------

sealed interface MdBlock {
    data class Paragraph(val text: String) : MdBlock
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Code(val lang: String?, val code: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class ListBlock(val ordered: Boolean, val items: List<MdListItem>) : MdBlock
    data class Image(val alt: String, val url: String) : MdBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>, val aligns: List<String> = emptyList()) : MdBlock
    data class Math(val latex: String) : MdBlock
    data object Divider : MdBlock
}

/** Renderer for markdown images; provided by ChatScreen so it can load them through the server. */
val LocalMarkdownImage = staticCompositionLocalOf<(@Composable (String, String) -> Unit)?> { null }

data class MdListItem(
    val text: String,
    val depth: Int = 0,
    val number: Int? = null,
    val checked: Boolean? = null,
)

private val listRegex = Regex("^(\\s*)([-*+]|\\d+[.)])\\s+(.*)$")
private val headingRegex = Regex("^(#{1,6})\\s+(.*?)\\s*#*\\s*$")
private val dividerRegex = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")
private val taskRegex = Regex("^\\[([ xX])]\\s+(.*)$")
private val imageLineRegex = Regex("^!\\[([^\\]]*)]\\(\\s*([^)\\s]+)(?:\\s+\"[^\"]*\")?\\s*\\)\\s*$")
private val tableSepRegex = Regex("^\\s*\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)+\\|?\\s*$")

/** Splits a markdown table row on unescaped pipes, trimming outer pipes and cell padding. */
private fun splitTableRow(line: String): List<String> {
    var s = line.trim()
    if (s.startsWith("|")) s = s.substring(1)
    if (s.endsWith("|") && !s.endsWith("\\|")) s = s.substring(0, s.length - 1)
    val cells = ArrayList<String>()
    val sb = StringBuilder()
    var i = 0
    while (i < s.length) {
        val c = s[i]
        if (c == '\\' && i + 1 < s.length && s[i + 1] == '|') {
            sb.append('|'); i += 2; continue
        }
        if (c == '|') {
            cells.add(sb.toString().trim()); sb.clear(); i++; continue
        }
        sb.append(c); i++
    }
    cells.add(sb.toString().trim())
    return cells
}

private fun isTableStart(lines: List<String>, i: Int): Boolean {
    if (i + 1 >= lines.size) return false
    val head = lines[i]
    val sep = lines[i + 1]
    return head.contains('|') && sep.contains('-') && tableSepRegex.matches(sep)
}

/**
 * Incremental block parser for streaming text. Lines up to the last blank line outside
 * code/math blocks are parsed once and cached; only the unfinished tail is re-parsed on
 * each delta. Results match parseMarkdown() for the same text.
 */
data class StreamingMarkdownSnapshot(val blocks: List<MdBlock>, val tail: String)

class StreamingMarkdownParser {
    private var text = ""
    private var scannedPos = 0
    private var fence: String? = null
    private var mathCloser: String? = null
    private var stableBoundary = 0
    private val stableBlocks = ArrayList<MdBlock>()
    /** Immutable view of [stableBlocks] that changes identity only when a new stable block is added. */
    private var stableSnapshot: List<MdBlock> = emptyList()
    private var lastSnapshot: StreamingMarkdownSnapshot? = null
    private var lastResult: List<MdBlock>? = null

    /**
     * Lightweight streaming form: only complete blocks are parsed; the unfinished tail is
     * returned as plain text so per-delta UI updates do not re-run Markdown parsing on the
     * growing tail (and do not rebuild inline styles every frame).
     */
    fun parseStreaming(source: String): StreamingMarkdownSnapshot {
        if (source == text) lastSnapshot?.let { return it }
        // Cheap rejection first: a shorter source or a changed prefix resets the incremental state.
        if (source.length < text.length || !source.startsWith(text)) reset()
        text = source
        var pos = scannedPos
        while (true) {
            val nl = source.indexOf('\n', pos)
            if (nl < 0) break
            onLine(source.substring(pos, nl), nl + 1)
            pos = nl + 1
        }
        scannedPos = pos
        val tail = source.substring(stableBoundary)
        return StreamingMarkdownSnapshot(stableSnapshot, tail).also { lastSnapshot = it }
    }

    fun parse(source: String): List<MdBlock> {
        if (source == text) lastResult?.let { return it }
        val snap = parseStreaming(source)
        val result = if (snap.tail.isEmpty()) {
            snap.blocks
        } else {
            ArrayList<MdBlock>(snap.blocks.size + 4).apply {
                addAll(snap.blocks)
                addAll(parseMarkdown(snap.tail))
            }
        }
        lastResult = result
        return result
    }

    private fun reset() {
        scannedPos = 0
        fence = null
        mathCloser = null
        stableBoundary = 0
        stableBlocks.clear()
        stableSnapshot = emptyList()
        lastSnapshot = null
        lastResult = null
    }

    private fun onLine(line: String, afterNewline: Int) {
        val trimmed = line.trimStart()
        when {
            fence != null -> if (trimmed.startsWith(fence!!)) fence = null
            mathCloser != null -> if (line.contains(mathCloser!!)) mathCloser = null
            trimmed.startsWith("```") || trimmed.startsWith("~~~") -> {
                fence = trimmed.take(3)
            }
            trimmed.startsWith("$$") -> {
                if (!trimmed.removePrefix("$$").contains("$$")) mathCloser = "$$"
            }
            trimmed.startsWith("\\[") -> {
                if (!trimmed.removePrefix("\\[").contains("\\]")) mathCloser = "\\]"
            }
            line.isBlank() && afterNewline > stableBoundary -> {
                val parsed = parseMarkdown(text.substring(stableBoundary, afterNewline))
                if (parsed.isNotEmpty()) {
                    stableBlocks.addAll(parsed)
                    stableSnapshot = ArrayList(stableBlocks)
                }
                stableBoundary = afterNewline
            }
        }
    }
}

// Bounded in-memory caches: LazyColumn disposes off-screen rows, so without them every
// scroll back into a chat re-parses Markdown and rebuilds every inline AnnotatedString.
private const val MD_BLOCK_CACHE_MAX_CHARS = 1_200_000
private const val MD_BLOCK_CACHE_MAX_ENTRY = 300_000

private object MarkdownBlockCache {
    private data class Entry(val blocks: List<MdBlock>, val size: Int)
    private val map = LinkedHashMap<String, Entry>(32, 0.75f, true)
    private var total = 0

    @Synchronized
    fun get(source: String): List<MdBlock>? = map[source]?.blocks

    @Synchronized
    fun put(source: String, blocks: List<MdBlock>) {
        val size = source.length
        if (size > MD_BLOCK_CACHE_MAX_ENTRY) return
        map.remove(source)?.let { total -= it.size }
        map[source] = Entry(blocks, size)
        total += size
        val it = map.entries.iterator()
        while (total > MD_BLOCK_CACHE_MAX_CHARS && it.hasNext()) {
            val eldest = it.next()
            total -= eldest.value.size
            it.remove()
        }
    }
}

fun parseMarkdownCached(source: String): List<MdBlock> {
    if (source.length < 8) return parseMarkdown(source)
    MarkdownBlockCache.get(source)?.let { return it }
    val blocks = parseMarkdown(source)
    MarkdownBlockCache.put(source, blocks)
    return blocks
}

private data class InlineCacheKey(
    val text: String,
    val link: Long,
    val code: Long,
    val codeBg: Long,
    val accent: Long,
    val scope: String,
    val highlightImages: Boolean,
)

private val imageMarkerHighlightRegex = Regex("\\[Image (\\d+)]")

private object InlineMarkdownCache {
    private const val MAX_CHARS = 600_000
    private data class Entry(val annotated: AnnotatedString, val size: Int)
    private val map = LinkedHashMap<InlineCacheKey, Entry>(64, 0.75f, true)
    private var total = 0

    @Synchronized
    fun get(key: InlineCacheKey): AnnotatedString? = map[key]?.annotated

    @Synchronized
    fun put(key: InlineCacheKey, annotated: AnnotatedString) {
        val size = key.text.length
        if (size > MAX_CHARS / 3) return
        map.remove(key)?.let { total -= it.size }
        map[key] = Entry(annotated, size)
        total += size
        val it = map.entries.iterator()
        while (total > MAX_CHARS && it.hasNext()) {
            val eldest = it.next()
            total -= eldest.value.size
            it.remove()
        }
    }
}

private fun cachedInlineMarkdown(
    text: String,
    linkColor: Color,
    codeColor: Color,
    codeBg: Color,
    onLink: (String) -> Unit,
    scope: String,
    highlightImages: Boolean = false,
    accentColor: Color = DefaultAccent,
): AnnotatedString {
    if (text.isEmpty()) return AnnotatedString("")
    val key = InlineCacheKey(text, linkColor.value.toLong(), codeColor.value.toLong(), codeBg.value.toLong(), accentColor.value.toLong(), scope, highlightImages)
    InlineMarkdownCache.get(key)?.let { return it }
    val built = buildInlineMarkdown(text, linkColor, codeColor, codeBg, onLink)
    // Positions must come from the transformed text, not from the source: inline markdown
    // strips/replaces markers, so source offsets would not match the built string.
    val result = if (highlightImages && built.text.contains("[Image ")) {
        val builtText = built.text
        buildAnnotatedString {
            append(built)
            imageMarkerHighlightRegex.findAll(builtText).forEach { m ->
                addStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.SemiBold), m.range.first, m.range.last + 1)
            }
        }
    } else built
    InlineMarkdownCache.put(key, result)
    return result
}

fun parseMarkdown(source: String): List<MdBlock> {
    val text = if (source.indexOf('\r') < 0) source else source.replace("\r\n", "\n").replace('\r', '\n')
    val lines = text.split('\n')
    val blocks = ArrayList<MdBlock>()
    val paragraph = ArrayList<String>()
    var i = 0

    fun flushParagraph() {
        if (paragraph.isNotEmpty()) {
            blocks.add(MdBlock.Paragraph(paragraph.joinToString("\n").trim()))
            paragraph.clear()
        }
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trimStart()

        // Fenced code block
        if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
            flushParagraph()
            val fence = trimmed.take(3)
            val lang = trimmed.removePrefix(fence).trim().ifEmpty { null }
            val code = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trimStart().startsWith(fence)) {
                if (code.isNotEmpty()) code.append('\n')
                code.append(lines[i])
                i++
            }
            if (i < lines.size) i++ // skip closing fence
            blocks.add(MdBlock.Code(lang, code.toString()))
            continue
        }

        // Block formula: $$ ... $$ or \[ ... \]
        if (trimmed.startsWith("$$") || trimmed.startsWith("\\[")) {
            flushParagraph()
            val opener = if (trimmed.startsWith("$$")) "$$" else "\\["
            val closer = if (opener == "$$") "$$" else "\\]"
            val first = trimmed.removePrefix(opener)
            val sameLine = first.indexOf(closer)
            if (sameLine >= 0) {
                blocks.add(MdBlock.Math(first.substring(0, sameLine).trim()))
                i++
            } else {
                val sb = StringBuilder(first.trim())
                i++
                while (i < lines.size) {
                    val l = lines[i]
                    val end = l.indexOf(closer)
                    if (end >= 0) {
                        if (sb.isNotEmpty()) sb.append('\n')
                        sb.append(l.substring(0, end).trim())
                        i++
                        break
                    }
                    if (sb.isNotEmpty()) sb.append('\n')
                    sb.append(l)
                    i++
                }
                blocks.add(MdBlock.Math(sb.toString().trim()))
            }
            continue
        }

        if (line.isBlank()) {
            flushParagraph()
            i++
            continue
        }

        // Pipe table: header | separator | rows...
        if (isTableStart(lines, i)) {
            flushParagraph()
            val headers = splitTableRow(line)
            val sepCells = splitTableRow(lines[i + 1])
            val aligns = sepCells.map {
                val t = it.trim()
                when {
                    t.startsWith(":") && t.endsWith(":") -> "center"
                    t.endsWith(":") -> "right"
                    else -> "left"
                }
            }
            val rows = ArrayList<List<String>>()
            i += 2
            while (i < lines.size && lines[i].isNotBlank() && lines[i].contains('|') && !lines[i].trimStart().startsWith("```")) {
                val cells = splitTableRow(lines[i])
                rows.add(if (cells.size >= headers.size) cells.take(headers.size) else cells + List(headers.size - cells.size) { "" })
                i++
            }
            blocks.add(MdBlock.Table(headers, rows, aligns))
            continue
        }

        val heading = headingRegex.matchEntire(trimmed)
        if (heading != null) {
            flushParagraph()
            blocks.add(MdBlock.Heading(heading.groupValues[1].length, heading.groupValues[2]))
            i++
            continue
        }

        if (dividerRegex.matches(line)) {
            flushParagraph()
            blocks.add(MdBlock.Divider)
            i++
            continue
        }

        // Standalone image line: ![alt](url)
        val imageMatch = imageLineRegex.matchEntire(trimmed)
        if (imageMatch != null) {
            flushParagraph()
            blocks.add(MdBlock.Image(imageMatch.groupValues[1], imageMatch.groupValues[2]))
            i++
            continue
        }

        if (trimmed.startsWith(">")) {
            flushParagraph()
            val quoteLines = ArrayList<String>()
            while (i < lines.size && lines[i].trimStart().startsWith(">")) {
                quoteLines.add(lines[i].trimStart().removePrefix(">").removePrefix(" ").trimEnd())
                i++
            }
            blocks.add(MdBlock.Quote(quoteLines.joinToString("\n").trim()))
            continue
        }

        val listMatch = listRegex.matchEntire(line)
        if (listMatch != null) {
            flushParagraph()
            val ordered = listMatch.groupValues[2].first().isDigit()
            val items = ArrayList<MdListItem>()
            while (i < lines.size) {
                val m = listRegex.matchEntire(lines[i])
                if (m == null) {
                    // continuation line (indented) belongs to the previous item
                    if (lines[i].isNotBlank() && lines[i].firstOrNull()?.isWhitespace() == true && items.isNotEmpty()) {
                        val last = items.removeAt(items.lastIndex)
                        items.add(last.copy(text = last.text + "\n" + lines[i].trim()))
                        i++
                        continue
                    }
                    break
                }
                val marker = m.groupValues[2]
                val thisOrdered = marker.first().isDigit()
                if (thisOrdered != ordered) break
                val indent = m.groupValues[1].replace("\t", "  ").length
                var itemText = m.groupValues[3]
                var checked: Boolean? = null
                val task = taskRegex.matchEntire(itemText)
                if (task != null) {
                    checked = task.groupValues[1].lowercase() == "x"
                    itemText = task.groupValues[2]
                }
                val number = if (ordered) marker.dropLast(1).toIntOrNull() else null
                items.add(MdListItem(itemText, indent / 2, number, checked))
                i++
            }
            blocks.add(MdBlock.ListBlock(ordered, items))
            continue
        }

        paragraph.add(line.trimEnd())
        i++
    }
    flushParagraph()
    return blocks
}

// ---------------------------------------------------------------------------
// Inline markdown -> AnnotatedString
// ---------------------------------------------------------------------------

private val bareUrlRegex = Regex("https?://[^\\s<>()\\[\\]\"']+")

fun buildInlineMarkdown(
    text: String,
    linkColor: Color,
    codeColor: Color,
    codeBg: Color,
    onLink: (String) -> Unit,
): AnnotatedString = buildAnnotatedString {
    var i = 0
    val n = text.length
    while (i < n) {
        val c = text[i]
        // Inline formula: \( ... \) or $...$
        if (c == '\\' && i + 1 < n && text[i + 1] == '(') {
            val end = text.indexOf("\\)", i + 2)
            if (end > i + 2) {
                val latex = text.substring(i + 2, end)
                withStyle(SpanStyle(fontFamily = Mono, color = codeColor, fontSize = 0.94.em)) {
                    append(mathToUnicode(latex))
                }
                i = end + 2
                continue
            }
        }
        if (c == '$' && (i == 0 || text[i - 1] != '\\') && !(i + 1 < n && text[i + 1] == '$')) {
            val nl = text.indexOf('\n', i + 1)
            val limit = if (nl >= 0) nl else n
            var end = -1
            var j = i + 1
            while (j < limit) {
                if (text[j] == '$' && text[j - 1] != '\\') { end = j; break }
                j++
            }
            if (end > i + 1 && !text[i + 1].isWhitespace() && !text[end - 1].isWhitespace()) {
                val latex = text.substring(i + 1, end)
                val converted = mathToUnicode(latex)
                val looksLikeMath = latex.any { it == '\\' || it == '^' || it == '_' || it == '=' || it == '+' || it == '<' || it == '>' || it.isLetter() } &&
                    !latex.all { it.isDigit() || it == '.' || it == ',' }
                if (converted.isNotBlank() && looksLikeMath) {
                    withStyle(SpanStyle(fontFamily = Mono, color = codeColor, background = codeBg, fontSize = 0.94.em)) {
                        append(converted)
                    }
                    i = end + 1
                    continue
                }
            }
        }
        // Inline code
        if (c == '`') {
            val end = text.indexOf('`', i + 1)
            if (end > i) {
                withStyle(SpanStyle(fontFamily = Mono, color = codeColor, background = codeBg, fontSize = 0.92.em)) {
                    append(text.substring(i + 1, end))
                }
                i = end + 1
                continue
            }
        }
        // Inline image ![alt](url) -> a link chip, full image lines are parsed as MdBlock.Image
        if (c == '!' && i + 1 < n && text[i + 1] == '[') {
            val closeAlt = text.indexOf(']', i + 2)
            if (closeAlt > i && closeAlt + 1 < n && text[closeAlt + 1] == '(') {
                val closeUrl = text.indexOf(')', closeAlt + 2)
                if (closeUrl > closeAlt) {
                    val alt = text.substring(i + 2, closeAlt)
                    val url = text.substring(closeAlt + 2, closeUrl).trim()
                    if (url.isNotEmpty()) {
                        val link = LinkAnnotation.Clickable(
                            tag = url,
                            styles = TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
                            linkInteractionListener = { onLink(url) },
                        )
                        withLink(link) { append(if (alt.isBlank()) "[изображение]" else "[фото: $alt]") }
                        i = closeUrl + 1
                        continue
                    }
                }
            }
        }
        // Link [label](url)
        if (c == '[') {
            val closeLabel = text.indexOf(']', i + 1)
            if (closeLabel > i && closeLabel + 1 < n && text[closeLabel + 1] == '(') {
                val closeUrl = text.indexOf(')', closeLabel + 2)
                if (closeUrl > closeLabel) {
                    val label = text.substring(i + 1, closeLabel)
                    val url = text.substring(closeLabel + 2, closeUrl).trim()
                    if (url.isNotEmpty()) {
                        val link = LinkAnnotation.Clickable(
                            tag = url,
                            styles = TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
                            linkInteractionListener = { onLink(url) },
                        )
                        withLink(link) { append(label.ifEmpty { url }) }
                        i = closeUrl + 1
                        continue
                    }
                }
            }
        }
        // Bold ** or __
        if ((c == '*' || c == '_') && i + 1 < n && text[i + 1] == c) {
            val marker = "$c$c"
            val end = text.indexOf(marker, i + 2)
            if (end > i + 1) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(parseNestedInline(text.substring(i + 2, end), linkColor, codeColor, codeBg, onLink))
                }
                i = end + 2
                continue
            }
        }
        // Strikethrough ~~
        if (c == '~' && i + 1 < n && text[i + 1] == '~') {
            val end = text.indexOf("~~", i + 2)
            if (end > i + 1) {
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                    append(text.substring(i + 2, end))
                }
                i = end + 2
                continue
            }
        }
        // Italic * or _ (not inside a word for _)
        if ((c == '*' || c == '_') && (c == '*' || i == 0 || !text[i - 1].isLetterOrDigit())) {
            val end = text.indexOf(c, i + 1)
            if (end > i + 1 && text.getOrNull(end + 1) != c) {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(parseNestedInline(text.substring(i + 1, end), linkColor, codeColor, codeBg, onLink))
                }
                i = end + 1
                continue
            }
        }
        // Bare URL
        if ((c == 'h') && (text.startsWith("http://", i) || text.startsWith("https://", i))) {
            val m = bareUrlRegex.matchAt(text, i)
            if (m != null) {
                val url = m.value.trimEnd('.', ',', ';', ':', '!', '?')
                val link = LinkAnnotation.Clickable(
                    tag = url,
                    styles = TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
                    linkInteractionListener = { onLink(url) },
                )
                withLink(link) { append(url) }
                i += url.length
                continue
            }
        }
        append(c)
        i++
    }
}

private fun parseNestedInline(
    text: String,
    linkColor: Color,
    codeColor: Color,
    codeBg: Color,
    onLink: (String) -> Unit,
): AnnotatedString = buildInlineMarkdown(text, linkColor, codeColor, codeBg, onLink)

// ---------------------------------------------------------------------------
// Composables
// ---------------------------------------------------------------------------

@Composable
private fun InlineMarkdownText(
    annotated: AnnotatedString,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    cached: Boolean,
) {
    if (cached && !annotated.hasLinkAnnotations(0, annotated.length)) {
        CachedAnnotatedText(annotated, style, color, modifier)
    } else {
        Text(text = annotated, style = style, color = color, modifier = modifier)
    }
}

@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    onLink: (String) -> Unit = {},
    color: Color = MaterialTheme.colorScheme.onSurface,
    selectable: Boolean = true,
    streaming: Boolean = false,
    cacheScope: String = "chat",
    highlightImages: Boolean = false,
) {
    // While streaming, only the completed blocks are parsed as Markdown; the growing tail stays
    // plain text (no inline parsing/layout each delta). Full parsing happens once the stream ends.
    val streamingParser = remember { StreamingMarkdownParser() }
    val snapshot = if (streaming) remember(text) { streamingParser.parseStreaming(text) } else null
    val blocks = if (streaming) snapshot?.blocks.orEmpty() else remember(text) { parseMarkdownCached(text) }
    val linkColor = MaterialTheme.colorScheme.primary
    val codeColor = MaterialTheme.colorScheme.onSurface
    // Semi-transparent so the system selection highlight stays visible over inline code.
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f)
    val bodyStyle = MaterialTheme.typography.bodyLarge.copy(color = color, lineHeight = 24.sp)
    val useCachedText = !selectable && !streaming

    val content: @Composable () -> Unit = {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Paragraph -> {
                    val annotated = cachedInlineMarkdown(block.text, linkColor, codeColor, codeBg, onLink, cacheScope, highlightImages, AccentAmber)
                    InlineMarkdownText(annotated, bodyStyle, color, cached = useCachedText)
                }
                is MdBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }.copy(color = color)
                    val annotated = cachedInlineMarkdown(block.text, linkColor, codeColor, codeBg, onLink, cacheScope, highlightImages, AccentAmber)
                    InlineMarkdownText(annotated, style, color, cached = useCachedText)
                }
                is MdBlock.Code -> CodeBlock(block.lang, block.code)
                is MdBlock.Quote -> {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(20.dp)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), RoundedCornerShape(2.dp))
                        )
                        Spacer(Modifier.width(10.dp))
                        val annotated = cachedInlineMarkdown(block.text, linkColor, codeColor, codeBg, onLink, cacheScope, highlightImages, AccentAmber)
                        val quoteColor = MaterialTheme.colorScheme.onSurfaceVariant
                        InlineMarkdownText(
                            annotated,
                            bodyStyle.copy(color = quoteColor),
                            quoteColor,
                            cached = useCachedText,
                        )
                    }
                }
                is MdBlock.ListBlock -> {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        block.items.forEach { item ->
                            Row(
                                modifier = Modifier.padding(start = (item.depth * 14).dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                when {
                                    item.checked != null -> Text(
                                        text = if (item.checked) "☑" else "☐",
                                        style = bodyStyle,
                                        color = if (item.checked) AccentGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    block.ordered -> Text(
                                        text = "${item.number ?: 1}.",
                                        style = bodyStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    else -> Text(
                                        text = if (item.depth == 0) "•" else "◦",
                                        style = bodyStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                val annotated = cachedInlineMarkdown(item.text, linkColor, codeColor, codeBg, onLink, cacheScope, highlightImages, AccentAmber)
                                InlineMarkdownText(
                                    annotated,
                                    bodyStyle,
                                    color,
                                    modifier = Modifier.weight(1f),
                                    cached = useCachedText,
                                )
                            }
                        }
                    }
                }
                is MdBlock.Image -> {
                    val renderer = LocalMarkdownImage.current
                    if (renderer != null) {
                        renderer(block.alt, block.url)
                    } else {
                        val annotated = cachedInlineMarkdown(
                            if (block.alt.isBlank()) block.url else block.alt,
                            linkColor, codeColor, codeBg, onLink, cacheScope, highlightImages, AccentAmber,
                        )
                        InlineMarkdownText(annotated, bodyStyle, color, cached = useCachedText)
                    }
                }
                is MdBlock.Table -> MarkdownTable(block, linkColor, codeColor, codeBg, bodyStyle, onLink, cacheScope, useCachedText, highlightImages)
                is MdBlock.Math -> MathBlock(block.latex, color)
                MdBlock.Divider -> HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        val tail = snapshot?.tail.orEmpty()
        if (streaming && tail.isNotBlank()) {
            Text(text = tail, style = bodyStyle)
        }
    }
    }
    if (selectable && !streaming) {
        SelectionContainer { content() }
    } else {
        content()
    }
}

@Composable
private fun MarkdownTable(
    block: MdBlock.Table,
    linkColor: Color,
    codeColor: Color,
    codeBg: Color,
    bodyStyle: TextStyle,
    onLink: (String) -> Unit,
    cacheScope: String,
    cached: Boolean,
    highlightImages: Boolean = false,
) {
    val cols = block.headers.size
    if (cols == 0) return
    val widths = remember(block) {
        List(cols) { idx ->
            val maxLen = maxOf(
                block.headers.getOrNull(idx)?.length ?: 0,
                block.rows.maxOfOrNull { it.getOrNull(idx)?.length ?: 0 } ?: 0,
            )
            val w = (maxLen * 7 + 22).coerceIn(76, 250)
            w.dp
        }
    }
    val totalWidth = widths.fold(0.dp) { acc, w -> acc + w }
    val cellStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface, lineHeight = 17.sp)
    @Composable
    fun cell(text: String, idx: Int, header: Boolean) {
        val annotated = cachedInlineMarkdown(text, linkColor, codeColor, codeBg, onLink, cacheScope, highlightImages, AccentAmber)
        val align = when (block.aligns.getOrNull(idx)) {
            "center" -> androidx.compose.ui.text.style.TextAlign.Center
            "right" -> androidx.compose.ui.text.style.TextAlign.End
            else -> androidx.compose.ui.text.style.TextAlign.Start
        }
        val style = (if (header) cellStyle.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) else cellStyle)
            .copy(textAlign = align)
        val modifier = Modifier.width(widths[idx]).padding(horizontal = 9.dp, vertical = 7.dp)
        if (cached && !annotated.hasLinkAnnotations(0, annotated.length)) {
            CachedAnnotatedText(annotated, style, style.color, modifier)
        } else {
            Text(
                text = annotated,
                style = style,
                textAlign = align,
                modifier = modifier,
            )
        }
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Row(modifier = Modifier.width(totalWidth).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                block.headers.forEachIndexed { idx, h -> cell(h, idx, true) }
            }
            block.rows.forEach { row ->
                HorizontalDivider(modifier = Modifier.width(totalWidth), color = MaterialTheme.colorScheme.outlineVariant)
                Row(modifier = Modifier.width(totalWidth)) {
                    row.forEachIndexed { idx, c -> cell(c, idx, false) }
                }
            }
        }
    }
}

@Composable
fun CodeBlock(lang: String?, code: String, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1400)
            copied = false
        }
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = lang?.lowercase() ?: "код",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = {
                    copyText(context, code)
                    copied = true
                }, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Done else Icons.Rounded.ContentCopy,
                        contentDescription = "Скопировать",
                        tint = if (copied) AccentGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            val baseColor = MaterialTheme.colorScheme.onSurface
            val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
            val accent = AccentAmber
            val codeStyle = TextStyle(
                fontFamily = Mono,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = baseColor,
            )
            val isDiff = remember(lang, code) {
                lang?.lowercase() in setOf("diff", "patch") ||
                    code.lineSequence().take(8).any { it.startsWith("@@") || it.startsWith("diff --git") }
            }
            val annotatedCode: AnnotatedString = remember(code, isDiff, baseColor, mutedColor, accent) {
                if (isDiff) {
                    buildAnnotatedString {
                        code.split('\n').forEachIndexed { idx, line ->
                            if (idx > 0) append('\n')
                            val color = when {
                                line.startsWith("+++") || line.startsWith("---") -> baseColor
                                line.startsWith("+") -> AccentGreen
                                line.startsWith("-") -> AccentRed
                                line.startsWith("@@") -> accent
                                line.startsWith("diff ") || line.startsWith("index ") -> mutedColor
                                else -> baseColor
                            }
                            withStyle(SpanStyle(color = color)) { append(line) }
                        }
                    }
                } else {
                    AnnotatedString(code)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = annotatedCode,
                    style = codeStyle,
                    softWrap = false,
                )
            }
        }
    }
}

fun copyText(context: Context, text: String, label: String = "Скопировано") {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("OpenCode", text))
    android.widget.Toast.makeText(context, label, android.widget.Toast.LENGTH_SHORT).show()
}
