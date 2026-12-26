package pro.opencode.mobile.data

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// Shared OpenDocument style model
// ---------------------------------------------------------------------------

private data class OdfPPr(
    val align: DocAlign? = null,
    val marginLeftPx: Float? = null,
    val marginRightPx: Float? = null,
    val textIndentPx: Float? = null,
    val marginTopPx: Float? = null,
    val marginBottomPx: Float? = null,
    val background: String? = null,
    val borderLeft: Boolean? = null,
    val breakBefore: Boolean? = null,
)

private fun mergeOdfPPr(parent: OdfPPr, child: OdfPPr) = OdfPPr(
    align = child.align ?: parent.align,
    marginLeftPx = child.marginLeftPx ?: parent.marginLeftPx,
    marginRightPx = child.marginRightPx ?: parent.marginRightPx,
    textIndentPx = child.textIndentPx ?: parent.textIndentPx,
    marginTopPx = child.marginTopPx ?: parent.marginTopPx,
    marginBottomPx = child.marginBottomPx ?: parent.marginBottomPx,
    background = child.background ?: parent.background,
    borderLeft = child.borderLeft ?: parent.borderLeft,
    breakBefore = child.breakBefore ?: parent.breakBefore,
)

private data class OdfTPr(
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val underline: Boolean? = null,
    val strike: Boolean? = null,
    val color: String? = null,
    val background: String? = null,
    val fontSizePt: Float? = null,
    val fontFamily: String? = null,
    val position: String? = null,
)

private fun mergeOdfTPr(parent: OdfTPr, child: OdfTPr) = OdfTPr(
    bold = child.bold ?: parent.bold,
    italic = child.italic ?: parent.italic,
    underline = child.underline ?: parent.underline,
    strike = child.strike ?: parent.strike,
    color = child.color ?: parent.color,
    background = child.background ?: parent.background,
    fontSizePt = child.fontSizePt ?: parent.fontSizePt,
    fontFamily = child.fontFamily ?: parent.fontFamily,
    position = child.position ?: parent.position,
)

private data class OdfCellPr(
    val background: String? = null,
    val valign: String? = null,
    val border: Boolean? = null,
    val wrap: Boolean? = null,
    val align: DocAlign? = null,
)

private fun mergeOdfCellPr(parent: OdfCellPr, child: OdfCellPr) = OdfCellPr(
    background = child.background ?: parent.background,
    valign = child.valign ?: parent.valign,
    border = child.border ?: parent.border,
    wrap = child.wrap ?: parent.wrap,
    align = child.align ?: parent.align,
)

private data class OdfStyle(
    val name: String,
    val family: String,
    val parent: String?,
    val pPr: OdfPPr? = null,
    val tPr: OdfTPr? = null,
    val cellPr: OdfCellPr? = null,
    val rowHeightPx: Float? = null,
    val colWidthPx: Float? = null,
)

private data class OdfListLevel(
    val bullet: Boolean = true,
    val numFormat: String? = null,
    val suffix: String? = null,
    val start: Int = 1,
    val bulletChar: String? = null,
    val marginLeftPx: Float? = null,
)

private data class OdfListStyle(val levels: Map<Int, OdfListLevel>)

private class OdfStyles {
    val styles = HashMap<String, OdfStyle>()
    val lists = HashMap<String, OdfListStyle>()
    var defaultP = OdfPPr()
    var defaultT = OdfTPr()
    var defaultCell = OdfCellPr()

    fun absorb(bytes: ByteArray?) {
        if (bytes == null) return
        val root = DocXml.parse(bytes)?.documentElement ?: return
        // Named and automatic styles live under office:styles / office:automatic-styles at any depth.
        for (containerName in listOf("styles", "automatic-styles")) {
            for (container in root.descendants(containerName)) {
                for (c in container.childElements()) {
                    when (c.localNameOrEmpty) {
                        "style" -> parseStyle(c)?.let { styles[it.name] = it }
                        "default-style" -> {
                            val fam = c.attr("family") ?: ""
                            c.firstChildNamed("paragraph-properties")?.let { defaultP = parseOdfPPr(it) }
                            c.firstChildNamed("text-properties")?.let { defaultT = parseOdfTPr(it) }
                            if (fam == "table-cell") c.firstChildNamed("table-cell-properties")?.let { defaultCell = parseOdfCellPr(it) }
                        }
                        "list-style" -> {
                            val name = c.attr("name") ?: continue
                            lists[name] = parseListStyle(c)
                        }
                    }
                }
            }
        }
    }

    private fun parseListStyle(el: Element): OdfListStyle {
        val levels = HashMap<Int, OdfListLevel>()
        for (c in el.childElements()) {
            val kind = c.localNameOrEmpty
            if (kind != "list-level-style-bullet" && kind != "list-level-style-number") continue
            val level = c.attr("level")?.toIntOrNull() ?: (levels.size + 1)
            val bullet = kind == "list-level-style-bullet"
            val marginLeft = c.firstChildNamed("list-level-properties")?.attr("margin-left")
            levels[level] = OdfListLevel(
                bullet = bullet,
                numFormat = c.attr("num-format"),
                suffix = c.attr("num-suffix"),
                start = c.attr("start-value")?.toIntOrNull() ?: 1,
                bulletChar = c.attr("bullet-char"),
                marginLeftPx = lengthPx(marginLeft),
            )
        }
        return OdfListStyle(levels)
    }

