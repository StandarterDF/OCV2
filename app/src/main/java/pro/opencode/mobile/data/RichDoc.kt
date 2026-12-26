package pro.opencode.mobile.data

import java.util.Base64

/** Shared rich-document model produced by DOCX / ODT / RTF / PPTX parsers and rendered to HTML. */

enum class DocAlign { LEFT, CENTER, RIGHT, JUSTIFY }

data class InlineStyle(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val superscript: Boolean = false,
    val subscript: Boolean = false,
    val code: Boolean = false,
    val caps: Boolean = false,
    val color: String? = null,
    val background: String? = null,
    val fontSizePt: Float? = null,
    val fontFamily: String? = null,
    val link: String? = null,
)

data class DocRun(val text: String, val style: InlineStyle = InlineStyle())

sealed interface DocBlock {
    data class Heading(
        val level: Int,
        val runs: List<DocRun>,
        val align: DocAlign = DocAlign.LEFT,
        val anchor: String? = null,
    ) : DocBlock

    data class Paragraph(
        val runs: List<DocRun>,
        val align: DocAlign = DocAlign.LEFT,
        val indentLeftPx: Float = 0f,
        val indentRightPx: Float = 0f,
        val indentFirstPx: Float = 0f,
        /** List marker ("•", "1.", "a)", ...); null for a normal paragraph. */
        val marker: String? = null,
        val markerLevel: Int = 0,
        val background: String? = null,
        val quote: Boolean = false,
        val spaceBeforePx: Float? = null,
        val spaceAfterPx: Float? = null,
        val fontSizePt: Float? = null,
    ) : DocBlock

    data class Code(val text: String, val language: String? = null) : DocBlock

    data class Table(
        val rows: List<DocTableRow>,
        val columnWidths: List<Float?> = emptyList(),
        val headerRows: Int = 0,
        val align: DocAlign = DocAlign.LEFT,
    ) : DocBlock

    data class Image(
        val data: ByteArray,
        val mime: String = "image/png",
        val widthPx: Float? = null,
        val heightPx: Float? = null,
        val alt: String = "",
    ) : DocBlock

    data object Rule : DocBlock
    data object PageBreak : DocBlock
}

data class DocTableRow(val cells: List<DocTableCell>, val header: Boolean = false)

data class DocTableCell(
    val blocks: List<DocBlock>,
    val colSpan: Int = 1,
    val rowSpan: Int = 1,
    val background: String? = null,
    val align: DocAlign? = null,
    val valign: String? = null,
    /** True for a continuation placeholder covered by a rowspan/colspan; renderers skip it. */
    val covered: Boolean = false,
)

data class RichDocument(
    val title: String? = null,
    val blocks: List<DocBlock> = emptyList(),
    /** Page width in CSS px (A4 ≈ 794px), used to constrain the document column. */
    val pageWidthPx: Float? = null,
    val landscape: Boolean = false,
)

/** Lightweight deck model for PPTX: each slide is already HTML positioned by the parser. */
data class SlideDeck(
    val widthPx: Float,
    val heightPx: Float,
    val slides: List<String>,
    val title: String? = null,
)

/** Escaping and CSS helpers shared by all HTML generators. */
internal object HtmlEscape {
    fun text(s: String): String {
        if (s.none { it == '&' || it == '<' || it == '>' || it == '"' }) return s
        val sb = StringBuilder(s.length + 16)
        for (c in s) when (c) {
            '&' -> sb.append("&amp;")
            '<' -> sb.append("&lt;")
            '>' -> sb.append("&gt;")
            '"' -> sb.append("&quot;")
            else -> sb.append(c)
        }
        return sb.toString()
    }

    fun attr(s: String): String = text(s).replace("\n", "&#10;")

    /** Accepts only #rgb/#rrggbb colors and CSS-safe tokens; anything else is dropped. */
    fun color(value: String?): String? {
        val v = value?.trim().orEmpty()
        if (v.isEmpty()) return null
        if (v == "transparent" || v == "auto") return null
        return if (Regex("^#[0-9a-fA-F]{3}([0-9a-fA-F]{3})?$").matches(v)) v.lowercase() else null
    }

    fun safeUrl(value: String?): String? {
        val v = value?.trim().orEmpty()
        if (v.isEmpty()) return null
        val lower = v.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith("vbscript:") || lower.startsWith("data:text")) return null
        return v
    }
}

