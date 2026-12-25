package pro.opencode.mobile.data

/**
 * Minimal ANSI/VT screen buffer for the interactive PTY terminal.
 * Understands printable text, CR/LF/BS/TAB, CSI cursor movement, erase (J/K/X),
 * line insert/delete, and ignores SGR colors, OSC titles and private modes.
 */
class AnsiTerminal(val cols: Int = 120, val rows: Int = 40) {
    private val grid = Array(rows) { CharArray(cols) { ' ' } }
    private var row = 0
    private var col = 0
    private var saveRow = 0
    private var saveCol = 0

    @Synchronized
    fun clear() {
        for (r in 0 until rows) for (c in 0 until cols) grid[r][c] = ' '
        row = 0
        col = 0
    }

    @Synchronized
    fun feed(input: String) {
        var i = 0
        val n = input.length
        while (i < n) {
            val ch = input[i]
            when {
                ch == '\u001b' -> {
                    if (i + 1 >= n) { i++; continue }
                    val next = input[i + 1]
                    when (next) {
                        '[' -> {
                            var j = i + 2
                            while (j < n && input[j] in '0'..'?' ) j++
                            while (j < n && input[j] in ' '..'/') j++
                            if (j < n) {
                                val final = input[j]
                                val params = input.substring(i + 2, j).filter { it in '0'..'9' || it == ';' || it == '?' }
                                csi(params, final)
                                i = j + 1
                            } else i = n
                        }
                        ']' -> {
                            // OSC ... BEL or ST (ESC \)
                            var j = i + 2
                            while (j < n) {
                                if (input[j] == '\u0007') { j++; break }
                                if (input[j] == '\u001b' && j + 1 < n && input[j + 1] == '\\') { j += 2; break }
                                j++
                            }
                            i = j
                        }
                        '(', ')', '*', '+', '#', '%' -> i = (i + 3).coerceAtMost(n)
                        '7' -> { saveRow = row; saveCol = col; i += 2 }
                        '8' -> { row = saveRow.coerceIn(0, rows - 1); col = saveCol.coerceIn(0, cols - 1); i += 2 }
                        'M' -> { if (row > 0) row--; i += 2 }
                        'D' -> { row++; scrollIfNeeded(); i += 2 }
                        'E' -> { row++; col = 0; scrollIfNeeded(); i += 2 }
                        else -> i += 2
                    }
                }
                ch == '\r' -> { col = 0; i++ }
                ch == '\n' -> { row++; scrollIfNeeded(); i++ }
                ch == '\b' -> { if (col > 0) col--; i++ }
                ch == '\t' -> { col = ((col / 8) + 1) * 8; if (col >= cols) col = cols - 1; i++ }
                ch == '\u0007' -> i++
                ch.code < 0x20 -> i++
                else -> { put(ch); i++ }
            }
        }
    }

    private fun put(ch: Char) {
        if (col >= cols) {
            col = 0
            row++
            scrollIfNeeded()
        }
        grid[row][col] = ch
        col++
        if (col >= cols) {
            // deferred wrap: keep cursor at last column until the next char
            col = cols
        }
    }

    private fun scrollIfNeeded() {
        if (row < rows) return
        scrollUp(1)
        row = rows - 1
    }

    private fun scrollUp(count: Int) {
        val k = count.coerceIn(1, rows)
        for (r in 0 until rows - k) grid[r] = grid[r + k].copyOf()
        for (r in rows - k until rows) grid[r] = CharArray(cols) { ' ' }
    }

    private fun scrollDown(count: Int) {
        val k = count.coerceIn(1, rows)
        for (r in rows - 1 downTo k) grid[r] = grid[r - k].copyOf()
        for (r in 0 until k) grid[r] = CharArray(cols) { ' ' }
    }

    private fun csi(rawParams: String, final: Char) {
        val priv = rawParams.startsWith("?")
        val nums = rawParams.removePrefix("?").split(';').map { it.toIntOrNull() ?: 0 }
        fun p(idx: Int, def: Int): Int = (nums.getOrNull(idx) ?: 0).let { if (it == 0) def else it }
        when (final) {
            'H', 'f' -> {
                row = (p(0, 1) - 1).coerceIn(0, rows - 1)
                col = (p(1, 1) - 1).coerceIn(0, cols - 1)
            }
            'A' -> row = (row - p(0, 1)).coerceAtLeast(0)
            'B' -> row = (row + p(0, 1)).coerceAtMost(rows - 1)
            'C' -> col = (col + p(0, 1)).coerceAtMost(cols - 1)
            'D' -> col = (col - p(0, 1)).coerceAtLeast(0)
            'G' -> col = (p(0, 1) - 1).coerceIn(0, cols - 1)
            'd' -> row = (p(0, 1) - 1).coerceIn(0, rows - 1)
            'J' -> when (nums.firstOrNull() ?: 0) {
                0 -> {
                    for (c in col.coerceAtMost(cols - 1) until cols) grid[row][c] = ' '
                    for (r in row + 1 until rows) for (c in 0 until cols) grid[r][c] = ' '
                }
                1 -> {
                    for (c in 0..col.coerceAtMost(cols - 1)) grid[row][c] = ' '
                    for (r in 0 until row) for (c in 0 until cols) grid[r][c] = ' '
                }
                else -> clear()
            }
            'K' -> when (nums.firstOrNull() ?: 0) {
                0 -> for (c in col.coerceAtMost(cols - 1) until cols) grid[row][c] = ' '
                1 -> for (c in 0..col.coerceAtMost(cols - 1)) grid[row][c] = ' '
                else -> for (c in 0 until cols) grid[row][c] = ' '
            }
            'X' -> {
                val n = p(0, 1)
                for (c in col until (col + n).coerceAtMost(cols)) grid[row][c] = ' '
            }
            'P' -> {
                val n = p(0, 1)
                for (c in col until cols) grid[row][c] = if (c + n < cols) grid[row][c + n] else ' '
            }
            '@' -> {
                val n = p(0, 1)
                for (c in cols - 1 downTo col + n) grid[row][c] = grid[row][c - n]
                for (c in col until (col + n).coerceAtMost(cols)) grid[row][c] = ' '
            }
            'L' -> {
                val n = p(0, 1)
                for (r in rows - 1 downTo row + n) grid[r] = grid[r - n].copyOf()
                for (r in row until (row + n).coerceAtMost(rows)) grid[r] = CharArray(cols) { ' ' }
            }
            'M' -> {
                val n = p(0, 1)
                for (r in row until rows - n) grid[r] = grid[r + n].copyOf()
                for (r in rows - n until rows) grid[r] = CharArray(cols) { ' ' }
            }
            's' -> { saveRow = row; saveCol = col }
            'u' -> { row = saveRow.coerceIn(0, rows - 1); col = saveCol.coerceIn(0, cols - 1) }
            'h', 'l' -> if (priv) Unit // private modes (cursor visibility, alt screen) are ignored
            else -> Unit
        }
    }

    /** Screen text: trailing spaces trimmed per line, empty trailing lines removed. */
    @Synchronized
    fun render(): String {
        val sb = StringBuilder()
        var lastNonEmpty = -1
        val lines = Array(rows) { r ->
            val s = String(grid[r]).trimEnd()
            if (s.isNotEmpty()) lastNonEmpty = r
            s
        }
        for (r in 0..lastNonEmpty) {
            if (r > 0) sb.append('\n')
            sb.append(lines[r])
        }
        return sb.toString()
    }
}
