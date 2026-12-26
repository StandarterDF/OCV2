package pro.opencode.mobile.data

import org.w3c.dom.Element
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * OOXML SpreadsheetML (.xlsx/.xlsm) parser: shared strings, styles (fonts, fills, borders,
 * alignment, number formats), dates, merged cells, column widths, row heights, freeze panes
 * and hyperlinks. Produces a [WorkbookDoc] for [SheetHtml].
 */
object XlsxParser {
    private const val MAX_ROWS = 5000
    private const val MAX_COLS = 300

    fun parse(bytes: ByteArray): WorkbookDoc {
        val files = DocZip.unzip(bytes)
        val workbookBytes = files["xl/workbook.xml"]
            ?: throw IllegalArgumentException("Файл не является книгой XLSX")
        val workbook = DocXml.parse(workbookBytes) ?: throw IllegalArgumentException("Не удалось разобрать workbook.xml")
        val shared = parseSharedStrings(files["xl/sharedStrings.xml"])
        val styles = parseStyles(files["xl/styles.xml"])
        val wbRels = parseRels(files["xl/_rels/workbook.xml.rels"])
        val date1904 = workbook.documentElement.firstChildNamed("workbookPr")?.attr("date1904")
            ?.let { it == "1" || it.equals("true", true) } == true
        val sheets = ArrayList<SheetTab>()
        for (sheetEl in workbook.documentElement.firstChildNamed("sheets")?.childrenNamed("sheet").orEmpty()) {
            val name = sheetEl.attr("name") ?: "Лист"
            val rid = sheetEl.attr("id") ?: continue
            val target = wbRels[rid] ?: continue
            val path = if (target.startsWith("/")) target.trimStart('/') else resolveZipPath("xl", target)
            val xmlBytes = files[path] ?: continue
            val sheetDom = DocXml.parse(xmlBytes) ?: continue
            val sheetDir = path.substringBeforeLast('/', "")
            val sheetRelsPath = "$sheetDir/_rels/${path.substringAfterLast('/')}.rels"
            val sheetRels = parseRels(files[sheetRelsPath])
            sheets.add(parseSheet(name, sheetDom.documentElement, shared, styles, sheetRels, date1904))
        }
        if (sheets.isEmpty()) throw IllegalArgumentException("В книге нет листов")
        val title = files["docProps/core.xml"]?.let {
            DocXml.parse(it)?.documentElement?.firstDescendant("title")?.textContentRaw()?.trim()
        }?.takeIf { it.isNotEmpty() }
        return WorkbookDoc(sheets, title)
    }

    // -----------------------------------------------------------------------
    // Shared strings
    // -----------------------------------------------------------------------

    private fun parseSharedStrings(bytes: ByteArray?): List<String> {
        if (bytes == null) return emptyList()
        val root = DocXml.parse(bytes)?.documentElement ?: return emptyList()
        val out = ArrayList<String>()
        for (si in root.childrenNamed("si")) {
            val sb = StringBuilder()
            for (c in si.childElements()) {
                when (c.localNameOrEmpty) {
                    "t" -> sb.append(c.textContentRaw())
                    "r" -> c.firstChildNamed("t")?.let { sb.append(it.textContentRaw()) }
                }
            }
            out.add(sb.toString())
        }
        return out
    }

    // -----------------------------------------------------------------------
    // Styles
    // -----------------------------------------------------------------------

    private data class Font(
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val strike: Boolean = false,
        val color: String? = null,
        val sizePt: Float? = null,
        val name: String? = null,
    )

    private data class Border(
        val top: Boolean = false,
        val bottom: Boolean = false,
        val left: Boolean = false,
        val right: Boolean = false,
    )

    private data class Xf(
        val numFmtId: Int = 0,
        val fontId: Int = 0,
        val fillId: Int = 0,
        val borderId: Int = 0,
        val horizontal: String? = null,
        val vertical: String? = null,
        val wrap: Boolean = false,
    )

    private class Styles(
        val fonts: List<Font>,
        val fills: List<String?>,
        val borders: List<Border>,
        val xfs: List<Xf>,
        val customNumFmts: Map<Int, String>,
    ) {
        fun xf(index: Int?): Xf = xfs.getOrNull(index ?: 0) ?: xfs.firstOrNull() ?: Xf()
        fun font(xf: Xf): Font = fonts.getOrNull(xf.fontId) ?: Font()
        fun fill(xf: Xf): String? = fills.getOrNull(xf.fillId)
        fun border(xf: Xf): Border = borders.getOrNull(xf.borderId) ?: Border()
    }