object DocHtml {
    private const val DARK_BG = "#101113"
    private const val DARK_PAGE = "#16171a"
    private const val DARK_FG = "#ecedef"
    private const val DARK_MUTED = "#9a9da5"
    private const val DARK_BORDER = "#2a2c31"
    private const val DARK_ACCENT = "#ffb000"
    private const val LIGHT_BG = "#efeae0"
    private const val LIGHT_PAGE = "#fbf8f1"
    private const val LIGHT_FG = "#1d1e21"
    private const val LIGHT_MUTED = "#6c6f76"
    private const val LIGHT_BORDER = "#d8d2c4"
    private const val LIGHT_ACCENT = "#9a5f00"

    private fun cssAlign(a: DocAlign): String = when (a) {
        DocAlign.LEFT -> "left"
        DocAlign.CENTER -> "center"
        DocAlign.RIGHT -> "right"
        DocAlign.JUSTIFY -> "justify"
    }

    private fun px(v: Float): String {
        val rounded = kotlin.math.round(v * 100f) / 100f
        return if (rounded == rounded.toLong().toFloat()) "${rounded.toLong()}px" else "${rounded}px"
    }

    /** Wraps generated body HTML into a complete themed page. */
    fun page(
        title: String?,
        bodyHtml: String,
        dark: Boolean,
        pageWidthPx: Float? = null,
        extraCss: String = "",
        viewportWidth: Int? = null,
    ): String {
        val bg = if (dark) DARK_BG else LIGHT_BG
        val pageBg = if (dark) DARK_PAGE else LIGHT_PAGE
        val fg = if (dark) DARK_FG else LIGHT_FG
        val muted = if (dark) DARK_MUTED else LIGHT_MUTED
        val border = if (dark) DARK_BORDER else LIGHT_BORDER
        val accent = if (dark) DARK_ACCENT else LIGHT_ACCENT
        val codeBg = if (dark) "#1f2126" else "#ece6da"
        val maxW = if (pageWidthPx != null && pageWidthPx > 0) "max-width:${px(pageWidthPx)};" else "max-width:860px;"
        val viewport = viewportWidth?.let { "<meta name=\"viewport\" content=\"width=$it\">" }
            ?: "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
        return buildString(bodyHtml.length + 2048) {
            append("<!doctype html><html><head><meta charset=\"utf-8\">")
            append(viewport)
            append("<title>").append(HtmlEscape.text(title.orEmpty())).append("</title><style>")
            append("*{box-sizing:border-box;}")
            append("html,body{margin:0;padding:0;background:$bg;color:$fg;")
            append("-webkit-text-size-adjust:100%;}")
            append("body{font-family:-apple-system,'Segoe UI',Roboto,'Noto Sans',Arial,sans-serif;font-size:15px;line-height:1.5;")
            append("padding:12px 8px 32px;}")
            append(".page{$maxW;margin:0 auto;background:$pageBg;border:1px solid $border;border-radius:6px;padding:22px 24px 32px;overflow-wrap:break-word;}")
            append("h1,h2,h3,h4,h5,h6{margin:1.1em 0 .45em;line-height:1.25;font-weight:700;}")
            append("h1{font-size:1.7em;}h2{font-size:1.4em;}h3{font-size:1.2em;}h4{font-size:1.05em;}h5,h6{font-size:1em;}")
            append("h1:first-child,h2:first-child,p:first-child{margin-top:0;}")
            append("p{margin:0 0 .7em;}.li{display:flex;gap:.45em;margin:.18em 0;}")
            append(".li .mk{flex:0 0 auto;color:$muted;min-width:1.4em;}")
            append(".li .tx{flex:1 1 auto;min-width:0;}")
            append(".quote{margin:.6em 0;padding:.15em 0 .15em .9em;border-left:3px solid $accent;color:$muted;}")
            append(".quote p{margin:.35em 0;}")
            append("a{color:$accent;text-decoration:underline;word-break:break-word;}")
            append("code,.code{font-family:'JetBrains Mono',Consolas,Menlo,monospace;font-size:.9em;background:$codeBg;border-radius:3px;padding:1px 4px;}")
            append("pre{font-family:'JetBrains Mono',Consolas,Menlo,monospace;font-size:.86em;background:$codeBg;border:1px solid $border;border-radius:5px;padding:10px 12px;overflow-x:auto;white-space:pre;}")
            append("img{max-width:100%;height:auto;vertical-align:middle;}")
            append("table{border-collapse:collapse;width:auto;max-width:100%;font-size:.93em;}")
            append(".tbl-wrap{overflow-x:auto;margin:.75em 0;max-width:100%;}")
            append("td,th{border:1px solid $border;padding:5px 8px;vertical-align:top;}")
            append("th{font-weight:700;background:$codeBg;}")
            append("td p,th p{margin:0 0 .3em;}td p:last-child,th p:last-child{margin-bottom:0;}")
            append("td .li,th .li{margin:.1em 0;}td img,th img{max-width:100%;}")
            append("hr{border:0;border-top:1px solid $border;margin:1em 0;}")
            append(".pb{page-break-after:always;height:0;border-top:1px dashed $border;margin:18px 0;}")
            append(".meta{color:$muted;font-size:.85em;margin:0 0 12px;}")
            append(extraCss)
            append("</style></head><body><div class=\"page\">")
            append(bodyHtml)
            append("</div></body></html>")
        }
    }