    private fun parseStyle(el: Element): OdfStyle? {
        val name = el.attr("name") ?: return null
        val family = el.attr("family") ?: "paragraph"
        val parent = el.attr("parent-style-name")
        val pPrEl = el.firstChildNamed("paragraph-properties")
        val tPrEl = el.firstChildNamed("text-properties")
        val cellEl = el.firstChildNamed("table-cell-properties")
        val rowEl = el.firstChildNamed("table-row-properties")
        val colEl = el.firstChildNamed("table-column-properties")
        val rowHeight = lengthPx(rowEl?.attr("row-height"))
        val colWidth = lengthPx(colEl?.attr("column-width"))
        return OdfStyle(
            name = name,
            family = family,
            parent = parent,
            pPr = pPrEl?.let { parseOdfPPr(it) },
            tPr = tPrEl?.let { parseOdfTPr(it) },
            cellPr = cellEl?.let { parseOdfCellPr(it) },
            rowHeightPx = rowHeight,
            colWidthPx = colWidth,
        )
    }

    private fun chain(name: String?): List<OdfStyle> {
        val out = ArrayList<OdfStyle>()
        val seen = HashSet<String>()
        var id = name
        while (id != null && seen.add(id)) {
            val s = styles[id] ?: break
            out.add(s)
            id = s.parent
        }
        out.reverse()
        return out
    }

    fun resolveP(name: String?): OdfPPr {
        var acc = defaultP
        for (s in chain(name)) s.pPr?.let { acc = mergeOdfPPr(acc, it) }
        return acc
    }

    fun resolveT(name: String?): OdfTPr {
        var acc = defaultT
        for (s in chain(name)) s.tPr?.let { acc = mergeOdfTPr(acc, it) }
        return acc
    }

    fun resolveCell(name: String?): OdfCellPr {
        var acc = defaultCell
        for (s in chain(name)) s.cellPr?.let { acc = mergeOdfCellPr(acc, it) }
        return acc
    }

    fun resolveRowHeight(name: String?): Float? {
        for (s in chain(name).asReversed()) s.rowHeightPx?.let { return it }
        return null
    }

    fun resolveColWidth(name: String?): Float? {
        for (s in chain(name).asReversed()) s.colWidthPx?.let { return it }
        return null
    }
}

private fun parseOdfPPr(el: Element): OdfPPr {
    val align = when (el.attr("text-align")?.lowercase()) {
        "center" -> DocAlign.CENTER
        "end", "right" -> DocAlign.RIGHT
        "justify" -> DocAlign.JUSTIFY
        "start", "left" -> DocAlign.LEFT
        else -> null
    }
    val borderLeft = el.attr("border-left")?.lowercase()?.let { it != "none" && it != "hidden" && it.isNotBlank() }
    val breakBefore = el.attr("break-before")?.lowercase()?.let { it == "page" || it == "always" }
    val bg = odfColor(el.attr("background-color"))
    return OdfPPr(
        align = align,
        marginLeftPx = lengthPx(el.attr("margin-left")),
        marginRightPx = lengthPx(el.attr("margin-right")),
        textIndentPx = lengthPx(el.attr("text-indent")),
        marginTopPx = lengthPx(el.attr("margin-top")),
        marginBottomPx = lengthPx(el.attr("margin-bottom")),
        background = bg,
        borderLeft = borderLeft,
        breakBefore = breakBefore,
    )
}

private fun parseOdfTPr(el: Element): OdfTPr {
    val weight = el.attr("font-weight")?.lowercase()
    val style = el.attr("font-style")?.lowercase()
    val underline = el.attr("text-underline-style")?.lowercase()?.let { it != "none" && it.isNotBlank() }
    val strike = el.attr("text-line-through-style")?.lowercase()?.let { it != "none" && it.isNotBlank() }
    val bg = odfColor(el.attr("background-color") ?: el.attr("text-background-color"))
    return OdfTPr(
        bold = when (weight) {
            "bold", "700", "800", "900" -> true
            "normal", "400" -> false
            else -> null
        },
        italic = when (style) {
            "italic", "oblique" -> true
            "normal" -> false
            else -> null
        },
        underline = underline,
        strike = strike,
        color = odfColor(el.attr("color")),
        background = bg,
        fontSizePt = lengthPt(el.attr("font-size")),
        fontFamily = el.attr("font-family") ?: el.attr("font-name"),
        position = el.attr("text-position"),
    )
}

