package pro.opencode.mobile.data

import java.nio.charset.Charset

/**
 * RTF reader: group/state stack, \'hh and \uN decoding with the document code page,
 * character/paragraph formatting, tables (\trowd/\cellx/\cell/\row), lists (\listtext/\pn),
 * embedded pictures (\pict png/jpeg), hyperlink fields and footnotes are skipped cleanly.
 */
object RtfParser {
    fun parse(bytes: ByteArray): RichDocument {
        val text = String(bytes, Charsets.ISO_8859_1)
        val charset = detectCharset(text)
        val reader = Reader(text, charset)
        val blocks = reader.run()
        return RichDocument(blocks = blocks)
    }

    private fun detectCharset(latin: String): Charset {
        val m = Regex("\\\\ansicpg(\\d+)").find(latin)
        val cp = m?.groupValues?.get(1)?.toIntOrNull() ?: 1252
        val name = when (cp) {
            1251 -> "windows-1251"
            1252 -> "windows-1252"
            1250 -> "windows-1250"
            1253 -> "windows-1253"
            1254 -> "windows-1254"
            1255 -> "windows-1255"
            1256 -> "windows-1256"
            1257 -> "windows-1257"
            1258 -> "windows-1258"
            932 -> "Shift_JIS"
            936 -> "GBK"
            949 -> "EUC-KR"
            950 -> "Big5"
            65001 -> "UTF-8"
            else -> "windows-1252"
        }
        return runCatching { Charset.forName(name) }.getOrDefault(Charset.forName("windows-1252"))
    }

    private const val MAX_PICT_BYTES = 12 * 1024 * 1024

    private val HANDLED_DEST = setOf("fonttbl", "colortbl", "pict", "fldinst", "listtext", "pntext")
    private val SKIP_DEST = setOf(
        "stylesheet", "info", "header", "headerl", "headerr", "headerf",
        "footer", "footerl", "footerr", "footerf", "footnote", "annotation",
        "object", "listtable", "listoverridetable", "revtbl", "rsidtbl",
        "generator", "xmlnstbl", "themedata", "colorschememapping", "latentstyles",
        "datastore", "filetbl", "pgdsctbl", "bkmkstart", "bkmkend", "shppict",
        "nonshppict", "shp", "shpinst", "sp", "sn", "sv", "shprslt", "svbkt",
        "field", "datafield", "atnid", "atnauthor", "atnicn", "atnref", "atntime",
        "atndate", "operator", "title", "subject", "author", "doccomm", "keywords",
        "company", "category", "manager", "creatim", "revtim", "printim", "buptim",
        "comment", "listpicture", "listname", "listid", "listtemplateid",
        "listrestarthdn", "listhybrid", "listlevel", "mmath", "pntxta", "pntxtb",
        "falt", "panose", "fname", "fontemb", "fontfile", "objdata", "objclass",
        "result", "rtlch", "bin", "pnseclvl", "pncard", "pnordinal",
    )

    private class State {
        // character formatting
        var bold = false
        var italic = false
        var underline = false
        var strike = false
        var sup = 0
        var caps = false
        var hidden = false
        var colorIdx = 0
        var highlightIdx = 0
        var fontSizeHalfPt = 24
        var fontIdx = 0
        var link: String? = null
        // paragraph formatting
        var align = DocAlign.LEFT
        var indentLeft = 0
        var indentRight = 0
        var indentFirst = 0
        var spaceBefore = 0
        var spaceAfter = 0
        var inTable = false
        var inList = false
        var listLevel = 0
        var pnKind = 0 // 0 none, 1 bullet, 2 ordered
        var pnStart = 1
        var outlineLevel: Int? = null
        // group
        var destination: String? = null
        var ownsDestination = false
        var started = false
        var skip = false
        var ignorable = false
        var ucSkip = 1
        var pendingLink: String? = null
        // local capture
        var fontId = -1
        var red: Int? = null
        var green: Int? = null
        var blue: Int? = null
        var pictMime: String? = null
        var pictW: Float? = null
        var pictH: Float? = null