    fun document(doc: RichDocument, dark: Boolean): String {
        val body = buildString {
            if (!doc.title.isNullOrBlank()) append("<div class=\"meta\">").append(HtmlEscape.text(doc.title)).append("</div>")
            append(renderBlocks(doc.blocks))
        }
        return page(doc.title, body, dark, doc.pageWidthPx)
    }

    /** Renders a list of blocks (no page wrapper), used for document bodies and table cells. */
    fun renderBlocks(blocks: List<DocBlock>): String = buildString {
        for (b in blocks) append(renderBlock(b))
    }

    private fun renderBlock(block: DocBlock): String = when (block) {
        is DocBlock.Heading -> {
            val lvl = block.level.coerceIn(1, 6)
            val id = block.anchor?.let { " id=\"${HtmlEscape.attr(it)}\"" } ?: ""
            val align = if (block.align != DocAlign.LEFT) " style=\"text-align:${cssAlign(block.align)}\"" else ""
            "<h$lvl$id$align>${renderRuns(block.runs)}</h$lvl>"
        }
        is DocBlock.Paragraph -> renderParagraph(block)
        is DocBlock.Code -> "<pre>${HtmlEscape.text(block.text)}</pre>"
        is DocBlock.Table -> renderTable(block)
        is DocBlock.Image -> renderImage(block)
        DocBlock.Rule -> "<hr>"
        DocBlock.PageBreak -> "<div class=\"pb\"></div>"
    }

    private fun renderParagraph(p: DocBlock.Paragraph): String {
        val style = StringBuilder()
        if (p.align != DocAlign.LEFT) style.append("text-align:${cssAlign(p.align)};")
        if (p.indentLeftPx > 0f) style.append("margin-left:${px(p.indentLeftPx)};")
        if (p.indentRightPx > 0f) style.append("margin-right:${px(p.indentRightPx)};")
        if (p.indentFirstPx != 0f) style.append("text-indent:${px(p.indentFirstPx)};")
        HtmlEscape.color(p.background)?.let { style.append("background:$it;padding:2px 4px;") }
        p.spaceBeforePx?.let { if (it > 0f) style.append("margin-top:${px(it)};") }
        p.spaceAfterPx?.let { if (it > 0f) style.append("margin-bottom:${px(it)};") }
        p.fontSizePt?.let { if (it > 0f) style.append("font-size:${px(it * 96f / 72f)};") }
        if (p.marker != null) {
            val indent = p.indentLeftPx.coerceAtLeast(0f)
            val levelPad = if (indent > 0f) indent else p.markerLevel * 22f
            val extra = if (style.isNotEmpty()) " style=\"padding-left:${px(levelPad)};${if (p.align != DocAlign.LEFT) "text-align:${cssAlign(p.align)};" else ""}\"" else " style=\"padding-left:${px(levelPad)}\""
            val cls = if (p.quote) "li quote" else "li"
            return "<div class=\"$cls\"$extra><span class=\"mk\">${HtmlEscape.text(p.marker)}</span><span class=\"tx\">${renderRuns(p.runs)}</span></div>"
        }
        val inner = renderRuns(p.runs)
        val inlineCss = style.toString()
        if (p.quote) {
            val qstyle = if (inlineCss.isNotEmpty()) " style=\"$inlineCss\"" else ""
            return "<div class=\"quote\"$qstyle><p>$inner</p></div>"
        }
        return if (inlineCss.isNotEmpty()) "<p style=\"$inlineCss\">$inner</p>" else "<p>$inner</p>"
    }