private fun parseOdfCellPr(el: Element): OdfCellPr {
    val bg = odfColor(el.attr("background-color"))
    val border = el.attr("border")?.lowercase()?.let { it != "none" && it.isNotBlank() }
    val wrap = el.attr("wrap-option")?.lowercase()?.let { it == "wrap" }
    val align = when (el.attr("text-align")?.lowercase()) {
        "center" -> DocAlign.CENTER
        "end", "right" -> DocAlign.RIGHT
        "justify" -> DocAlign.JUSTIFY
        else -> null
    }
    return OdfCellPr(
        background = bg,
        valign = el.attr("vertical-align"),
        border = border,
        wrap = wrap,
        align = align,
    )
}

private fun odfColor(value: String?): String? {
    val v = value?.trim() ?: return null
    if (v.isEmpty() || v.equals("transparent", true)) return null
    if (Regex("^#[0-9a-fA-F]{6}$").matches(v)) return v.lowercase()
    if (Regex("^#[0-9a-fA-F]{3}$").matches(v)) return v.lowercase()
    return null
}

private fun lengthPx(value: String?): Float? {
    val s = value?.trim() ?: return null
    val m = Regex("^(-?[0-9]+(?:[.,][0-9]+)?)\\s*(cm|mm|in|pt|px|pc)?$").find(s) ?: return null
    val n = m.groupValues[1].replace(',', '.').toFloatOrNull() ?: return null
    return when (m.groupValues[2]) {
        "cm" -> n * 96f / 2.54f
        "mm" -> n * 96f / 25.4f
        "in" -> n * 96f
        "pt" -> n * 96f / 72f
        "pc" -> n * 16f
        else -> n
    }
}

private fun lengthPt(value: String?): Float? = lengthPx(value)?.let { it * 0.75f }

private fun odfToInline(t: OdfTPr, link: String?): InlineStyle {
    val fam = t.fontFamily
    val code = fam != null && Regex("(?i)(courier|consolas|mono|menlo|dejavu sans mono|liberation mono)").containsMatchIn(fam)
    val pos = t.position?.lowercase()
    return InlineStyle(
        bold = t.bold == true,
        italic = t.italic == true,
        underline = t.underline == true,
        strike = t.strike == true,
        superscript = pos != null && pos.startsWith("super"),
        subscript = pos != null && pos.startsWith("sub"),
        code = code,
        color = t.color,
        background = t.background,
        fontSizePt = t.fontSizePt,
        fontFamily = fam,
        link = link,
    )
}

private fun appendOdfText(runs: MutableList<DocRun>, text: String, style: InlineStyle) {
    if (text.isEmpty()) return
    val last = runs.lastOrNull()
    if (last != null && last.style == style) runs[runs.lastIndex] = last.copy(text = last.text + text)
    else runs.add(DocRun(text, style))
}

// ---------------------------------------------------------------------------
// ODT (.odt) — OpenDocument Text
// ---------------------------------------------------------------------------

object OdtParser {
    private class Ctx(
        val files: Map<String, ByteArray>,
        val styles: OdfStyles,
    ) {
        val footnotes = ArrayList<String>()
        private var pnCounters = HashMap<String, IntArray>()

        fun counterFor(listStyle: String): IntArray = pnCounters.getOrPut(listStyle) { IntArray(10) }
        fun resetTopList() {
            pnCounters = HashMap()
        }
    }

    fun parse(bytes: ByteArray): RichDocument {
        val files = DocZip.unzip(bytes)
        val contentBytes = files["content.xml"] ?: throw IllegalArgumentException("Файл не является документом ODT")
        val styles = OdfStyles()
        styles.absorb(files["styles.xml"])
        styles.absorb(contentBytes)
        val root = DocXml.parse(contentBytes)?.documentElement ?: throw IllegalArgumentException("Не удалось разобрать content.xml")
        val body = root.firstDescendant("text") ?: throw IllegalArgumentException("В документе нет текста")
        val ctx = Ctx(files, styles)
        val blocks = ArrayList<DocBlock>()
        parseBlocks(body, ctx, blocks)
        if (ctx.footnotes.isNotEmpty()) {
            blocks.add(DocBlock.Rule)
            for ((i, text) in ctx.footnotes.withIndex()) {
                blocks.add(
                    DocBlock.Paragraph(
                        runs = listOf(DocRun("${i + 1}. ", InlineStyle(bold = true)), DocRun(text)),
                        fontSizePt = 9.5f,
                    ),
                )
            }
        }
        val title = files["meta.xml"]?.let { meta ->
            DocXml.parse(meta)?.documentElement?.firstDescendant("title")?.textContentRaw()?.trim()
        }?.takeIf { it.isNotEmpty() }
        return RichDocument(title = title, blocks = blocks)
    }

    private fun parseBlocks(parent: Element, ctx: Ctx, out: MutableList<DocBlock>) {
        for (c in parent.childElements()) {
            when (c.localNameOrEmpty) {
                "p" -> parseParagraph(c, ctx, out, null, 0, 0f)
                "h" -> parseHeading(c, ctx, out)
                "list" -> parseList(c, ctx, out, 0)
                "table" -> parseTable(c, ctx, out)
                "section", "index-body", "table-of-content", "illustration-index", "alphabetical-index", "bibliography" ->
                    parseBlocks(c, ctx, out)
                "frame" -> parseFrame(c, ctx)?.let { out.add(it) }
            }
        }
    }