        fun copy(): State {
            val s = State()
            s.bold = bold; s.italic = italic; s.underline = underline; s.strike = strike
            s.sup = sup; s.caps = caps; s.hidden = hidden; s.colorIdx = colorIdx
            s.highlightIdx = highlightIdx; s.fontSizeHalfPt = fontSizeHalfPt; s.fontIdx = fontIdx
            s.link = link; s.align = align; s.indentLeft = indentLeft; s.indentRight = indentRight
            s.indentFirst = indentFirst; s.spaceBefore = spaceBefore; s.spaceAfter = spaceAfter
            s.inTable = inTable; s.inList = inList; s.listLevel = listLevel; s.pnKind = pnKind
            s.pnStart = pnStart; s.outlineLevel = outlineLevel; s.ucSkip = ucSkip
            return s
        }
    }

    private class Reader(private val text: String, private val charset: Charset) {
        private var pos = 0
        private var st = State()
        private val stack = ArrayDeque<State>()

        private val fonts = HashMap<Int, String>()
        // Index 0 is the automatic colour: the colortbl starts with a lone ';' which
        // adds a null entry, so \cf1 refers to the first real RGB triple.
        private val colors = ArrayList<String?>()
        private val out = ArrayList<DocBlock>()
        private val runs = ArrayList<DocRun>()
        private val images = ArrayList<DocBlock.Image>()
        private val tableRows = ArrayList<DocTableRow>()
        private var cellBlocks: ArrayList<DocBlock>? = null
        private var currentRow: ArrayList<DocTableCell>? = null
        private var rowCellX = ArrayList<Int>()
        private var tableColWidths: List<Float> = emptyList()
        private var rowHeader = false

        private var skipFallback = 0
        private val fontNameBuf = StringBuilder()
        private val colortblNameBuf = StringBuilder()
        private var listTextBuf = StringBuilder()
        private var capturedMarker: String? = null
        private val fldInstBuf = StringBuilder()
        private val pictHex = StringBuilder()
        private var pictMimeLocal: String? = null
        private var pictWLocal: Float? = null
        private var pictHLocal: Float? = null
        private var pnCounter = 0

        fun run(): List<DocBlock> {
            val n = text.length
            while (pos < n) {
                val c = text[pos]
                when {
                    c == '{' -> {
                        pos++
                        stack.addLast(st)
                        val child = st.copy()
                        val inheritDest = st.destination != null && (st.destination in HANDLED_DEST || st.skip)
                        child.destination = if (inheritDest) st.destination else null
                        child.ownsDestination = false
                        child.started = inheritDest
                        child.skip = st.skip
                        child.fontId = -1
                        child.red = null; child.green = null; child.blue = null
                        child.pictMime = null; child.pictW = null; child.pictH = null
                        val pending = st.pendingLink
                        if (pending != null) {
                            child.link = pending
                            st.pendingLink = null
                        }
                        st = child
                    }
                    c == '}' -> {
                        pos++
                        if (stack.isEmpty()) continue
                        val closing = st
                        st = stack.removeLast()
                        onGroupClosed(closing)
                    }
                    c == '\\' -> parseEscape()
                    c == '\r' || c == '\n' -> pos++
                    else -> {
                        pos++
                        handleChar(c)
                    }
                }
            }
            flushParagraph()
            commitTableIfReady(force = true)
            return out
        }

        private fun handleChar(c: Char) {
            if (st.destination == "fonttbl") {
                if (st.fontId >= 0) {
                    if (c == ';') {
                        fonts[st.fontId] = fontNameBuf.toString().trim()
                        fontNameBuf.setLength(0)
                    } else if (c != '}') fontNameBuf.append(c)
                }
                return
            }
            if (st.destination == "colortbl") {
                if (c == ';') {
                    finishColor()
                }
                return
            }
            if (st.destination == "pict") {
                if (c.isLetterOrDigit()) {
                    if (pictHex.length < MAX_PICT_BYTES * 2) pictHex.append(c)
                }
                return
            }
            if (st.destination == "fldinst") {
                fldInstBuf.append(c)
                return
            }
            if (st.destination == "listtext" || st.destination == "pntext") {
                listTextBuf.append(c)
                return
            }
            if (st.skip) return
            if (skipFallback > 0) {
                skipFallback--
                return
            }
            appendText(c.toString())
        }

        private fun finishColor() {
            val r = st.red; val g = st.green; val b = st.blue
            if (r == null && g == null && b == null) {
                colors.add(null)
            } else {
                colors.add("#%02x%02x%02x".format((r ?: 0).coerceIn(0, 255), (g ?: 0).coerceIn(0, 255), (b ?: 0).coerceIn(0, 255)))
            }
            st.red = null; st.green = null; st.blue = null
        }