    private val THEME_COLORS = listOf(
        "#ffffff", "#000000", "#eeece1", "#1f497d", "#4f81bd", "#c0504d",
        "#9bbb59", "#8064a2", "#4bacc6", "#f79646", "#0000ff", "#800080",
    )

    private fun parseRgbColor(el: Element?): String? {
        if (el == null) return null
        val rgb = el.attr("rgb")
        if (rgb != null && rgb.length >= 6) {
            val hex = rgb.takeLast(6).lowercase()
            if (!Regex("^[0-9a-f]{6}$").matches(hex)) return null
            val tint = el.attr("tint")?.toDoubleOrNull()
            return applyTint("#$hex", tint)
        }
        val theme = el.attr("theme")?.toIntOrNull()
        if (theme != null) {
            if (theme == 0 || theme == 1) return null // auto background/foreground
            val base = THEME_COLORS.getOrNull(theme) ?: return null
            return applyTint(base, el.attr("tint")?.toDoubleOrNull())
        }
        val indexed = el.attr("indexed")?.toIntOrNull()
        if (indexed != null) {
            return when (indexed) {
                0, 1, 64, 65 -> null
                2 -> "#ff0000"; 3 -> "#00ff00"; 4 -> "#0000ff"; 5 -> "#ffff00"
                6 -> "#ff00ff"; 7 -> "#00ffff"; 8 -> "#000000"; 9 -> "#ffffff"
                else -> null
            }
        }
        return null
    }

    private fun applyTint(hex: String, tint: Double?): String {
        if (tint == null || abs(tint) < 1e-6) return hex
        val r = hex.substring(1, 3).toInt(16)
        val g = hex.substring(3, 5).toInt(16)
        val b = hex.substring(5, 7).toInt(16)
        fun adjust(c: Int): Int {
            val v = c / 255.0
            val out = if (tint < 0) v * (1.0 + tint) else v + (1.0 - v) * tint
            return (out * 255.0).roundToLong().coerceIn(0, 255).toInt()
        }
        return "#%02x%02x%02x".format(adjust(r), adjust(g), adjust(b))
    }

    private fun parseStyles(bytes: ByteArray?): Styles {
        if (bytes == null) return Styles(emptyList(), emptyList(), emptyList(), emptyList(), emptyMap())
        val root = DocXml.parse(bytes)?.documentElement ?: return Styles(emptyList(), emptyList(), emptyList(), emptyList(), emptyMap())
        val customFmts = HashMap<Int, String>()
        root.firstChildNamed("numFmts")?.childrenNamed("numFmt")?.forEach { nf ->
            val id = nf.attr("numFmtId")?.toIntOrNull() ?: return@forEach
            nf.attr("formatCode")?.let { customFmts[id] = it }
        }
        val fonts = ArrayList<Font>()
        root.firstChildNamed("fonts")?.childrenNamed("font")?.forEach { f ->
            var bold = false; var italic = false; var underline = false; var strike = false
            var color: String? = null; var size: Float? = null; var name: String? = null
            for (c in f.childElements()) when (c.localNameOrEmpty) {
                "b" -> bold = c.attr("val")?.lowercase() !in listOf("0", "false")
                "i" -> italic = c.attr("val")?.lowercase() !in listOf("0", "false")
                "u" -> underline = c.attr("val")?.lowercase() != "none"
                "strike" -> strike = c.attr("val")?.lowercase() !in listOf("0", "false")
                "color" -> color = parseRgbColor(c)
                "sz" -> size = c.attr("val")?.toFloatOrNull()
                "name" -> name = c.attr("val")
            }
            fonts.add(Font(bold, italic, underline, strike, color, size, name))
            if (fonts.size == 1) {
                // Row 0 in xlsx is the default font (usually Calibri 11); theme color=1 is auto.
            }
        }
        val fills = ArrayList<String?>()
        root.firstChildNamed("fills")?.childrenNamed("fill")?.forEach { fl ->
            val pf = fl.firstChildNamed("patternFill")
            val pattern = pf?.attr("patternType")?.lowercase()
            fills.add(
                if (pf != null && pattern != null && pattern != "none" && pattern != "gray125") {
                    parseRgbColor(pf.firstChildNamed("fgColor"))
                } else null,
            )
        }
        val borders = ArrayList<Border>()
        root.firstChildNamed("borders")?.childrenNamed("border")?.forEach { b ->
            fun side(name: String): Boolean {
                val el = b.firstChildNamed(name) ?: return false
                val style = el.attr("style")?.lowercase()
                return style != null && style != "none" && style != "hair"
            }
            borders.add(Border(top = side("top"), bottom = side("bottom"), left = side("left"), right = side("right")))
        }
        val xfs = ArrayList<Xf>()
        root.firstChildNamed("cellXfs")?.childrenNamed("xf")?.forEach { xf ->
            val al = xf.firstChildNamed("alignment")
            xfs.add(
                Xf(
                    numFmtId = xf.attr("numFmtId")?.toIntOrNull() ?: 0,
                    fontId = xf.attr("fontId")?.toIntOrNull() ?: 0,
                    fillId = xf.attr("fillId")?.toIntOrNull() ?: 0,
                    borderId = xf.attr("borderId")?.toIntOrNull() ?: 0,
                    horizontal = al?.attr("horizontal"),
                    vertical = al?.attr("vertical"),
                    wrap = al?.attr("wrapText")?.let { it == "1" || it.equals("true", true) } == true,
                ),
            )
        }
        return Styles(fonts, fills, borders, xfs, customFmts)
    }