    private fun parseHeading(el: Element, ctx: Ctx, out: MutableList<DocBlock>) {
        val level = el.attr("outline-level")?.toIntOrNull()?.coerceIn(1, 6) ?: 1
        val styleName = el.attr("style-name")
        val pPr = ctx.styles.resolveP(styleName)
        val baseT = ctx.styles.resolveT(styleName)
        val runs = ArrayList<DocRun>()
        val images = ArrayList<DocBlock.Image>()
        collectInline(el, ctx, baseT, null, runs, images)
        if (runs.isNotEmpty()) out.add(DocBlock.Heading(level, runs, pPr.align ?: DocAlign.LEFT))
        out.addAll(images)
    }

    private fun parseParagraph(
        el: Element,
        ctx: Ctx,
        out: MutableList<DocBlock>,
        listMarker: String?,
        listLevel: Int,
        listIndentPx: Float,
    ) {
        val styleName = el.attr("style-name")
        val pPr = ctx.styles.resolveP(styleName)
        val baseT = ctx.styles.resolveT(styleName)
        val runs = ArrayList<DocRun>()
        val images = ArrayList<DocBlock.Image>()
        collectInline(el, ctx, baseT, null, runs, images)
        val marker = listMarker
        val isEmpty = runs.isEmpty() && marker == null && images.isEmpty()
        if (isEmpty && pPr.breakBefore != true) return
        if (pPr.breakBefore == true) out.add(DocBlock.PageBreak)
        val quote = (styleName?.contains("Quotation", true) == true) || pPr.borderLeft == true
        if (runs.isNotEmpty() || marker != null) {
            val indent = if (marker != null) maxOf(pPr.marginLeftPx ?: 0f, listIndentPx) else (pPr.marginLeftPx ?: 0f)
            out.add(
                DocBlock.Paragraph(
                    runs = runs,
                    align = pPr.align ?: DocAlign.LEFT,
                    indentLeftPx = indent.coerceAtLeast(0f),
                    indentRightPx = (pPr.marginRightPx ?: 0f).coerceAtLeast(0f),
                    indentFirstPx = if (marker != null) 0f else (pPr.textIndentPx ?: 0f),
                    marker = marker,
                    markerLevel = listLevel,
                    background = pPr.background,
                    quote = quote,
                    spaceBeforePx = pPr.marginTopPx?.takeIf { it > 0f },
                    spaceAfterPx = pPr.marginBottomPx?.takeIf { it > 0f },
                ),
            )
        }
        out.addAll(images)
    }

    private fun collectInline(
        parent: Node,
        ctx: Ctx,
        baseT: OdfTPr,
        link: String?,
        runs: MutableList<DocRun>,
        images: MutableList<DocBlock.Image>,
    ) {
        var node = parent.firstChild
        while (node != null) {
            when (node.nodeType) {
                Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> {
                    val text = node.nodeValue.orEmpty()
                    if (text.isNotEmpty()) appendOdfText(runs, text, odfToInline(baseT, link))
                }
                Node.ELEMENT_NODE -> {
                    val el = node as Element
                    when (el.localNameOrEmpty) {
                        "span" -> {
                            val t = mergeOdfTPr(baseT, ctx.styles.resolveT(el.attr("style-name")))
                            collectInline(el, ctx, t, link, runs, images)
                        }
                        "a" -> {
                            val href = el.attr("href")
                            collectInline(el, ctx, baseT, href ?: link, runs, images)
                        }
                        "s" -> {
                            val count = el.attr("c")?.toIntOrNull()?.coerceIn(1, 200) ?: 1
                            appendOdfText(runs, " ".repeat(count), odfToInline(baseT, link))
                        }
                        "tab" -> appendOdfText(runs, "\t", odfToInline(baseT, link))
                        "line-break" -> appendOdfText(runs, "\n", odfToInline(baseT, link))
                        "note" -> {
                            val noteBody = el.firstChildNamed("note-body")
                            val body = noteBody?.let { extractPlainText(it) }?.trim().orEmpty()
                            if (body.isNotEmpty()) {
                                ctx.footnotes.add(body)
                                val n = ctx.footnotes.size
                                runs.add(DocRun(n.toString(), odfToInline(baseT, link).copy(superscript = true)))
                            }
                        }
                        "frame" -> parseFrame(el, ctx)?.let { images.add(it) }
                        "annotation", "tracked-changes", "soft-page-break", "bookmark-start", "bookmark-end",
                        "bookmark", "change-start", "change-end", "sequence-decls", "note-citation" -> {}
                        "ruby-base" -> collectInline(el, ctx, baseT, link, runs, images)
                        else -> collectInline(el, ctx, baseT, link, runs, images)
                    }
                }
            }
            node = node.nextSibling
        }
    }