        private fun onGroupClosed(closing: State) {
            if (!closing.ownsDestination) return
            when (closing.destination) {
                "pict" -> finishPict(closing)
                "fldinst" -> {
                    val instr = fldInstBuf.toString()
                    fldInstBuf.setLength(0)
                    val m = Regex("HYPERLINK\\s+\"([^\"]+)\"").find(instr)
                    if (m != null) st.pendingLink = m.groupValues[1]
                }
                "listtext", "pntext" -> {
                    val marker = listTextBuf.toString().trim()
                    if (marker.isNotEmpty()) capturedMarker = marker
                    listTextBuf = StringBuilder()
                }
            }
        }

        private fun finishPict(closing: State) {
            val mime = pictMimeLocal ?: closing.pictMime
            val hex = pictHex.toString()
            pictHex.setLength(0)
            pictMimeLocal = null
            if (mime == null || hex.length < 8) return
            val clean = hex.filter { it in "0123456789abcdefABCDEF" }
            if (clean.length < 8) return
            val even = if (clean.length % 2 == 0) clean else clean.dropLast(1)
            val data = runCatching {
                ByteArray(even.length / 2) { i -> even.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
            }.getOrNull() ?: return
            if (data.isEmpty() || data.size > MAX_PICT_BYTES) return
            val w = pictWLocal ?: closing.pictW
            val h = pictHLocal ?: closing.pictH
            images.add(DocBlock.Image(data = data, mime = mime, widthPx = w, heightPx = h))
        }

        private fun parseEscape() {
            if (pos + 1 >= text.length) { pos++; return }
            val next = text[pos + 1]
            if (next.isLetter()) {
                var i = pos + 1
                while (i < text.length && text[i].isLetter()) i++
                val word = text.substring(pos + 1, i)
                var paramStart = i
                if (i < text.length && (text[i] == '-' || text[i].isDigit())) {
                    i++
                    while (i < text.length && text[i].isDigit()) i++
                }
                val param = if (i > paramStart) text.substring(paramStart, i).toIntOrNull() else null
                // A single space after a control word is its delimiter and is not content.
                if (i < text.length && text[i] == ' ') i++
                pos = i
                controlWord(word, param)
                return
            }
            pos += 2
            controlSymbol(next)
        }

        private fun controlSymbol(sym: Char) {
            when (sym) {
                '*' -> st.ignorable = true
                '\'' -> {
                    // Hex byte \'hh
                    if (pos + 2 <= text.length) {
                        val hex = text.substring(pos, pos + 2)
                        pos += 2
                        st.started = true
                        if (st.skip) return
                        if (skipFallback > 0) { skipFallback--; return }
                        val b = hex.toIntOrNull(16) ?: return
                        handleHexByte(b)
                    }
                }
                '\\', '{', '}' -> handleChar(sym)
                '~' -> handleChar('\u00A0')
                '_' -> handleChar('\u2011')
                '-' -> {}
                ':' -> {}
                '|' -> {}
                else -> {}
            }
        }

        private fun handleHexByte(b: Int) {
            val decoded = String(byteArrayOf(b.toByte()), charset)
            if (st.destination == "fonttbl") {
                if (st.fontId >= 0) fontNameBuf.append(decoded)
                return
            }
            if (st.destination == "fldinst") { fldInstBuf.append(decoded); return }
            if (st.destination == "listtext" || st.destination == "pntext") { listTextBuf.append(decoded); return }
            if (st.skip) return
            appendText(decoded)
        }

        private fun controlWord(word: String, param: Int?) {
            // Destination detection at the start of a group.
            if (!st.started) {
                st.started = true
                if (word in HANDLED_DEST) {
                    st.destination = word
                    st.ownsDestination = true
                    if (isAncestorSkipped()) {
                        st.skip = true
                        return
                    }
                    st.skip = false
                    if (word == "pict") {
                        pictHex.setLength(0)
                        pictMimeLocal = null
                        pictWLocal = null
                        pictHLocal = null
                    }
                    return
                }
                if (word in SKIP_DEST) {
                    st.destination = word
                    st.ownsDestination = true
                    st.skip = true
                    return
                }
                if (st.ignorable) {
                    st.destination = word
                    st.ownsDestination = true
                    st.skip = true
                    return
                }
            }
            if (st.destination in HANDLED_DEST && st.destination != "pict") {
                if (st.destination == "fldinst") {
                    // Keep the instruction text readable for HYPERLINK parsing.
                    when (word) {
                        "par", "line" -> fldInstBuf.append(' ')
                        "tab" -> fldInstBuf.append(' ')
                        "lquote" -> fldInstBuf.append('«')
                        "rquote" -> fldInstBuf.append('»')
                    }
                    return
                }
                if (st.destination == "listtext" || st.destination == "pntext") {
                    when (word) {
                        "tab" -> listTextBuf.append(' ')
                        "bullet" -> listTextBuf.append('•')
                        "emdash" -> listTextBuf.append('—')
                        "endash" -> listTextBuf.append('–')
                        "lquote" -> listTextBuf.append('‘')
                        "rquote" -> listTextBuf.append('’')
                        "ldblquote" -> listTextBuf.append('“')
                        "rdblquote" -> listTextBuf.append('”')
                        "u" -> if (param != null) listTextBuf.append(charFromUnicode(param))
                    }
                    return
                }
                if (st.destination == "fonttbl") {
                    if (word == "f" && param != null) {
                        st.fontId = param
                        fontNameBuf.setLength(0)
                    }
                    return
                }
                if (st.destination == "colortbl") {
                    when (word) {
                        "red" -> st.red = param
                        "green" -> st.green = param
                        "blue" -> st.blue = param
                    }
                    return
                }
                return
            }
            if (st.destination == "pict") {
                when (word) {
                    "pngblip" -> { pictMimeLocal = "image/png"; st.pictMime = "image/png" }
                    "jpegblip" -> { pictMimeLocal = "image/jpeg"; st.pictMime = "image/jpeg" }
                    "emfblip", "wmetafile", "macpict" -> { /* vector metafiles are not embedded in HTML */ }
                    "picwgoal" -> param?.let { pictWLocal = it / 15f }
                    "pichgoal" -> param?.let { pictHLocal = it / 15f }
                    "picw" -> if (pictWLocal == null) param?.let { pictWLocal = it * 96f / 96f }
                    "pich" -> if (pictHLocal == null) param?.let { pictHLocal = it * 96f / 96f }
                    "bin" -> if (param != null) pos = (pos + param).coerceAtMost(text.length)
                }
                return
            }
            if (st.skip) {
                if (word == "u" && param != null) return
                return
            }
            when (word) {
                // Paragraph structure
                "par" -> flushParagraph()
                "line" -> appendText("\n")
                "tab" -> appendText("\t")
                "sect", "page" -> {
                    flushParagraph()
                    out.add(DocBlock.PageBreak)
                }
                "pard" -> {
                    st.align = DocAlign.LEFT
                    st.indentLeft = 0; st.indentRight = 0; st.indentFirst = 0
                    st.spaceBefore = 0; st.spaceAfter = 0
                    st.inTable = false; st.inList = false; st.listLevel = 0
                    st.pnKind = 0; st.outlineLevel = null
                }
                "plain" -> {
                    st.bold = false; st.italic = false; st.underline = false; st.strike = false
                    st.sup = 0; st.caps = false; st.hidden = false; st.colorIdx = 0
                    st.highlightIdx = 0; st.fontSizeHalfPt = 24; st.fontIdx = 0; st.link = null
                }
                // Alignment
                "ql" -> st.align = DocAlign.LEFT
                "qc" -> st.align = DocAlign.CENTER
                "qr" -> st.align = DocAlign.RIGHT
                "qj" -> st.align = DocAlign.JUSTIFY
                // Indents & spacing (twips)
                "li" -> st.indentLeft = param ?: 0
                "ri" -> st.indentRight = param ?: 0
                "fi" -> st.indentFirst = param ?: 0
                "sb" -> st.spaceBefore = param ?: 0
                "sa" -> st.spaceAfter = param ?: 0
                // Character formatting
                "b" -> st.bold = param == null || param != 0
                "i" -> st.italic = param == null || param != 0
                "ul", "uld", "uldash", "uldashd", "uldashdd", "uldb", "ulth", "ulw", "ulwave", "ulhwave", "ululdbwave" ->
                    st.underline = param == null || param != 0
                "ulnone" -> st.underline = false
                "strike", "striked" -> st.strike = param == null || param != 0
                "super" -> st.sup = 1
                "sub" -> st.sup = -1
                "nosupersub" -> st.sup = 0
                "caps" -> st.caps = param == null || param != 0
                "scaps" -> st.caps = param == null || param != 0
                "v" -> st.hidden = param == null || param != 0
                "cf" -> st.colorIdx = param ?: 0
                "highlight" -> st.highlightIdx = param ?: 0
                "fs" -> st.fontSizeHalfPt = param ?: 24
                "f" -> st.fontIdx = param ?: 0
                "uc" -> st.ucSkip = (param ?: 1).coerceIn(0, 10)
                "u" -> {
                    if (param != null) {
                        appendText(charFromUnicode(param).toString())
                        skipFallback = st.ucSkip
                    }
                }
                "bin" -> if (param != null) pos = (pos + param).coerceAtMost(text.length)
                // Lists
                "ls" -> {
                    st.inList = true
                    st.listLevel = 0
                }
                "ilvl" -> {
                    st.inList = true
                    st.listLevel = (param ?: 0).coerceIn(0, 8)
                }
                "pn" -> {}
                "pnlvlblt" -> { st.pnKind = 1; st.inList = true }
                "pnlvlbody" -> { st.pnKind = 2; st.inList = true }
                "pnlvlcont" -> { st.pnKind = 3 }
                "pnstart" -> st.pnStart = param ?: 1
                "pnlvl" -> if (param != null) st.listLevel = (param - 1).coerceIn(0, 8)
                "pndec", "pnlcltr", "pnucltr", "pnlcrm", "pnucrm" -> {
                    if (st.pnKind == 0) st.pnKind = 2
                    st.inList = true
                }
                // Tables
                "intbl" -> st.inTable = true
                "trowd" -> {
                    beginRow()
                    rowHeader = false
                    rowCellX = ArrayList()
                }
                "trhdr" -> rowHeader = true
                "cellx" -> param?.let { rowCellX.add(it) }
                "cell" -> endCell()
                "row" -> endRow()
                "nestcell", "nestrow", "nesttableprops", "nonesttables" -> {}
                // Headings via outline level
                "outlinelevel" -> st.outlineLevel = param
                "outlinelevel0" -> st.outlineLevel = 0
                "outlinelevel1" -> st.outlineLevel = 1
                "outlinelevel2" -> st.outlineLevel = 2
                "outlinelevel3" -> st.outlineLevel = 3
                "outlinelevel4" -> st.outlineLevel = 4
                "outlinelevel5" -> st.outlineLevel = 5
                "outlinelevel6" -> st.outlineLevel = 6
                // Special characters
                "emdash" -> appendText("—")
                "endash" -> appendText("–")
                "lquote" -> appendText("‘")
                "rquote" -> appendText("’")
                "ldblquote" -> appendText("“")
                "rdblquote" -> appendText("”")
                "bullet" -> appendText("•")
                "emspace" -> appendText("\u2003")
                "enspace" -> appendText("\u2002")
                "qmspace" -> appendText("\u2005")
                "zwj" -> {}
                "zwnj" -> {}
                else -> {}
            }
        }

        private fun isAncestorSkipped(): Boolean = stack.any { it.skip }

        private fun charFromUnicode(param: Int): Char {
            val code = if (param < 0) param + 65536 else param
            return (code and 0xFFFF).toChar()
        }

        private inline fun appendText(part: String) {
            if (part.isEmpty() || st.skip) return
            val style = currentStyle()
            val last = runs.lastOrNull()
            if (last != null && last.style == style) {
                runs[runs.lastIndex] = last.copy(text = last.text + part)
            } else {
                runs.add(DocRun(part, style))
            }
        }

        private fun currentStyle(): InlineStyle {
            val fam = fonts[st.fontIdx]
            val code = fam != null && Regex("(?i)(courier|consolas|mono|menlo|lucida console|source code)").containsMatchIn(fam)
            val color = colors.getOrNull(st.colorIdx)
            val highlight = colors.getOrNull(st.highlightIdx)
            return InlineStyle(
                bold = st.bold,
                italic = st.italic,
                underline = st.underline,
                strike = st.strike,
                superscript = st.sup > 0,
                subscript = st.sup < 0,
                code = code,
                caps = st.caps,
                color = color,
                background = highlight,
                fontSizePt = st.fontSizeHalfPt / 2f,
                fontFamily = fam,
                link = st.link,
            )
        }

        // -------------------------------------------------------------------
        // Paragraphs, lists and tables
        // -------------------------------------------------------------------

        private fun flushParagraph() {
            if (runs.isEmpty() && images.isEmpty() && capturedMarker == null && st.outlineLevel == null) return
            if (st.hidden) {
                // Hidden text is already filtered by style at append time; nothing extra.
            }
            val blockList: MutableList<DocBlock> = if (st.inTable) {
                cellBlocks ?: ArrayList<DocBlock>().also { cellBlocks = it }
            } else {
                commitTableIfReady(force = false)
                out
            }
            val marker: String?
            if (st.inList || st.pnKind != 0) {
                marker = when {
                    !capturedMarker.isNullOrEmpty() -> capturedMarker
                    st.pnKind == 1 -> bulletForLevel(st.listLevel)
                    st.pnKind == 2 -> {
                        pnCounter++
                        "${st.pnStart + pnCounter - 1}."
                    }
                    else -> bulletForLevel(st.listLevel)
                }
            } else {
                marker = capturedMarker?.takeIf { it.isNotEmpty() }
            }
            capturedMarker = null
            if (runs.isNotEmpty() || marker != null) {
                val outline = st.outlineLevel
                if (outline != null && outline in 0..8 && marker == null) {
                    blockList.add(DocBlock.Heading((outline + 1).coerceAtMost(6), runs.toList(), st.align))
                } else {
                    val leftPx = st.indentLeft.coerceAtLeast(0) / 15f
                    blockList.add(
                        DocBlock.Paragraph(
                            runs = runs.toList(),
                            align = st.align,
                            indentLeftPx = leftPx,
                            indentRightPx = st.indentRight.coerceAtLeast(0) / 15f,
                            indentFirstPx = if (marker != null) 0f else st.indentFirst / 15f,
                            marker = marker,
                            markerLevel = st.listLevel,
                            spaceBeforePx = st.spaceBefore.takeIf { it > 0 }?.div(15f),
                            spaceAfterPx = st.spaceAfter.takeIf { it > 0 }?.div(15f),
                        ),
                    )
                }
            }
            if (images.isNotEmpty()) {
                blockList.addAll(images)
                images.clear()
            }
            runs.clear()
            st.outlineLevel = null
            if (st.pnKind != 0 && st.pnKind != 3) {
                // Each paragraph consumes the list marker; \ls/\pntext applies to the next paragraph only.
            }
        }

        private fun bulletForLevel(level: Int): String = when (level % 3) {
            0 -> "•"
            1 -> "◦"
            else -> "▪"
        }

        private fun beginRow() {
            if (currentRow == null) currentRow = ArrayList()
        }

        private fun endCell() {
            flushParagraph()
            val cells = currentRow ?: ArrayList<DocTableCell>().also { currentRow = it }
            val blocks = cellBlocks?.toList() ?: emptyList()
            cellBlocks = null
            cells.add(DocTableCell(blocks = blocks))
        }

        private fun endRow() {
            flushParagraph()
            val cells = currentRow ?: return
            if (cells.isEmpty()) { currentRow = null; return }
            if (tableColWidths.isEmpty() && rowCellX.isNotEmpty()) {
                tableColWidths = rowCellX.map { it / 15f }
            }
            tableRows.add(DocTableRow(cells.toList(), header = rowHeader))
            currentRow = null
            rowHeader = false
        }

        private fun commitTableIfReady(force: Boolean) {
            if (force && currentRow != null) endRow()
            if (!force && tableRows.isEmpty()) return
            if (tableRows.isEmpty()) return
            if (!force) {
                // A non-table paragraph starts: finish the table block.
            }
            val cols = tableRows.maxOfOrNull { it.cells.size } ?: 0
            val widths = if (tableColWidths.size == cols) tableColWidths else emptyList()
            out.add(DocBlock.Table(rows = tableRows.toList(), columnWidths = widths))
            tableRows.clear()
            tableColWidths = emptyList()
        }
    }

}