    private fun parseRels(bytes: ByteArray?): Map<String, String> {
        if (bytes == null) return emptyMap()
        val root = DocXml.parse(bytes)?.documentElement ?: return emptyMap()
        val out = HashMap<String, String>()
        for (rel in root.childrenNamed("Relationship")) {
            val id = rel.attr("Id") ?: continue
            val target = rel.attr("Target") ?: continue
            if (rel.attr("TargetMode").equals("External", true)) out[id] = target else out[id] = target
        }
        return out
    }

    // -----------------------------------------------------------------------
    // Sheet parsing
    // -----------------------------------------------------------------------

    private fun parseSheet(
        name: String,
        root: Element,
        shared: List<String>,
        styles: Styles,
        rels: Map<String, String>,
        date1904: Boolean,
    ): SheetTab {
        var frozenRows = 0
        var frozenCols = 0
        val pane = root.firstDescendant("pane")
        if (pane != null && pane.attr("state")?.contains("frozen", true) == true) {
            frozenRows = pane.attr("ySplit")?.toDoubleOrNull()?.toInt() ?: 0
            frozenCols = pane.attr("xSplit")?.toDoubleOrNull()?.toInt() ?: 0
        }

        val colWidths = HashMap<Int, Float>()
        root.firstChildNamed("cols")?.childrenNamed("col")?.forEach { col ->
            val min = col.attr("min")?.toIntOrNull() ?: return@forEach
            val max = col.attr("max")?.toIntOrNull() ?: min
            val hidden = col.attr("hidden")?.let { it == "1" || it.equals("true", true) } == true
            val widthChars = col.attr("width")?.toFloatOrNull()
            val px = when {
                hidden -> 0f
                widthChars != null && widthChars > 0f -> widthChars * 7f + 5f
                else -> 0f
            }
            if (px > 0f) {
                val end = minOf(max, MAX_COLS, min + 2000)
                for (c in min..end) colWidths[c - 1] = px.coerceIn(24f, 520f)
            }
        }
        val defaultRowHeightPt = root.firstChildNamed("sheetFormatPr")?.attr("defaultRowHeight")?.toFloatOrNull() ?: 15f
        val defaultRowHeightPx = (defaultRowHeightPt * 96f / 72f).coerceIn(14f, 80f)

        // Merged cells: top-left (row,col) → span.
        val merges = HashMap<Pair<Int, Int>, Pair<Int, Int>>()
        val covered = HashSet<Pair<Int, Int>>()
        root.firstChildNamed("mergeCells")?.childrenNamed("mergeCell")?.forEach { m ->
            val ref = m.attr("ref") ?: return@forEach
            val rng = parseRange(ref) ?: return@forEach
            val (r1, c1, r2, c2) = rng
            if ((r2 - r1 + 1) * (c2 - c1 + 1) > 20_000) return@forEach
            merges[r1 to c1] = (r2 - r1 + 1) to (c2 - c1 + 1)
            for (r in r1..r2) for (c in c1..c2) if (r != r1 || c != c1) covered.add(r to c)
        }

        val hyperlinks = HashMap<Pair<Int, Int>, String>()
        root.firstChildNamed("hyperlinks")?.childrenNamed("hyperlink")?.forEach { h ->
            val ref = h.attr("ref") ?: return@forEach
            val rid = h.attr("id")
            val target = rid?.let { rels[it] } ?: h.attr("location")?.let { "#$it" } ?: return@forEach
            val pos = cellRef(ref.substringBefore(':')) ?: return@forEach
            hyperlinks[pos.first to pos.second] = target
        }

        val sheetRows = ArrayList<SheetRow>()
        var truncated = false
        val sheetData = root.firstChildNamed("sheetData")
        var maxRow = -1
        var maxCol = -1
        if (sheetData != null) {
            for (rowEl in sheetData.childrenNamed("row")) {
                val rowIndex = rowEl.attr("r")?.toIntOrNull()?.minus(1) ?: (sheetRows.size)
                if (rowIndex >= MAX_ROWS) { truncated = true; break }
                val ht = rowEl.attr("ht")?.toFloatOrNull()?.let { (it * 96f / 72f).coerceIn(10f, 600f) }
                val rowCellsMap = HashMap<Int, SheetCell>()
                var nextCol = 0
                for (cEl in rowEl.childrenNamed("c")) {
                    val ref = cEl.attr("r")
                    val pos = (if (ref != null) cellRef(ref) else null) ?: (rowIndex to nextCol)
                    val cIdx = pos.second
                    if (cIdx >= MAX_COLS) { truncated = true; continue }
                    nextCol = cIdx + 1
                    if (covered.contains(rowIndex to cIdx)) continue
                    val value = parseCellValue(cEl, shared, styles, date1904)
                    val xfIdx = cEl.attr("s")?.toIntOrNull()
                    val xf = styles.xf(xfIdx)
                    val font = styles.font(xf)
                    val bg = styles.fill(xf)
                    val border = styles.border(xf)
                    val span = merges[rowIndex to cIdx] ?: (1 to 1)
                    val rs = span.first
                    val cs = span.second
                    val link = hyperlinks[rowIndex to cIdx]
                    val align = when (xf.horizontal?.lowercase()) {
                        "center", "centercontinuous" -> DocAlign.CENTER
                        "right" -> DocAlign.RIGHT
                        "justify", "distributed" -> DocAlign.JUSTIFY
                        "left" -> DocAlign.LEFT
                        else -> if (value.second) DocAlign.RIGHT else null
                    }
                    val keepColor = if (bg != null) font.color else font.color?.takeIf { it != "#000000" && it != "#ffffff" }
                    rowCellsMap[cIdx] = SheetCell(
                        text = value.first,
                        bold = font.bold,
                        italic = font.italic,
                        underline = font.underline || link != null,
                        strike = font.strike,
                        color = keepColor,
                        background = bg,
                        fontSizePt = font.sizePt,
                        align = align,
                        valign = xf.vertical,
                        wrap = xf.wrap,
                        colSpan = cs,
                        rowSpan = rs,
                        borderTop = border.top,
                        borderBottom = border.bottom,
                        borderLeft = border.left,
                        borderRight = border.right,
                        link = link,
                    )
                    maxCol = maxOf(maxCol, cIdx + cs - 1)
                }
                // Expand into rendered cells: blank cells become real <td>, columns held by a
                // previous-row rowspan are omitted (HTML advances past them automatically).
                val cells = ArrayList<SheetCell>()
                var emitCol = 0
                val lastCol = rowCellsMap.keys.maxOrNull() ?: -1
                while (emitCol <= lastCol) {
                    val cellAt = rowCellsMap[emitCol]
                    if (cellAt != null) {
                        cells.add(cellAt)
                        emitCol += cellAt.colSpan.coerceAtLeast(1)
                    } else {
                        if (!covered.contains(rowIndex to emitCol)) cells.add(SheetCell())
                        emitCol++
                    }
                }
                maxRow = maxOf(maxRow, rowIndex)
                while (sheetRows.size < rowIndex) {
                    sheetRows.add(SheetRow(emptyList(), ht))
                }
                if (sheetRows.size == rowIndex) sheetRows.add(SheetRow(cells, ht))
            }
        }
        // Trim trailing empty rows/cols to keep the rendered grid compact.
        while (sheetRows.isNotEmpty() && sheetRows.last().cells.isEmpty()) sheetRows.removeAt(sheetRows.lastIndex)
        val renderedRows = ArrayList<SheetRow>(sheetRows.size)
        for (row in sheetRows) {
            val cells = row.cells.toMutableList()
            while (cells.isNotEmpty() && cells.last().let { it.text.isEmpty() && it.background == null && it.colSpan == 1 && !it.borderTop && !it.borderLeft }) {
                cells.removeAt(cells.lastIndex)
            }
            renderedRows.add(SheetRow(cells, row.heightPx))
        }
        val widths = List((maxCol + 1).coerceAtLeast(0)) { idx -> colWidths[idx] }
        return SheetTab(
            name = name,
            rows = renderedRows,
            columnWidthsPx = widths,
            frozenRows = frozenRows,
            frozenCols = frozenCols,
            defaultRowHeightPx = defaultRowHeightPx,
            note = if (truncated) "Показаны первые $MAX_ROWS строк / $MAX_COLS столбцов." else null,
        )
    }

