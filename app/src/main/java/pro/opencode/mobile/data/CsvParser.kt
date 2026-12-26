package pro.opencode.mobile.data

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** RFC 4180 CSV/TSV parser with delimiter sniffing and UTF-8 / UTF-16 / cp1251 decoding. */
object CsvTables {
    private const val MAX_ROWS = 20_000
    private const val MAX_COLS = 500

    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        val strict = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return runCatching { strict.decode(ByteBuffer.wrap(bytes)).toString() }
            .getOrElse { String(bytes, charset("windows-1251")) }
    }

    fun detectDelimiter(text: String): Char {
        val candidates = charArrayOf(',', ';', '\t', '|')
        val lines = text.lineSequence().take(30).filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) return ','
        var best = ','
        var bestScore = -1.0
        for (d in candidates) {
            val counts = lines.map { line -> countOutsideQuotes(line, d) }
            val nonZero = counts.count { it > 0 }
            if (nonZero == 0) continue
            val avg = counts.average()
            // Reward delimiters that produce the same column count line to line (table-like data).
            val common = counts.groupingBy { it }.eachCount().maxOfOrNull { it.value } ?: 0
            val consistency = common.toDouble() / counts.size
            val score = avg * consistency + nonZero * 0.5
            if (score > bestScore) {
                bestScore = score
                best = d
            }
        }
        return best
    }

    private fun countOutsideQuotes(line: String, ch: Char): Int {
        var count = 0
        var inQuotes = false
        for (c in line) {
            if (c == '"') inQuotes = !inQuotes else if (!inQuotes && c == ch) count++
        }
        return count
    }

    fun parseRows(text: String, delimiter: Char): Pair<List<List<String>>, Boolean> {
        val rows = ArrayList<List<String>>()
        var truncated = false
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = text.length
        fun endCell() {
            row.add(cell.toString())
            cell.setLength(0)
        }
        fun endRow() {
            endCell()
            // Drop trailing empty cells that come from trailing delimiters on a blank line.
            while (row.isNotEmpty() && row.last().isEmpty()) row.removeAt(row.lastIndex)
            if (row.isNotEmpty()) rows.add(row)
            row = ArrayList()
        }
        while (i < n) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < n && text[i + 1] == '"') {
                        cell.append('"')
                        i += 2
                        continue
                    }
                    inQuotes = false
                    i++
                    continue
                }
                cell.append(c)
                i++
                continue
            }
            when (c) {
                '"' -> {
                    if (cell.isEmpty()) inQuotes = true else cell.append('"')
                    i++
                }
                delimiter -> {
                    if (row.size < MAX_COLS) endCell() else { truncated = true; cell.setLength(0) }
                    i++
                }
                '\r' -> {
                    if (i + 1 < n && text[i + 1] == '\n') i++
                    endRow()
                    if (rows.size >= MAX_ROWS) { truncated = true; break }
                    i++
                    if (i > n) break
                }
                '\n' -> {
                    endRow()
                    if (rows.size >= MAX_ROWS) { truncated = true; break }
                    i++
                }
                else -> {
                    cell.append(c)
                    i++
                }
            }
        }
        if (inQuotes || cell.isNotEmpty() || row.isNotEmpty()) {
            if (rows.size < MAX_ROWS) endRow() else truncated = true
        }
        return rows to truncated
    }

    fun toWorkbook(bytes: ByteArray, name: String): WorkbookDoc {
        val text = decode(bytes)
        val delimiter = detectDelimiter(text)
        val (rows, truncated) = parseRows(text, delimiter)
        val maxCols = rows.maxOfOrNull { it.size } ?: 0
        val widths = List(maxCols) { col ->
            val maxLen = rows.asSequence().take(200).maxOfOrNull { it.getOrNull(col)?.length ?: 0 } ?: 0
            (maxLen * 7 + 16).coerceIn(56, 280).toFloat()
        }
        val sheetRows = rows.mapIndexed { idx, cells ->
            SheetRow(
                cells = cells.map { value ->
                    SheetCell(
                        text = value,
                        bold = idx == 0,
                        background = if (idx == 0) null else null,
                    )
                },
                heightPx = null,
            )
        }
        val tab = SheetTab(
            name = name,
            rows = sheetRows,
            columnWidthsPx = widths,
            frozenRows = if (rows.size > 1) 1 else 0,
            note = if (truncated) "Показаны первые $MAX_ROWS строк (файл больше)." else null,
        )
        return WorkbookDoc(listOf(tab), name)
    }
}