    private fun extractPlainText(el: Element): String {
        val sb = StringBuilder()
        fun walk(n: Node) {
            var c = n.firstChild
            while (c != null) {
                if (c.nodeType == Node.TEXT_NODE || c.nodeType == Node.CDATA_SECTION_NODE) sb.append(c.nodeValue.orEmpty())
                else if (c is Element) {
                    when (c.localNameOrEmpty) {
                        "s" -> sb.append(" ".repeat(c.attr("c")?.toIntOrNull()?.coerceIn(1, 50) ?: 1))
                        "tab" -> sb.append(' ')
                        "line-break" -> sb.append('\n')
                        else -> walk(c)
                    }
                }
                c = c.nextSibling
            }
        }
        walk(el)
        return sb.toString()
    }

    private fun parseFrame(frame: Element, ctx: Ctx): DocBlock.Image? {
        val img = frame.firstChildNamed("image") ?: return null
        val href = img.attr("href") ?: return null
        if (href.startsWith("http", true)) return null
        val path = normalizeZipPath(href.substringBefore('#'))
        val data = ctx.files[path] ?: return null
        val mime = mimeFromExtension(path)
        if (mime == "application/octet-stream") return null
        val w = lengthPx(frame.attr("width"))?.takeIf { it > 1f && it < 4000f }
        val h = lengthPx(frame.attr("height"))?.takeIf { it > 1f && it < 4000f }
        val alt = frame.firstChildNamed("title")?.textContentRaw() ?: ""
        return DocBlock.Image(data = data, mime = mime, widthPx = w, heightPx = h, alt = alt)
    }

    private fun parseList(list: Element, ctx: Ctx, out: MutableList<DocBlock>, depth: Int) {
        if (depth == 0) ctx.resetTopList()
        val styleName = list.attr("style-name")?.ifBlank { null } ?: "L1"
        val listStyle = ctx.styles.lists[styleName]
        val counters = ctx.counterFor(styleName)
        for (item in list.childElements()) {
            if (item.localNameOrEmpty != "list-item" && item.localNameOrEmpty != "list-header") continue
            val level = (depth + 1).coerceIn(1, 10)
            val def = listStyle?.levels?.get(level)
            val marker: String = if (def == null || !def.bullet) {
                val idx = level - 1
                val start = def?.start ?: 1
                if (counters[idx] < start - 1) counters[idx] = start - 1
                counters[idx]++
                for (k in idx + 1 until counters.size) counters[k] = 0
                val fmt = def?.numFormat ?: "1"
                val suffix = def?.suffix ?: "."
                formatOdfCounter(counters[idx], fmt) + suffix
            } else {
                def.bulletChar ?: if (depth % 2 == 0) "•" else "◦"
            }
            var firstParagraph = true
            val indent = def?.marginLeftPx ?: ((depth + 1) * 22f)
            for (child in item.childElements()) {
                when (child.localNameOrEmpty) {
                    "p" -> {
                        parseParagraph(child, ctx, out, if (firstParagraph) marker else null, depth, indent)
                        firstParagraph = false
                    }
                    "h" -> {
                        parseHeading(child, ctx, out)
                        firstParagraph = false
                    }
                    "list" -> parseList(child, ctx, out, depth + 1)
                    "section" -> parseBlocks(child, ctx, out)
                }
            }
        }
    }

    private fun formatOdfCounter(value: Int, fmt: String): String = when (fmt) {
        "a" -> alpha(value, false)
        "A" -> alpha(value, true)
        "i" -> roman(value).lowercase()
        "I" -> roman(value)
        "none" -> ""
        else -> value.toString()
    }

    private fun alpha(value: Int, upper: Boolean): String {
        if (value <= 0) return value.toString()
        var v = value
        val sb = StringBuilder()
        while (v > 0) {
            v--
            sb.insert(0, 'a' + v % 26)
            v /= 26
        }
        return if (upper) sb.toString().uppercase() else sb.toString()
    }

    private fun roman(value: Int): String {
        if (value <= 0 || value >= 4000) return value.toString()
        var v = value
        val pairs = listOf(
            1000 to "M", 900 to "CM", 500 to "D", 400 to "CD", 100 to "C", 90 to "XC",
            50 to "L", 40 to "XL", 10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I",
        )
        val sb = StringBuilder()
        for ((n, sym) in pairs) while (v >= n) { sb.append(sym); v -= n }
        return sb.toString()
    }