    /** Returns (display text, isNumeric). */
    private fun parseCellValue(c: Element, shared: List<String>, styles: Styles, date1904: Boolean): Pair<String, Boolean> {
        val type = c.attr("t") ?: "n"
        val xfIdx = c.attr("s")?.toIntOrNull()
        val xf = styles.xf(xfIdx)
        val v = c.firstChildNamed("v")?.textContentRaw()
        return when (type) {
            "s" -> (shared.getOrNull(v?.trim()?.toIntOrNull() ?: -1) ?: "") to false
            "inlineStr" -> {
                val isEl = c.firstChildNamed("is")
                val sb = StringBuilder()
                isEl?.childElements()?.forEach { ch ->
                    when (ch.localNameOrEmpty) {
                        "t" -> sb.append(ch.textContentRaw())
                        "r" -> ch.firstChildNamed("t")?.let { sb.append(it.textContentRaw()) }
                    }
                }
                sb.toString() to false
            }
            "str" -> (v ?: "") to false
            "b" -> (if (v?.trim() == "1") "TRUE" else "FALSE") to false
            "e" -> (v ?: "#ОШИБКА") to false
            "d" -> (v ?: "") to false
            else -> {
                val num = v?.trim()?.toDoubleOrNull()
                if (num == null) "" to false else {
                    val code = resolveFormatCode(xf.numFmtId, styles.customNumFmts)
                    val text = if (ExcelFmt.isDate(code)) ExcelFmt.formatDate(num, code, date1904)
                    else ExcelFmt.formatNumber(num, code)
                    text to true
                }
            }
        }
    }

