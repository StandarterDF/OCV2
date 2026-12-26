package pro.opencode.mobile.data

/** Shared spreadsheet model produced by XLSX / ODS / CSV parsers and rendered as an HTML grid. */

data class SheetCell(
    val text: String = "",
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val color: String? = null,
    val background: String? = null,
    val fontSizePt: Float? = null,
    val align: DocAlign? = null,
    val valign: String? = null,
    val wrap: Boolean = false,
    val colSpan: Int = 1,
    val rowSpan: Int = 1,
    val borderTop: Boolean = false,
    val borderBottom: Boolean = false,
    val borderLeft: Boolean = false,
    val borderRight: Boolean = false,
    /** Placeholder hidden under a merged cell to the left/above. */
    val covered: Boolean = false,
    val link: String? = null,
)

data class SheetRow(val cells: List<SheetCell>, val heightPx: Float? = null)

data class SheetTab(
    val name: String,
    val rows: List<SheetRow>,
    val columnWidthsPx: List<Float?> = emptyList(),
    val frozenRows: Int = 0,
    val frozenCols: Int = 0,
    val defaultRowHeightPx: Float = 20f,
    /** Optional message shown above the grid (e.g. truncation notice). */
    val note: String? = null,
)

data class WorkbookDoc(val sheets: List<SheetTab>, val title: String? = null)

object SheetHtml {
    private const val MAX_ROWS_HTML = 2000
    private const val MAX_COLS_HTML = 120