    private fun parseTable(table: Element, ctx: Ctx, out: MutableList<DocBlock>) {
        val widths = ArrayList<Float?>()
        for (c in table.childElements()) {
            if (c.localNameOrEmpty == "table-column") {
                val rep = c.attr("number-columns-repeated")?.toIntOrNull()?.coerceIn(1, 200) ?: 1
                val w = ctx.styles.resolveColWidth(c.attr("style-name"))
                repeat(rep) { widths.add(w) }
            } else if (c.localNameOrEmpty == "table-header-columns" || c.localNameOrEmpty == "table-columns") {
                for (col in c.childrenNamed("table-column")) {
                    val rep = col.attr("number-columns-repeated")?.toIntOrNull()?.coerceIn(1, 200) ?: 1
                    val w = ctx.styles.resolveColWidth(col.attr("style-name"))
                    repeat(rep) { widths.add(w) }
                }
            }
        }
        val rows = ArrayList<DocTableRow>()
        var headerRows = 0
        fun addRow(tr: Element, header: Boolean): Boolean {
            if (rows.size >= 4000) return false
            val rowHeight = ctx.styles.resolveRowHeight(tr.attr("style-name"))
            val cells = ArrayList<DocTableCell>()
            for (tc in tr.childElements()) {
                val tag = tc.localNameOrEmpty
                if (tag != "table-cell" && tag != "covered-table-cell") continue
                if (tag == "covered-table-cell") continue
                val cellStyle = ctx.styles.resolveCell(tc.attr("style-name"))
                val colSpan = tc.attr("number-columns-spanned")?.toIntOrNull()?.coerceIn(1, 50) ?: 1
                val rowSpan = tc.attr("number-rows-spanned")?.toIntOrNull()?.coerceIn(1, 500) ?: 1
                val blocks = ArrayList<DocBlock>()
                parseBlocks(tc, ctx, blocks)
                cells.add(
                    DocTableCell(
                        blocks = blocks,
                        colSpan = colSpan,
                        rowSpan = rowSpan,
                        background = cellStyle.background,
                        align = cellStyle.align,
                        valign = cellStyle.valign,
                        covered = false,
                    ),
                )
            }
            rows.add(DocTableRow(cells, header))
            return true
        }
        for (c in table.childElements()) {
            when (c.localNameOrEmpty) {
                "table-row" -> addRow(c, false)
                "table-header-rows" -> for (tr in c.childrenNamed("table-row")) if (addRow(tr, true)) headerRows++
                "table-row-group", "table-rows" -> for (tr in c.childrenNamed("table-row")) addRow(tr, false)
            }
        }
        if (rows.isEmpty()) return
        val trimmedWidths = widths.take(maxOf(1, rows.maxOfOrNull { row ->
            row.cells.filter { !it.covered }.sumOf { it.colSpan }
        } ?: widths.size))
        out.add(
            DocBlock.Table(
                rows = rows,
                columnWidths = trimmedWidths,
                headerRows = headerRows,
            ),
        )
    }
}

// ---------------------------------------------------------------------------
// ODS (.ods) — OpenDocument Spreadsheet
// ---------------------------------------------------------------------------

object OdsParser {
    private const val MAX_ROWS = 5000
    private const val MAX_COLS = 300

    fun parse(bytes: ByteArray): WorkbookDoc {
        val files = DocZip.unzip(bytes)
        val contentBytes = files["content.xml"] ?: throw IllegalArgumentException("Файл не является таблицей ODS")
        val styles = OdfStyles()
        styles.absorb(files["styles.xml"])
        styles.absorb(contentBytes)
        val root = DocXml.parse(contentBytes)?.documentElement ?: throw IllegalArgumentException("Не удалось разобрать content.xml")
        val spreadsheet = root.firstDescendant("spreadsheet") ?: throw IllegalArgumentException("В книге нет листов")
        val sheets = ArrayList<SheetTab>()
        for (table in spreadsheet.childrenNamed("table")) {
            val name = table.attr("name") ?: "Лист ${sheets.size + 1}"
            sheets.add(parseSheet(table, styles, name))
        }
        if (sheets.isEmpty()) throw IllegalArgumentException("В книге нет листов")
        val title = files["meta.xml"]?.let { meta ->
            DocXml.parse(meta)?.documentElement?.firstDescendant("title")?.textContentRaw()?.trim()
        }?.takeIf { it.isNotEmpty() }
        return WorkbookDoc(sheets, title)
    }