    private fun resolveFormatCode(id: Int, custom: Map<Int, String>): String =
        custom[id] ?: ExcelFmt.builtin(id)

    // -----------------------------------------------------------------------
    // Reference helpers
    // -----------------------------------------------------------------------

    private fun cellRef(ref: String): Pair<Int, Int>? {
        var i = 0
        var col = 0
        while (i < ref.length && ref[i].isLetter()) {
            col = col * 26 + (ref[i].uppercaseChar() - 'A' + 1)
            i++
        }
        val row = ref.substring(i).toIntOrNull() ?: return null
        if (col <= 0 || row <= 0) return null
        return (row - 1) to (col - 1)
    }

    private fun parseRange(ref: String): Quad? {
        val parts = ref.split(':')
        val a = cellRef(parts[0]) ?: return null
        val b = cellRef(parts.getOrElse(1) { parts[0] }) ?: return null
        return Quad(minOf(a.first, b.first), minOf(a.second, b.second), maxOf(a.first, b.first), maxOf(a.second, b.second))
    }

    private data class Quad(val r1: Int, val c1: Int, val r2: Int, val c2: Int)
}

/** Excel number-format engine: built-in formats, general numbers, custom patterns and dates. */
internal object ExcelFmt {
    private val BUILTIN = mapOf(
        0 to "General", 1 to "0", 2 to "0.00", 3 to "#,##0", 4 to "#,##0.00",
        5 to "#,##0_);(#,##0)", 6 to "#,##0_);[Red](#,##0)", 7 to "#,##0.00_);(#,##0.00)",
        8 to "#,##0.00_);[Red](#,##0.00)", 9 to "0%", 10 to "0.00%", 11 to "0.00E+00",
        12 to "# ?/?", 13 to "# ??/??", 14 to "m/d/yy", 15 to "d-mmm-yy", 16 to "d-mmm",
        17 to "mmm-yy", 18 to "h:mm AM/PM", 19 to "h:mm:ss AM/PM", 20 to "h:mm", 21 to "h:mm:ss",
        22 to "m/d/yy h:mm", 37 to "#,##0 ;(#,##0)", 38 to "#,##0 ;[Red](#,##0)",
        39 to "#,##0.00;(#,##0.00)", 40 to "#,##0.00;[Red](#,##0.00)",
        45 to "mm:ss", 46 to "[h]:mm:ss", 47 to "mmss.0", 48 to "##0.0E+0", 49 to "@",
    )

    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val WEEKDAYS_SHORT = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private val WEEKDAYS_LONG = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    fun builtin(id: Int): String = BUILTIN[id] ?: when (id) {
        in 27..36, in 50..58 -> "m/d/yy"
        else -> "General"
    }