    fun workbook(wb: WorkbookDoc, dark: Boolean): String {
        val sheets = wb.sheets.ifEmpty { listOf(SheetTab("Лист", emptyList())) }
        val bg = if (dark) "#101113" else "#efeae0"
        val pageBg = if (dark) "#16171a" else "#fbf8f1"
        val fg = if (dark) "#ecedef" else "#1d1e21"
        val muted = if (dark) "#9a9da5" else "#6c6f76"
        val border = if (dark) "#2a2c31" else "#d8d2c4"
        val gridLine = if (dark) "#25272c" else "#e2ddd1"
        val headBg = if (dark) "#1f2126" else "#ece6da"
        val accent = if (dark) "#ffb000" else "#9a5f00"

        val css = buildString {
            append("html,body{margin:0;padding:0;background:$bg;color:$fg;-webkit-text-size-adjust:100%;")
            append("font-family:-apple-system,'Segoe UI',Roboto,'Noto Sans',Arial,sans-serif;font-size:13px;}")
            append("body{padding:10px 8px 28px;}")
            append(".wb{max-width:100%;}")
            append(".tabr{position:absolute;opacity:0;pointer-events:none;}")
            append(".tabs{display:flex;gap:6px;overflow-x:auto;margin:0 0 8px;padding-bottom:2px;}")
            append(".tabs label{cursor:pointer;padding:5px 11px;border:1px solid $border;border-radius:4px;background:$pageBg;color:$muted;white-space:nowrap;font-size:12px;}")
            append(".sheets{background:$pageBg;border:1px solid $border;border-radius:6px;padding:10px;}")
            append(".sheet{display:none;}")
            append(".sheet h2{font-size:14px;margin:0 0 8px;color:$muted;font-weight:600;}")
            append(".note{color:$accent;font-size:12px;margin:0 0 8px;}")
            append(".sw{overflow:auto;max-width:100%;-webkit-overflow-scrolling:touch;}")
            append("table{border-collapse:collapse;table-layout:auto;font-size:13px;}")
            append("td,th{border:1px solid $gridLine;padding:3px 6px;vertical-align:bottom;white-space:pre-wrap;min-width:28px;}")
            append("td a{color:$accent;}")
            append("td.sticky,th.sticky{position:sticky;top:0;z-index:2;background:$headBg;}")
            append("th.rowh,td.rowh{background:$headBg;color:$muted;text-align:right;font-weight:400;position:sticky;left:0;z-index:1;min-width:34px;}")
            append("th.rowh.sticky{z-index:3;}")
            append(".empty{color:$muted;padding:14px;}")
            for (i in sheets.indices) {
                append("#tab$i:checked ~ .sheets .sheet$i{display:block;}")
                append("#tab$i:checked ~ .tabs label[for=tab$i]{border-color:$accent;color:$fg;background:$headBg;}")
            }
        }

        val body = buildString {
            append("<div class=\"wb\">")
            if (sheets.size > 1) {
                for (i in sheets.indices) {
                    append("<input class=\"tabr\" type=\"radio\" name=\"wb-tab\" id=\"tab$i\"").append(if (i == 0) " checked" else "").append(">")
                }
                append("<div class=\"tabs\">")
                for ((i, s) in sheets.withIndex()) {
                    append("<label for=\"tab$i\">").append(HtmlEscape.text(s.name.ifBlank { "Лист ${i + 1}" })).append("</label>")
                }
                append("</div>")
            }
            append("<div class=\"sheets\">")
            for ((i, sheet) in sheets.withIndex()) {
                append("<div class=\"sheet sheet").append(i).append("\" data-sheet=\"").append(HtmlEscape.text(sheet.name.ifBlank { "Лист ${i + 1}" })).append("\">")
                if (sheets.size > 1) append("<h2>").append(HtmlEscape.text(sheet.name.ifBlank { "Лист ${i + 1}" })).append("</h2>")
                sheet.note?.takeIf { it.isNotBlank() }?.let { append("<div class=\"note\">").append(HtmlEscape.text(it)).append("</div>") }
                append(renderSheet(sheet))
                append("</div>")
            }
            append("</div></div>")
        }
        return buildString {
            append("<!doctype html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
            append("<title>").append(HtmlEscape.text(wb.title.orEmpty())).append("</title><style>")
            append(css).append("</style></head><body>").append(body).append("</body></html>")
        }
    }

    private fun renderSheet(sheet: SheetTab): String {
        val rows = sheet.rows
        if (rows.isEmpty()) return "<div class=\"empty\">Лист пуст</div>"
        val colCount = maxOf(
            sheet.columnWidthsPx.size,
            rows.asSequence().take(MAX_ROWS_HTML).maxOfOrNull { r ->
                r.cells.sumOf { it.colSpan.coerceAtLeast(1) }
            } ?: 0,
        ).coerceAtMost(MAX_COLS_HTML)
        if (colCount == 0) return "<div class=\"empty\">Лист пуст</div>"
        val sb = StringBuilder()
        sb.append("<div class=\"sw\"><table>")
        if (sheet.columnWidthsPx.any { it != null && it > 0f }) {
            sb.append("<colgroup><col style=\"width:36px\">")
            for (c in 0 until colCount) {
                val w = sheet.columnWidthsPx.getOrNull(c)
                val width = if (w != null && w > 0f) w.coerceIn(24f, 520f) else 88f
                sb.append("<col style=\"width:").append(width.toInt()).append("px\">")
            }
            sb.append("</colgroup>")
        }
        val rowLimit = minOf(rows.size, MAX_ROWS_HTML)
        for (r in 0 until rowLimit) {
            val row = rows[r]
            val sticky = r < sheet.frozenRows
            val h = row.heightPx?.takeIf { it > 0f }?.let { " style=\"height:${it.toInt()}px\"" } ?: ""
            sb.append("<tr$h>")
            sb.append("<th class=\"rowh").append(if (sticky) " sticky" else "").append("\">").append(r + 1).append("</th>")
            var col = 0
            for (cell in row.cells) {
                if (col >= colCount) break
                val span = cell.colSpan.coerceAtLeast(1).coerceAtMost(colCount - col)
                if (cell.covered) {
                    // A covered slot might still be rendered as empty; merged cells already occupy it.
                    col += span
                    continue
                }
                val tag = if (r == 0) "th" else "td"
                sb.append('<').append(tag)
                if (span > 1) sb.append(" colspan=\"").append(span).append('"')
                if (cell.rowSpan > 1) sb.append(" rowspan=\"").append(cell.rowSpan.coerceAtMost(rowLimit - r)).append('"')
                val css = StringBuilder()
                if (cell.bold || r == 0) css.append("font-weight:700;")
                if (cell.italic) css.append("font-style:italic;")
                val deco = buildList {
                    if (cell.underline) add("underline")
                    if (cell.strike) add("line-through")
                }
                if (deco.isNotEmpty()) css.append("text-decoration:${deco.joinToString(" ")};")
                HtmlEscape.color(cell.color)?.let { css.append("color:$it;") }
                HtmlEscape.color(cell.background)?.let { css.append("background:$it;") }
                if (cell.fontSizePt != null && cell.fontSizePt > 0f) css.append("font-size:${(cell.fontSizePt * 96f / 72f).toInt()}px;")
                cell.align?.let {
                    val a = when (it) {
                        DocAlign.CENTER -> "center"
                        DocAlign.RIGHT -> "right"
                        DocAlign.JUSTIFY -> "justify"
                        else -> "left"
                    }
                    css.append("text-align:$a;")
                }
                cell.valign?.let {
                    when (it.lowercase()) {
                        "middle", "center" -> css.append("vertical-align:middle;")
                        "top" -> css.append("vertical-align:top;")
                        else -> {}
                    }
                }
                if (cell.wrap) css.append("white-space:pre-wrap;") else css.append("white-space:pre;")
                if (cell.borderTop) css.append("border-top:2px solid #888;")
                if (cell.borderBottom) css.append("border-bottom:2px solid #888;")
                if (cell.borderLeft) css.append("border-left:2px solid #888;")
                if (cell.borderRight) css.append("border-right:2px solid #888;")
                if (sticky) css.append("position:sticky;top:0;z-index:2;")
                if (css.isNotEmpty()) sb.append(" style=\"").append(css).append("\"")
                sb.append('>')
                val link = HtmlEscape.safeUrl(cell.link)
                val text = HtmlEscape.text(cell.text)
                if (link != null) sb.append("<a href=\"").append(HtmlEscape.attr(link)).append("\" target=\"_blank\" rel=\"noopener\">").append(text).append("</a>") else sb.append(text)
                sb.append("</").append(tag).append('>')
                col += span
            }
            sb.append("</tr>")
        }
        sb.append("</table></div>")
        return sb.toString()
    }
}