    private fun parseSheet(table: Element, styles: OdfStyles, name: String): SheetTab {
        val colWidths = ArrayList<Float?>()
        for (c in table.childElements()) {
            if (c.localNameOrEmpty == "table-column") {
                val rep = c.attr("number-columns-repeated")?.toIntOrNull()?.coerceIn(1, MAX_COLS) ?: 1
                val w = styles.resolveColWidth(c.attr("style-name"))
                repeat(rep) { if (colWidths.size < MAX_COLS) colWidths.add(w) }
            } else if (c.localNameOrEmpty == "table-header-columns" || c.localNameOrEmpty == "table-columns") {
                for (col in c.childrenNamed("table-column")) {
                    val rep = col.attr("number-columns-repeated")?.toIntOrNull()?.coerceIn(1, MAX_COLS) ?: 1
                    val w = styles.resolveColWidth(col.attr("style-name"))
                    repeat(rep) { if (colWidths.size < MAX_COLS) colWidths.add(w) }
                }
            }
        }
        val rows = ArrayList<SheetRow>()
        var truncated = false
        var maxCol = -1
        var pendingSpans: Map<Int, Int> = emptyMap() // column → remaining rows of a rowspan
        for (rowEl in allRows(table)) {
            if (rows.size >= MAX_ROWS) { truncated = true; break }
            val rowRepeat = rowEl.attr("number-rows-repeated")?.toIntOrNull()?.coerceIn(1, 50) ?: 1
            val rowStyle = rowEl.attr("style-name")
            val rowHeight = styles.resolveRowHeight(rowStyle)
            // Empty repeated rows are mostly spacer padding; keep at most a few.
            val cellsEls = rowEl.childrenNamed("table-cell") + rowEl.childrenNamed("covered-table-cell")
            val repeatCount = if (cellsEls.all { isBlankCell(it) }) minOf(rowRepeat, 3) else rowRepeat
            repeat(repeatCount) {
                if (rows.size >= MAX_ROWS) { truncated = true; return@repeat }
                val currentPending = pendingSpans
                val coveredCols = HashSet<Int>()
                for ((col0, remain) in currentPending) if (remain > 0) coveredCols.add(col0)
                val nextPending = HashMap<Int, Int>()
                for ((col0, remain) in currentPending) {
                    if (remain > 1) nextPending[col0] = remain - 1
                }
                val rowCellsMap = HashMap<Int, SheetCell>()
                var col = 0
                for (cellEl in rowEl.childElements()) {
                    val tag = cellEl.localNameOrEmpty
                    if (tag != "table-cell" && tag != "covered-table-cell") continue
                    val rep = cellEl.attr("number-columns-repeated")?.toIntOrNull()?.coerceIn(1, MAX_COLS + 1) ?: 1
                    if (tag == "covered-table-cell") {
                        // Covered by a merge; mark columns so no <td> is emitted for them.
                        for (k in 0 until rep) if (col + k < MAX_COLS) coveredCols.add(col + k)
                        col += rep
                        if (col > MAX_COLS) { truncated = true; break }
                        continue
                    }
                    val blank = isBlankCell(cellEl)
                    // Skip huge trailing repeats of empty cells.
                    val effectiveRep = if (blank) minOf(rep, MAX_COLS - col + 1).coerceAtLeast(0) else rep
                    var i = 0
                    while (i < effectiveRep) {
                        if (col >= MAX_COLS) { truncated = true; break }
                        if (coveredCols.contains(col)) { col++; i++; continue }
                        if (blank) {
                            col++
                            i++
                            continue
                        }
                        val cell = buildCell(cellEl, styles)
                        val colSpan = cellEl.attr("number-columns-spanned")?.toIntOrNull()?.coerceIn(1, 50) ?: 1
                        val rowSpan = cellEl.attr("number-rows-spanned")?.toIntOrNull()?.coerceIn(1, 500) ?: 1
                        rowCellsMap[col] = cell.copy(colSpan = colSpan, rowSpan = rowSpan)
                        if (rowSpan > 1) {
                            for (c in col until (col + colSpan).coerceAtMost(MAX_COLS)) nextPending[c] = rowSpan - 1
                        }
                        maxCol = maxOf(maxCol, col + colSpan - 1)
                        col += colSpan
                        i++
                    }
                    if (col >= MAX_COLS) { truncated = true; break }
                }
                pendingSpans = nextPending
                // Expand into rendered cells (blank gaps become <td>, covered slots are skipped).
                val cells = ArrayList<SheetCell>()
                var emitCol = 0
                val lastCol = rowCellsMap.keys.maxOrNull() ?: -1
                while (emitCol <= lastCol) {
                    val at = rowCellsMap[emitCol]
                    if (at != null) {
                        cells.add(at)
                        emitCol += at.colSpan.coerceAtLeast(1)
                    } else {
                        if (!coveredCols.contains(emitCol)) cells.add(SheetCell())
                        emitCol++
                    }
                }
                rows.add(SheetRow(cells, rowHeight))
            }
        }
        while (rows.isNotEmpty() && rows.last().cells.isEmpty()) rows.removeAt(rows.lastIndex)
        val widths = if (maxCol >= 0) List(maxCol + 1) { colWidths.getOrNull(it) } else emptyList()
        return SheetTab(
            name = name,
            rows = rows,
            columnWidthsPx = widths,
            note = if (truncated) "Показаны первые $MAX_ROWS строк / $MAX_COLS столбцов." else null,
        )
    }

    private fun allRows(table: Element): List<Element> {
        val out = ArrayList<Element>()
        for (c in table.childElements()) {
            when (c.localNameOrEmpty) {
                "table-row" -> out.add(c)
                "table-header-rows", "table-row-group", "table-rows" -> {
                    for (tr in c.childElements()) if (tr.localNameOrEmpty == "table-row") out.add(tr)
                }
            }
        }
        return out
    }

    private fun isBlankCell(cell: Element): Boolean {
        if (cell.localNameOrEmpty == "covered-table-cell") return false
        if (cell.attr("value-type") != null || cell.attr("date-value") != null || cell.attr("string-value") != null) return false
        return cell.firstChildNamed("p") == null && cell.firstChildNamed("list") == null
    }