    private fun stripLiterals(code: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < code.length) {
            val c = code[i]
            when {
                c == '"' -> {
                    val end = code.indexOf('"', i + 1)
                    i = if (end < 0) code.length else end + 1
                }
                c == '\\' -> i += 2
                c == '_' || c == '*' -> i += 2
                c == '[' -> {
                    val end = code.indexOf(']', i + 1)
                    val inner = if (end > i) code.substring(i + 1, end) else ""
                    val low = inner.lowercase()
                    if (low == "h" || low == "hh" || low == "m" || low == "mm" || low == "s" || low == "ss") {
                        sb.append(inner)
                    }
                    i = if (end < 0) code.length else end + 1
                }
                else -> {
                    sb.append(c)
                    i++
                }
            }
        }
        return sb.toString()
    }

    fun isDate(code: String): Boolean {
        if (code.equals("General", true)) return false
        val clean = stripLiterals(code).lowercase()
        if (clean.isEmpty()) return false
        // "@" and pure numeric/percent patterns are not dates.
        if (clean == "@") return false
        return clean.any { it == 'y' || it == 'd' || it == 'h' || it == 's' } ||
            (clean.count { it == 'm' } >= 1 && clean.contains('/'))
    }

    fun formatDate(value: Double, code: String, date1904: Boolean): String {
        val clean = stripLiterals(code)
        if (clean.equals("General", true)) return general(value)
        val days = floor(value).toLong()
        val frac = value - days
        var date: LocalDate
        var millis = Math.round(frac * 86_400_000.0)
        if (date1904) {
            date = LocalDate.of(1904, 1, 1).plusDays(days)
        } else {
            val base = LocalDate.of(1899, 12, 31)
            date = base.plusDays(if (days >= 60) days - 1 else days)
        }
        if (millis >= 86_400_000L) {
            date = date.plusDays(1)
            millis -= 86_400_000L
        }
        if (millis < 0) millis = 0
        val time = LocalTime.ofNanoOfDay(millis * 1_000_000L)
        return renderDateTokens(date, time, clean, millis)
    }

    private fun renderDateTokens(date: LocalDate, time: LocalTime, code: String, millis: Long): String {
        // Split into tokens: runs of letters vs literal characters.
        data class Tok(val kind: Int, val text: String) // 0 literal, 1 letters, 2 am/pm
        val tokens = ArrayList<Tok>()
        var i = 0
        while (i < code.length) {
            val c = code[i]
            when {
                c == '"' -> {
                    val end = code.indexOf('"', i + 1)
                    val lit = if (end < 0) code.substring(i + 1) else code.substring(i + 1, end)
                    tokens.add(Tok(0, lit))
                    i = if (end < 0) code.length else end + 1
                }
                c == '\\' -> {
                    tokens.add(Tok(0, code.getOrNull(i + 1)?.toString().orEmpty()))
                    i += 2
                }
                c == '_' -> {
                    tokens.add(Tok(0, " "))
                    i += 2
                }
                c == '*' -> i += 2
                c == '[' -> {
                    val end = code.indexOf(']', i + 1)
                    val inner = if (end > i) code.substring(i + 1, end) else ""
                    val low = inner.lowercase()
                    if (low == "h" || low == "hh" || low == "m" || low == "mm" || low == "s" || low == "ss") {
                        tokens.add(Tok(1, low))
                    }
                    i = if (end < 0) code.length else end + 1
                }
                c.isLetter() -> {
                    var j = i
                    while (j < code.length && code[j].isLetter()) j++
                    val run = code.substring(i, j)
                    val low = run.lowercase()
                    when {
                        low == "am/pm" || low == "a/p" -> tokens.add(Tok(2, run))
                        low == "general" -> tokens.add(Tok(0, general(serialOf(date, time))))
                        else -> tokens.add(Tok(1, run))
                    }
                    i = j
                }
                else -> {
                    tokens.add(Tok(0, c.toString()))
                    i++
                }
            }
        }
        val hasAmPm = tokens.any { it.kind == 2 }
        val out = StringBuilder()
        // Determine minute positions by looking at adjacent letter tokens.
        for (idx in tokens.indices) {
            val t = tokens[idx]
            if (t.kind == 0) {
                out.append(t.text)
                continue
            }
            if (t.kind == 2) {
                val am = time.hour < 12
                out.append(
                    when {
                        t.text.lowercase() == "a/p" -> if (am) t.text.substringBefore('/') else t.text.substringAfter('/')
                        am -> if (t.text.first().isUpperCase()) "AM" else "am"
                        else -> if (t.text.first().isUpperCase()) "PM" else "pm"
                    },
                )
                continue
            }
            val run = t.text.lowercase()
            val ch = run[0]
            // Previous/next letter token for month-vs-minute disambiguation.
            val prevLetter = (idx - 1 downTo 0).firstNotNullOfOrNull { tokens.getOrNull(it)?.takeIf { tt -> tt.kind == 1 }?.text?.lowercase()?.firstOrNull() }
            val nextLetter = (idx + 1 until tokens.size).firstNotNullOfOrNull { tokens.getOrNull(it)?.takeIf { tt -> tt.kind == 1 }?.text?.lowercase()?.firstOrNull() }
            when (ch) {
                'y' -> {
                    val y = date.year
                    out.append(if (run.length <= 2) "%02d".format(y % 100) else "%04d".format(y))
                }
                'm' -> {
                    val isMinute = prevLetter == 'h' || nextLetter == 's'
                    if (isMinute) {
                        out.append(if (run.length >= 2) "%02d".format(time.minute) else time.minute.toString())
                    } else {
                        when (run.length) {
                            1 -> out.append(date.monthValue)
                            2 -> out.append("%02d".format(date.monthValue))
                            3 -> out.append(MONTHS[date.monthValue - 1])
                            else -> out.append(date.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH))
                        }
                    }
                }
                'd' -> {
                    when (run.length) {
                        1 -> out.append(date.dayOfMonth)
                        2 -> out.append("%02d".format(date.dayOfMonth))
                        3 -> out.append(WEEKDAYS_SHORT[date.dayOfWeek.value - 1])
                        else -> out.append(WEEKDAYS_LONG[date.dayOfWeek.value - 1])
                    }
                }
                'h' -> {
                    var h = time.hour
                    if (hasAmPm) h = if (h == 0) 12 else if (h > 12) h - 12 else h
                    out.append(if (run.length >= 2) "%02d".format(h) else h.toString())
                }
                's' -> out.append(if (run.length >= 2) "%02d".format(time.second) else time.second.toString())
                else -> out.append(t.text)
            }
        }
        return out.toString().trim()
    }

    private fun serialOf(date: LocalDate, time: LocalTime): Double {
        val base = LocalDate.of(1899, 12, 30)
        val days = java.time.temporal.ChronoUnit.DAYS.between(base, date).toDouble()
        val frac = (time.hour * 3600 + time.minute * 60 + time.second) / 86400.0
        return days + frac
    }

    fun general(v: Double): String {
        if (v.isNaN() || v.isInfinite()) return ""
        if (abs(v) < 1e-12) return "0"
        if (abs(v) >= 1e11 || abs(v) < 1e-9) {
            return java.math.BigDecimal(v).round(java.math.MathContext(10)).stripTrailingZeros().toString()
        }
        val bd = java.math.BigDecimal.valueOf(v).round(java.math.MathContext(11)).stripTrailingZeros()
        return bd.toPlainString()
    }

    fun formatNumber(v: Double, code: String): String {
        if (code.isBlank() || code.equals("General", true) || code == "@") return general(v)
        val sections = splitSections(code)
        val section: String
        var negative = v < 0
        var value = v
        when {
            v > 0 -> section = sections.getOrElse(0) { code }
            v < 0 -> {
                if (sections.size >= 2) {
                    section = sections[1]
                    value = -v
                    negative = false
                } else {
                    section = sections[0]
                }
            }
            else -> {
                section = sections.getOrElse(2) { sections.getOrElse(0) { code } }
                value = 0.0
                negative = false
            }
        }
        if (section.isBlank()) return ""
        if (section.equals("General", true)) return if (negative) "-${general(-value)}" else general(value)
        return runCatching { formatSection(value, negative, section) }.getOrElse { general(v) }
    }

    private fun splitSections(code: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var i = 0
        var inQuote = false
        var inBracket = false
        while (i < code.length) {
            val c = code[i]
            when {
                c == '"' -> { inQuote = !inQuote; sb.append(c) }
                !inQuote && c == '[' -> { inBracket = true; sb.append(c) }
                !inQuote && c == ']' -> { inBracket = false; sb.append(c) }
                !inQuote && !inBracket && c == ';' -> { out.add(sb.toString()); sb.setLength(0) }
                else -> sb.append(c)
            }
            i++
        }
        out.add(sb.toString())
        return out
    }

    private fun formatSection(value: Double, negative: Boolean, rawSection: String): String {
        var section = rawSection
        // Conditional sections like [>100] are stripped; other brackets may hold colors/currencies.
        section = Regex("\\[[^\\]]*\\]").replace(section) { m ->
            val inner = m.value.substring(1, m.value.length - 1)
            // [$€-407] style currency: keep the symbol before '-'
            if (inner.startsWith("$")) inner.drop(1).substringBefore('-') else ""
        }
        // Tokenize into literals and pattern chars.
        val literalPrefix = StringBuilder()
        val literalSuffix = StringBuilder()
        val core = StringBuilder()
        var i = 0
        var seenPattern = false
        var percentCount = 0
        while (i < section.length) {
            val c = section[i]
            when {
                c == '"' -> {
                    val end = section.indexOf('"', i + 1)
                    val lit = if (end < 0) section.substring(i + 1) else section.substring(i + 1, end)
                    if (seenPattern) literalSuffix.append(lit) else literalPrefix.append(lit)
                    i = if (end < 0) section.length else end + 1
                }
                c == '\\' -> {
                    val lit = section.getOrNull(i + 1)?.toString().orEmpty()
                    if (seenPattern) literalSuffix.append(lit) else literalPrefix.append(lit)
                    i += 2
                }
                c == '_' -> {
                    if (seenPattern) literalSuffix.append(' ') else literalPrefix.append(' ')
                    i += 2
                }
                c == '*' -> i += 2
                c == '%' -> {
                    percentCount++
                    if (seenPattern) literalSuffix.append('%') else literalPrefix.append('%')
                    i++
                }
                c in "0#?.," || c == 'E' || c == 'e' || (c == '+' && seenPattern && core.isNotEmpty()) -> {
                    seenPattern = true
                    core.append(c)
                    i++
                }
                else -> {
                    if (seenPattern) literalSuffix.append(c) else literalPrefix.append(c)
                    i++
                }
            }
        }
        if (core.isEmpty()) return literalPrefix.toString() + literalSuffix.toString()
        var numeric = value
        if (percentCount > 0) numeric *= 100.0.pow(percentCount)

        var pattern = core.toString()
        // Trailing scaling commas (divide by 1000 each) after the last digit placeholder.
        val lastDigit = pattern.indexOfLast { it == '0' || it == '#' || it == '?' }
        if (lastDigit >= 0) {
            var j = pattern.length - 1
            var scaleCommas = 0
            while (j > lastDigit && (pattern[j] == ',' || pattern[j] == '.')) {
                if (pattern[j] == ',') scaleCommas++
                j--
            }
            if (scaleCommas > 0) {
                numeric /= 1000.0.pow(scaleCommas)
                pattern = pattern.substring(0, j + 1)
            }
        }
        // Fraction formats (# ?/?) are unsupported — show a decimal approximation.
        if (pattern.contains('/')) {
            return literalPrefix.toString() + general(numeric) + literalSuffix.toString()
        }
        // Scientific notation conversion for Java DecimalFormat.
        pattern = pattern.replace(Regex("E\\+", RegexOption.IGNORE_CASE), "E")
        pattern = pattern.replace('?', '#')
        // Percent already multiplied and moved to suffix; strip stray % inside pattern.
        pattern = pattern.replace("%", "")
        if (pattern.none { it == '0' || it == '#' || it == '.' }) {
            return literalPrefix.toString() + general(numeric) + literalSuffix.toString()
        }
        val symbols = DecimalFormatSymbols(Locale.US)
        symbols.decimalSeparator = '.'
        symbols.groupingSeparator = ','
        val df = DecimalFormat(pattern, symbols)
        df.roundingMode = java.math.RoundingMode.HALF_UP
        val body = df.format(numeric)
        val sign = if (negative && literalPrefix.none { it == '-' || it == '(' }) "-" else ""
        return sign + literalPrefix.toString() + body + literalSuffix.toString()
    }
}