    fun renderRuns(runs: List<DocRun>): String = buildString {
        for (r in runs) {
            if (r.text.isEmpty()) continue
            val s = r.style
            val css = StringBuilder()
            if (s.bold) css.append("font-weight:700;")
            if (s.italic) css.append("font-style:italic;")
            val deco = buildList {
                if (s.underline) add("underline")
                if (s.strike) add("line-through")
            }
            if (deco.isNotEmpty()) css.append("text-decoration:${deco.joinToString(" ")};")
            if (s.superscript) css.append("vertical-align:super;font-size:.75em;")
            if (s.subscript) css.append("vertical-align:sub;font-size:.75em;")
            if (s.caps) css.append("text-transform:uppercase;")
            HtmlEscape.color(s.color)?.let { css.append("color:$it;") }
            HtmlEscape.color(s.background)?.let { css.append("background:$it;padding:0 2px;") }
            s.fontSizePt?.let { if (it > 0f) css.append("font-size:${px(it * 96f / 72f)};") }
            if (s.code) css.append("font-family:'JetBrains Mono',Consolas,Menlo,monospace;font-size:.9em;background:rgba(128,128,128,.18);") else {
                s.fontFamily?.let { fam ->
                    val safe = fam.replace("\"", "").replace("'", "").replace(";", "").replace("<", "").replace(">", "")
                    if (safe.isNotBlank()) css.append("font-family:'$safe',sans-serif;")
                }
            }
            val text = HtmlEscape.text(r.text).replace("\n", "<br>").replace("\t", "&emsp;")
            val inner = if (css.isEmpty()) text else "<span style=\"$css\">$text</span>"
            val link = s.link
            val url = HtmlEscape.safeUrl(link)
            if (url != null && link != null && !link.startsWith("#")) {
                append("<a href=\"").append(HtmlEscape.attr(url)).append("\" target=\"_blank\" rel=\"noopener\">").append(inner).append("</a>")
            } else if (url != null) {
                append("<a href=\"").append(HtmlEscape.attr(url)).append("\">").append(inner).append("</a>")
            } else append(inner)
        }
    }

    private fun renderImage(img: DocBlock.Image): String {
        if (img.data.isEmpty()) return ""
        val b64 = Base64.getEncoder().encodeToString(img.data)
        val dimensions = buildString {
            img.widthPx?.let { if (it > 0f) append("width:${px(it)};") }
            img.heightPx?.let { if (it > 0f) append("height:${px(it)};") }
        }
        val style = if (dimensions.isNotEmpty()) " style=\"max-width:100%;height:auto;$dimensions\"" else " style=\"max-width:100%;height:auto;\""
        return "<div class=\"img\" style=\"margin:.6em 0;\"><img src=\"data:${HtmlEscape.attr(img.mime)};base64,$b64\" alt=\"${HtmlEscape.attr(img.alt)}\"$style></div>"
    }

    private fun renderTable(t: DocBlock.Table): String {
        val cols = maxOf(
            t.columnWidths.size,
            t.rows.maxOfOrNull { row -> row.cells.filter { !it.covered }.sumOf { it.colSpan } } ?: 0,
        )
        if (cols == 0) return ""
        val sb = StringBuilder()
        val totalWeight = t.columnWidths.filterNotNull().sum()
        val alignStyle = if (t.align == DocAlign.CENTER) "margin-left:auto;margin-right:auto;" else if (t.align == DocAlign.RIGHT) "margin-left:auto;" else ""
        sb.append("<div class=\"tbl-wrap\"><table style=\"$alignStyle\">")
        if (t.columnWidths.any { it != null && it > 0f }) {
            sb.append("<colgroup>")
            for (i in 0 until cols) {
                val w = t.columnWidths.getOrNull(i)
                if (w != null && w > 0f && totalWeight > 0f) {
                    val pct = (w / totalWeight * 100f).coerceIn(1f, 100f)
                    sb.append("<col style=\"width:").append(px(pct).replace("px", "%")).append("\">")
                } else sb.append("<col>")
            }
            sb.append("</colgroup>")
        }
        for ((rowIndex, row) in t.rows.withIndex()) {
            sb.append("<tr>")
            for (cell in row.cells) {
                if (cell.covered) continue
                val tag = if (row.header || rowIndex < t.headerRows) "th" else "td"
                sb.append('<').append(tag)
                if (cell.colSpan > 1) sb.append(" colspan=\"").append(cell.colSpan).append('"')
                if (cell.rowSpan > 1) sb.append(" rowspan=\"").append(cell.rowSpan).append('"')
                val css = StringBuilder()
                HtmlEscape.color(cell.background)?.let { css.append("background:$it;") }
                cell.align?.let { if (it != DocAlign.LEFT) css.append("text-align:${cssAlign(it)};") }
                cell.valign?.let {
                    val v = when (it.lowercase()) {
                        "middle", "center" -> "middle"
                        "bottom" -> "bottom"
                        else -> "top"
                    }
                    css.append("vertical-align:$v;")
                }
                if (css.isNotEmpty()) sb.append(" style=\"$css\"")
                sb.append('>')
                sb.append(renderBlocks(cell.blocks))
                sb.append("</").append(tag).append('>')
            }
            sb.append("</tr>")
        }
        sb.append("</table></div>")
        return sb.toString()
    }
}