    private fun buildCell(cell: Element, styles: OdfStyles): SheetCell {
        val cellStyle = styles.resolveCell(cell.attr("style-name"))
        val valueType = cell.attr("value-type")
        val numeric = when (valueType) {
            "float", "currency", "percentage" -> cell.attr("value")?.toDoubleOrNull()
            else -> null
        }
        val display: String
        val isNumeric: Boolean
        when (valueType) {
            "float", "currency", "percentage" -> {
                val num = numeric ?: 0.0
                var text = ExcelFmt.general(num)
                if (valueType == "currency") {
                    val sym = cell.attr("currency") ?: ""
                    if (sym.isNotBlank()) text = "$text $sym"
                } else if (valueType == "percentage") {
                    text = ExcelFmt.general(num * 100.0) + "%"
                }
                display = text
                isNumeric = true
            }
            "date" -> {
                display = formatOdfDate(cell.attr("date-value"))
                isNumeric = false
            }
            "time" -> {
                display = formatOdfTime(cell.attr("time-value"))
                isNumeric = false
            }
            "boolean" -> {
                display = if (cell.attr("boolean-value") == "true") "ИСТИНА" else "ЛОЖЬ"
                isNumeric = false
            }
            else -> {
                val p = cell.firstChildNamed("p")
                if (p != null) {
                    val (text, style) = paragraphTextAndStyle(p, styles)
                    val link = firstLink(p)
                    return SheetCell(
                        text = text,
                        bold = style.bold,
                        italic = style.italic,
                        underline = style.underline,
                        strike = style.strike,
                        color = style.color,
                        background = cellStyle.background ?: style.background,
                        fontSizePt = style.fontSizePt,
                        align = cellStyle.align,
                        valign = cellStyle.valign,
                        wrap = cellStyle.wrap ?: false,
                        link = link,
                    )
                }
                display = cell.attr("string-value").orEmpty()
                isNumeric = false
            }
        }
        return SheetCell(
            text = display,
            background = cellStyle.background,
            align = cellStyle.align ?: if (isNumeric) DocAlign.RIGHT else null,
            valign = cellStyle.valign,
            wrap = cellStyle.wrap ?: false,
        )
    }

    private fun paragraphTextAndStyle(p: Element, styles: OdfStyles): Pair<String, InlineStyle> {
        val pStyle = p.attr("style-name")
        val baseT = styles.resolveT(pStyle)
        val base = odfToInline(baseT, null)
        val sb = StringBuilder()
        var chosen: InlineStyle? = null
        fun walk(node: Node, t: OdfTPr, link: String?) {
            var c = node.firstChild
            while (c != null) {
                if (c.nodeType == Node.TEXT_NODE || c.nodeType == Node.CDATA_SECTION_NODE) {
                    val txt = c.nodeValue.orEmpty()
                    if (txt.isNotEmpty()) {
                        sb.append(txt)
                        if (chosen == null) chosen = odfToInline(t, link)
                    }
                } else if (c is Element) {
                    when (c.localNameOrEmpty) {
                        "span" -> walk(c, mergeOdfTPr(t, styles.resolveT(c.attr("style-name"))), link)
                        "a" -> walk(c, t, c.attr("href") ?: link)
                        "s" -> {
                            sb.append(" ".repeat(c.attr("c")?.toIntOrNull()?.coerceIn(1, 100) ?: 1))
                            if (chosen == null) chosen = odfToInline(t, link)
                        }
                        "tab" -> sb.append(' ')
                        "line-break" -> sb.append('\n')
                        "p" -> { if (sb.isNotEmpty()) sb.append('\n'); walk(c, t, link) }
                        else -> walk(c, t, link)
                    }
                }
                c = c.nextSibling
            }
        }
        walk(p, baseT, null)
        return sb.toString().trimEnd() to (chosen ?: base)
    }

    private fun firstLink(el: Element): String? {
        for (c in el.childElements()) {
            if (c.localNameOrEmpty == "a") {
                val href = c.attr("href")
                if (href != null) return href
            }
            firstLink(c)?.let { return it }
        }
        return null
    }

    private fun formatOdfDate(value: String?): String {
        if (value.isNullOrBlank()) return ""
        return runCatching {
            val dt = LocalDateTime.parse(value, DateTimeFormatter.ISO_DATE_TIME)
            if (dt.toLocalTime() == LocalTime.MIDNIGHT) dt.toLocalDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
            else dt.format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
        }.recoverCatching {
            LocalDate.parse(value.take(10)).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
        }.getOrDefault(value)
    }

    private fun formatOdfTime(value: String?): String {
        if (value.isNullOrBlank()) return ""
        val m = Regex("PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+(?:[.,]\\d+)?)S)?").find(value) ?: return value
        val h = m.groupValues[1].toIntOrNull() ?: 0
        val min = m.groupValues[2].toIntOrNull() ?: 0
        val sec = m.groupValues[3].replace(',', '.').toDoubleOrNull() ?: 0.0
        return if (sec == 0.0) "%02d:%02d".format(h, min) else "%02d:%02d:%02d".format(h, min, sec.roundToInt())
    }
}
