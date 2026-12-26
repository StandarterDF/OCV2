package pro.opencode.mobile.data

import org.w3c.dom.Element

/**
 * Full-featured OOXML WordprocessingML (.docx/.dotx/.docm) parser:
 * styles inheritance, numbering/lists, tables with gridSpan/vMerge, images, hyperlinks,
 * inline formatting, footnotes and section page size. Produces [RichDocument] for [DocHtml].
 */
object DocxParser {
    private val EMU_PER_PX = 9525f
    private val BULLETS = arrayOf("•", "◦", "▪", "•")

    fun parse(bytes: ByteArray): RichDocument {
        val files = DocZip.unzip(bytes)
        val documentBytes = files["word/document.xml"]
            ?: throw IllegalArgumentException("Файл не является документом DOCX")
        val dom = DocXml.parse(documentBytes)
            ?: throw IllegalArgumentException("Не удалось разобрать document.xml")
        val root = dom.documentElement
        val body = root.firstChildNamed("body")
            ?: throw IllegalArgumentException("В документе нет тела (w:body)")

        val rels = parseRels(files["word/_rels/document.xml.rels"])
        val styles = parseStyles(files["word/styles.xml"])
        val numbering = parseNumbering(files["word/numbering.xml"])
        val footnotes = parseNotes(files["word/footnotes.xml"])
        val endnotes = parseNotes(files["word/endnotes.xml"])
        val ctx = Ctx(files, rels, styles, numbering, footnotes, endnotes)
        val blocks = ArrayList<DocBlock>()
        ctx.parseBlocks(body, blocks)
        ctx.appendUsedNotes(blocks)

        val sectPr = root.descendants("sectPr").lastOrNull()
        val pgSz = sectPr?.firstChildNamed("pgSz")
        val widthPx = pgSz?.attr("w")?.toFloatOrNull()?.div(15f)
        val landscape = pgSz?.attr("orient") == "landscape"
        val title = files["docProps/core.xml"]?.let {
            DocXml.parse(it)?.documentElement?.firstDescendant("title")?.textContentRaw()?.trim()
        }?.takeIf { it.isNotEmpty() }
        return RichDocument(title = title, blocks = blocks, pageWidthPx = widthPx, landscape = landscape)
    }

    // -----------------------------------------------------------------------
    // Internal property models
    // -----------------------------------------------------------------------

    private data class RPr(
        val rStyle: String? = null,
        val bold: Boolean? = null,
        val italic: Boolean? = null,
        val underline: Boolean? = null,
        val strike: Boolean? = null,
        val color: String? = null,
        val sizeHalfPt: Int? = null,
        val fontFamily: String? = null,
        val highlight: String? = null,
        val shading: String? = null,
        val vertAlign: String? = null,
        val caps: Boolean? = null,
        val hidden: Boolean? = null,
    )

    private fun mergeRPr(parent: RPr, child: RPr): RPr = RPr(
        rStyle = child.rStyle ?: parent.rStyle,
        bold = child.bold ?: parent.bold,
        italic = child.italic ?: parent.italic,
        underline = child.underline ?: parent.underline,
        strike = child.strike ?: parent.strike,
        color = child.color ?: parent.color,
        sizeHalfPt = child.sizeHalfPt ?: parent.sizeHalfPt,
        fontFamily = child.fontFamily ?: parent.fontFamily,
        highlight = child.highlight ?: parent.highlight,
        shading = child.shading ?: parent.shading,
        vertAlign = child.vertAlign ?: parent.vertAlign,
        caps = child.caps ?: parent.caps,
        hidden = child.hidden ?: parent.hidden,
    )

    private data class PPr(
        val pStyle: String? = null,
        val align: String? = null,
        val numId: Int? = null,
        val ilvl: Int? = null,
        val indentLeftTwips: Int? = null,
        val indentRightTwips: Int? = null,
        val indentFirstTwips: Int? = null,
        val indentHangingTwips: Int? = null,
        val spaceBeforeTwips: Int? = null,
        val spaceAfterTwips: Int? = null,
        val pageBreakBefore: Boolean? = null,
        val outlineLvl: Int? = null,
        val background: String? = null,
        val borderLeft: Boolean? = null,
    )

    private fun mergePPr(parent: PPr, child: PPr): PPr = PPr(
        pStyle = child.pStyle ?: parent.pStyle,
        align = child.align ?: parent.align,
        numId = child.numId ?: parent.numId,
        ilvl = child.ilvl ?: parent.ilvl,
        indentLeftTwips = child.indentLeftTwips ?: parent.indentLeftTwips,
        indentRightTwips = child.indentRightTwips ?: parent.indentRightTwips,
        indentFirstTwips = child.indentFirstTwips ?: parent.indentFirstTwips,
        indentHangingTwips = child.indentHangingTwips ?: parent.indentHangingTwips,
        spaceBeforeTwips = child.spaceBeforeTwips ?: parent.spaceBeforeTwips,
        spaceAfterTwips = child.spaceAfterTwips ?: parent.spaceAfterTwips,
        pageBreakBefore = child.pageBreakBefore ?: parent.pageBreakBefore,
        outlineLvl = child.outlineLvl ?: parent.outlineLvl,
        background = child.background ?: parent.background,
        borderLeft = child.borderLeft ?: parent.borderLeft,
    )

    // -----------------------------------------------------------------------
    // Styles
    // -----------------------------------------------------------------------

    private data class StyleDef(
        val id: String,
        val type: String,
        val name: String?,
        val basedOn: String?,
        val pPr: PPr,
        val rPr: RPr,
    )

    private class Styles(
        val map: Map<String, StyleDef>,
        val defaultPPr: PPr,
        val defaultRPr: RPr,
    ) {
        fun chain(styleId: String?): List<StyleDef> {
            val out = ArrayList<StyleDef>()
            val seen = HashSet<String>()
            var id = styleId
            while (id != null && seen.add(id)) {
                val s = map[id] ?: break
                out.add(s)
                id = s.basedOn
            }
            out.reverse()
            return out
        }

        fun resolvePPr(styleId: String?): PPr {
            var acc = defaultPPr
            for (s in chain(styleId)) acc = mergePPr(acc, s.pPr)
            return acc
        }

        fun resolveRPr(styleId: String?): RPr {
            var acc = defaultRPr
            for (s in chain(styleId)) acc = mergeRPr(acc, s.rPr)
            return acc
        }

        fun headingLevel(styleId: String?, pPr: PPr): Int? {
            val chain = chain(styleId)
            for (s in chain.asReversed()) {
                val name = (s.name ?: s.id).lowercase()
                val m = Regex("(?:heading|заголовок)\\s*(\\d)").find(name)
                if (m != null) return m.groupValues[1].toIntOrNull()?.coerceIn(1, 6)
                if (name == "title" || name == "название") return 1
            }
            val outline = pPr.outlineLvl
            if (outline != null && outline in 0..8) return (outline + 1).coerceAtMost(6)
            return null
        }

        fun isQuote(styleId: String?): Boolean =
            chain(styleId).any {
                val n = (it.name ?: "").lowercase()
                n.contains("quote") || n.contains("цитат")
            }
    }

    private fun parseStyles(bytes: ByteArray?): Styles {
        if (bytes == null) return Styles(emptyMap(), PPr(), RPr())
        val root = DocXml.parse(bytes)?.documentElement ?: return Styles(emptyMap(), PPr(), RPr())
        var defaultPPr = PPr()
        var defaultRPr = RPr()
        val docDefaults = root.firstChildNamed("docDefaults")
        docDefaults?.firstChildNamed("rPrDefault")?.firstChildNamed("rPr")?.let { defaultRPr = parseRPr(it) }
        docDefaults?.firstChildNamed("pPrDefault")?.firstChildNamed("pPr")?.let { defaultPPr = parsePPr(it) }
        val map = HashMap<String, StyleDef>()
        for (el in root.childrenNamed("style")) {
            val id = el.attr("styleId") ?: continue
            val type = el.attr("type") ?: "paragraph"
            val name = el.firstChildNamed("name")?.attr("val")
            val basedOn = el.firstChildNamed("basedOn")?.attr("val")
            val pPr = parsePPr(el.firstChildNamed("pPr"))
            val rPr = parseRPr(el.firstChildNamed("rPr"))
            map[id] = StyleDef(id, type, name, basedOn, pPr, rPr)
        }
        return Styles(map, defaultPPr, defaultRPr)
    }

    private fun parseRPr(el: Element?): RPr {
        if (el == null) return RPr()
        var r = RPr()
        for (c in el.childElements()) {
            when (c.localNameOrEmpty) {
                "rStyle" -> r = r.copy(rStyle = c.attr("val"))
                "b" -> onOff(c)?.let { r = r.copy(bold = it) }
                "i" -> onOff(c)?.let { r = r.copy(italic = it) }
                "u" -> {
                    val v = c.attr("val")?.lowercase()
                    r = r.copy(underline = v == null || v != "none")
                }
                "strike", "dstrike" -> onOff(c)?.let { r = r.copy(strike = it) }
                "color" -> c.attr("val")?.let { r = r.copy(color = colorHex(it)) }
                "sz" -> c.attr("val")?.toIntOrNull()?.let { r = r.copy(sizeHalfPt = it) }
                "rFonts" -> {
                    val fam = c.attr("ascii") ?: c.attr("hAnsi") ?: c.attr("eastAsia")
                    if (!fam.isNullOrBlank() && !fam.startsWith("+")) r = r.copy(fontFamily = fam)
                }
                "highlight" -> highlightHex(c.attr("val"))?.let { r = r.copy(highlight = it) }
                "shd" -> colorHex(c.attr("fill"))?.let { r = r.copy(shading = it) }
                "vertAlign" -> c.attr("val")?.let { r = r.copy(vertAlign = it) }
                "caps" -> onOff(c)?.let { r = r.copy(caps = it) }
                "vanish" -> onOff(c)?.let { r = r.copy(hidden = it) }
            }
        }
        return r
    }

    private fun parsePPr(el: Element?): PPr {
        if (el == null) return PPr()
        var p = PPr()
        for (c in el.childElements()) {
            when (c.localNameOrEmpty) {
                "pStyle" -> c.attr("val")?.let { p = p.copy(pStyle = it) }
                "jc" -> c.attr("val")?.let { p = p.copy(align = it) }
                "numPr" -> {
                    c.firstChildNamed("numId")?.attr("val")?.toIntOrNull()?.let { p = p.copy(numId = it) }
                    c.firstChildNamed("ilvl")?.attr("val")?.toIntOrNull()?.let { p = p.copy(ilvl = it) }
                }
                "ind" -> {
                    (c.attr("left") ?: c.attr("start"))?.toIntOrNull()?.let { p = p.copy(indentLeftTwips = it) }
                    (c.attr("right") ?: c.attr("end"))?.toIntOrNull()?.let { p = p.copy(indentRightTwips = it) }
                    c.attr("firstLine")?.toIntOrNull()?.let { p = p.copy(indentFirstTwips = it) }
                    c.attr("hanging")?.toIntOrNull()?.let { p = p.copy(indentHangingTwips = it) }
                }
                "spacing" -> {
                    c.attr("before")?.toIntOrNull()?.let { p = p.copy(spaceBeforeTwips = it) }
                    c.attr("after")?.toIntOrNull()?.let { p = p.copy(spaceAfterTwips = it) }
                }
                "pageBreakBefore" -> onOff(c)?.let { p = p.copy(pageBreakBefore = it) }
                "outlineLvl" -> c.attr("val")?.toIntOrNull()?.let { p = p.copy(outlineLvl = it) }
                "shd" -> colorHex(c.attr("fill"))?.let { p = p.copy(background = it) }
                "pBdr" -> {
                    val left = c.firstChildNamed("left")
                    val valLeft = left?.attr("val")?.lowercase()
                    if (left != null && valLeft != null && valLeft != "nil" && valLeft != "none") {
                        p = p.copy(borderLeft = true)
                    }
                }
            }
        }
        return p
    }

    private fun onOff(el: Element?): Boolean? {
        if (el == null) return null
        val v = el.attr("val")?.lowercase()
        return v == null || (v != "0" && v != "false" && v != "off" && v != "none")
    }

    private fun colorHex(value: String?): String? {
        val v = value?.trim() ?: return null
        if (v.equals("auto", true) || v.equals("none", true) || v.isEmpty()) return null
        if (Regex("^[0-9a-fA-F]{6}$").matches(v)) return "#${v.lowercase()}"
        if (Regex("^[0-9a-fA-F]{3}$").matches(v)) return "#${v.lowercase()}"
        return null
    }

    private fun highlightHex(name: String?): String? = when (name?.lowercase()) {
        "yellow" -> "#ffff00"
        "green" -> "#00ff00"
        "cyan" -> "#00ffff"
        "magenta" -> "#ff00ff"
        "blue" -> "#0000ff"
        "red" -> "#ff0000"
        "darkblue" -> "#000080"
        "darkcyan" -> "#008080"
        "darkgreen" -> "#008000"
        "darkmagenta" -> "#800080"
        "darkred" -> "#800000"
        "darkyellow" -> "#808000"
        "darkgray" -> "#808080"
        "lightgray" -> "#c0c0c0"
        "black" -> "#000000"
        "white" -> "#ffffff"
        else -> null
    }

    // -----------------------------------------------------------------------
    // Numbering
    // -----------------------------------------------------------------------

    private data class NumLevel(
        val numFmt: String = "decimal",
        val lvlText: String? = null,
        val start: Int = 1,
        val indentLeftTwips: Int? = null,
        val hangingTwips: Int? = null,
    )

    private class Numbering(
        val abstractLevels: Map<Int, Map<Int, NumLevel>>,
        val nums: Map<Int, NumInst>,
    ) {
        data class NumInst(
            val abstractId: Int?,
            val starts: Map<Int, Int>,
            val overrides: Map<Int, NumLevel>,
        )

        fun level(numId: Int, ilvl: Int): NumLevel? {
            val inst = nums[numId] ?: return null
            inst.overrides[ilvl]?.let { return it }
            val abs = inst.abstractId?.let { abstractLevels[it] } ?: return null
            val lvl = abs[ilvl] ?: return null
            val start = inst.starts[ilvl]
            return if (start != null) lvl.copy(start = start) else lvl
        }
    }

    private fun parseNumbering(bytes: ByteArray?): Numbering {
        if (bytes == null) return Numbering(emptyMap(), emptyMap())
        val root = DocXml.parse(bytes)?.documentElement ?: return Numbering(emptyMap(), emptyMap())
        val abstracts = HashMap<Int, Map<Int, NumLevel>>()
        for (abs in root.childrenNamed("abstractNum")) {
            val id = abs.attr("abstractNumId")?.toIntOrNull() ?: continue
            val levels = HashMap<Int, NumLevel>()
            for (lvl in abs.childrenNamed("lvl")) {
                parseNumLevel(lvl)?.let { (ilvl, def) -> levels[ilvl] = def }
            }
            abstracts[id] = levels
        }
        val nums = HashMap<Int, Numbering.NumInst>()
        for (num in root.childrenNamed("num")) {
            val id = num.attr("numId")?.toIntOrNull() ?: continue
            val absId = num.firstChildNamed("abstractNumId")?.attr("val")?.toIntOrNull()
            val starts = HashMap<Int, Int>()
            val overrides = HashMap<Int, NumLevel>()
            for (ov in num.childrenNamed("lvlOverride")) {
                val ilvl = ov.attr("ilvl")?.toIntOrNull() ?: 0
                ov.firstChildNamed("startOverride")?.attr("val")?.toIntOrNull()?.let { starts[ilvl] = it }
                ov.firstChildNamed("lvl")?.let { lvlEl ->
                    parseNumLevel(lvlEl, defaultIlvl = ilvl)?.let { (_, def) -> overrides[ilvl] = def }
                }
            }
            nums[id] = Numbering.NumInst(absId, starts, overrides)
        }
        return Numbering(abstracts, nums)
    }

    private fun parseNumLevel(lvl: Element, defaultIlvl: Int = 0): Pair<Int, NumLevel>? {
        val ilvl = lvl.attr("ilvl")?.toIntOrNull() ?: defaultIlvl
        val numFmt = lvl.firstChildNamed("numFmt")?.attr("val") ?: "decimal"
        var lvlText = lvl.firstChildNamed("lvlText")?.attr("val")
        if (lvlText == null) {
            // Word writes bullet characters as literal w:lvlText val="•" (may be empty for none)
            lvlText = lvl.firstChildNamed("lvlText")?.textContentRaw()
        }
        val start = lvl.firstChildNamed("start")?.attr("val")?.toIntOrNull() ?: 1
        val pPr = lvl.firstChildNamed("pPr")
        val ind = pPr?.firstChildNamed("ind")
        val left = (ind?.attr("left") ?: ind?.attr("start"))?.toIntOrNull()
        val hanging = ind?.attr("hanging")?.toIntOrNull()
        return ilvl to NumLevel(numFmt, lvlText, start, left, hanging)
    }

    // -----------------------------------------------------------------------
    // Relationships and notes
    // -----------------------------------------------------------------------

    private fun parseRels(bytes: ByteArray?): Map<String, String> {
        if (bytes == null) return emptyMap()
        val root = DocXml.parse(bytes)?.documentElement ?: return emptyMap()
        val out = HashMap<String, String>()
        for (rel in root.childrenNamed("Relationship")) {
            val id = rel.attr("Id") ?: continue
            val target = rel.attr("Target") ?: continue
            out[id] = target
        }
        return out
    }

    private fun parseNotes(bytes: ByteArray?): Map<String, String> {
        if (bytes == null) return emptyMap()
        val root = DocXml.parse(bytes)?.documentElement ?: return emptyMap()
        val out = HashMap<String, String>()
        for (note in root.childElements()) {
            val id = note.attr("id") ?: continue
            val text = note.descendants("p").joinToString(" ") { p ->
                p.descendants("t").joinToString("") { it.textContentRaw() }
            }.trim()
            if (text.isNotEmpty()) out[id] = text
        }
        return out
    }

    // -----------------------------------------------------------------------
    // Parsing context
    // -----------------------------------------------------------------------

    private class Ctx(
        val files: Map<String, ByteArray>,
        val rels: Map<String, String>,
        val styles: Styles,
        val numbering: Numbering,
        val footnotes: Map<String, String>,
        val endnotes: Map<String, String>,
    ) {
        private val counters = HashMap<Int, IntArray>()
        private val usedNotes = ArrayList<Pair<String, String>>() // (id, text)
        private val noteNumbers = HashMap<String, Int>()

        fun parseBlocks(parent: Element, out: MutableList<DocBlock>) {
            for (c in parent.childElements()) {
                when (c.localNameOrEmpty) {
                    "p" -> parseParagraphInto(c, out)
                    "tbl" -> out.add(parseTable(c))
                    "sdt" -> c.firstChildNamed("sdtContent")?.let { parseBlocks(it, out) }
                    "customXml", "ins", "moveTo" -> parseBlocks(c, out)
                    "AlternateContent" -> c.firstChildNamed("Choice")?.let { parseBlocks(it, out) }
                        ?: c.firstChildNamed("Fallback")?.let { parseBlocks(it, out) }
                }
            }
        }

        private fun nextNoteNumber(kind: String, id: String, text: String?): Int {
            val key = "$kind:$id"
            noteNumbers[key]?.let { return it }
            if (text == null) return 0
            val n = usedNotes.size + 1
            noteNumbers[key] = n
            usedNotes.add(key to text)
            return n
        }

        fun appendUsedNotes(blocks: MutableList<DocBlock>) {
            if (usedNotes.isEmpty()) return
            blocks.add(DocBlock.Rule)
            for ((i, entry) in usedNotes.withIndex()) {
                val text = entry.second
                blocks.add(
                    DocBlock.Paragraph(
                        runs = listOf(
                            DocRun("${i + 1}. ", InlineStyle(bold = true)),
                            DocRun(text),
                        ),
                        fontSizePt = 9.5f,
                    ),
                )
            }
        }

        private fun nextMarker(numId: Int, ilvl: Int, lvl: NumLevel?): String {
            val arr = counters.getOrPut(numId) { IntArray(9) { -1 } }
            val start = lvl?.start ?: 1
            if (arr[ilvl] < start - 1) arr[ilvl] = start - 1
            arr[ilvl]++
            for (k in ilvl + 1 until 9) {
                arr[k] = (numbering.level(numId, k)?.start ?: 1) - 1
            }
            val fmt = lvl?.numFmt?.lowercase() ?: "decimal"
            if (fmt == "bullet" || fmt == "none") {
                val t = lvl?.lvlText?.trim().orEmpty()
                return if (t.isNotEmpty() && t.length <= 2 && !t.contains('%')) t else BULLETS[ilvl % BULLETS.size]
            }
            val template = lvl?.lvlText
            if (!template.isNullOrBlank() && template.contains('%')) {
                return Regex("%([1-9])").replace(template) { m ->
                    val level = m.groupValues[1].toInt() - 1
                    val levelLvl = numbering.level(numId, level) ?: lvl
                    val value = if (arr[level] < 0) (levelLvl?.start ?: 1) else arr[level]
                    formatCounter(value, levelLvl?.numFmt ?: "decimal")
                }
            }
            val value = arr[ilvl]
            return when (fmt) {
                "lowerletter", "upperletter", "lowerroman", "upperroman" ->
                    formatCounter(value, fmt) + "."
                else -> "$value."
            }
        }

        private fun parseParagraphInto(p: Element, out: MutableList<DocBlock>) {
            val rawPPr = parsePPr(p.firstChildNamed("pPr"))
            val styleId = rawPPr.pStyle
            val pPr = mergePPr(styles.resolvePPr(styleId), rawPPr)
            val styleRPr = styles.resolveRPr(styleId)

            if (pPr.pageBreakBefore == true) out.add(DocBlock.PageBreak)

            val runs = ArrayList<DocRun>()
            val images = ArrayList<DocBlock.Image>()
            collectInline(p, styleRPr, null, runs, images)

            val align = when (pPr.align?.lowercase()) {
                "center" -> DocAlign.CENTER
                "right", "end" -> DocAlign.RIGHT
                "both", "distribute" -> DocAlign.JUSTIFY
                else -> DocAlign.LEFT
            }
            val numId = pPr.numId
            val ilvl = (pPr.ilvl ?: 0).coerceIn(0, 8)
            var marker: String? = null
            var indentLeftTwips = pPr.indentLeftTwips
            if (numId != null && numId != 0) {
                val lvl = numbering.level(numId, ilvl)
                marker = nextMarker(numId, ilvl, lvl)
                if (indentLeftTwips == null) indentLeftTwips = lvl?.indentLeftTwips
            }
            val indentLeftPx = (indentLeftTwips ?: 0).coerceAtLeast(0) / 15f
            val firstTwips = pPr.indentFirstTwips
            val hangingTwips = pPr.indentHangingTwips
            val firstPx = when {
                firstTwips != null -> firstTwips / 15f
                hangingTwips != null -> -hangingTwips / 15f
                else -> 0f
            }
            val quote = styles.isQuote(styleId) || pPr.borderLeft == true
            val headingLevel = if (marker == null) styles.headingLevel(styleId, pPr) else null

            if (headingLevel != null) {
                if (runs.isNotEmpty()) out.add(DocBlock.Heading(headingLevel, runs, align))
            } else if (runs.isNotEmpty() || marker != null) {
                out.add(
                    DocBlock.Paragraph(
                        runs = runs,
                        align = align,
                        indentLeftPx = indentLeftPx,
                        indentRightPx = (pPr.indentRightTwips ?: 0).coerceAtLeast(0) / 15f,
                        indentFirstPx = if (marker != null) 0f else firstPx,
                        marker = marker,
                        markerLevel = ilvl,
                        background = colorHex(pPr.background),
                        quote = quote,
                        spaceBeforePx = pPr.spaceBeforeTwips?.takeIf { it > 0 }?.div(15f),
                        spaceAfterPx = pPr.spaceAfterTwips?.takeIf { it > 0 }?.div(15f),
                    ),
                )
            }
            for (img in images) out.add(img)
        }

        private fun collectInline(
            parent: Element,
            baseRPr: RPr,
            link: String?,
            runs: MutableList<DocRun>,
            images: MutableList<DocBlock.Image>,
        ) {
            for (child in parent.childElements()) {
                when (child.localNameOrEmpty) {
                    "r" -> parseRun(child, baseRPr, link, runs, images)
                    "hyperlink" -> {
                        val rid = child.attr("id")
                        val url = rid?.let { rels[it] }?.takeIf { it.isNotBlank() }
                            ?: child.attr("anchor")?.let { "#$it" }
                        collectInline(child, baseRPr, url ?: link, runs, images)
                    }
                    "ins", "smartTag", "customXml", "moveTo", "bdo", "dir" ->
                        collectInline(child, baseRPr, link, runs, images)
                    "sdt" -> child.firstChildNamed("sdtContent")?.let { collectInline(it, baseRPr, link, runs, images) }
                    "fldSimple" -> {
                        val instr = child.attr("instr") ?: ""
                        val url = parseHyperlinkInstr(instr) ?: link
                        collectInline(child, baseRPr, url, runs, images)
                    }
                    "AlternateContent" -> {
                        val choice = child.firstChildNamed("Choice") ?: child.firstChildNamed("Fallback")
                        if (choice != null) collectInline(choice, baseRPr, link, runs, images)
                    }
                }
            }
        }

        private fun parseHyperlinkInstr(instr: String): String? {
            val m = Regex("HYPERLINK\\s+\"([^\"]+)\"").find(instr) ?: return null
            return m.groupValues[1]
        }

        private fun parseRun(
            r: Element,
            baseRPr: RPr,
            link: String?,
            runs: MutableList<DocRun>,
            images: MutableList<DocBlock.Image>,
        ) {
            val raw = parseRPr(r.firstChildNamed("rPr"))
            var rPr = mergeRPr(baseRPr, raw.copy(rStyle = null))
            raw.rStyle?.let { rPr = mergeRPr(rPr, styles.resolveRPr(it)) }
            if (rPr.hidden == true) return
            val style = toInlineStyle(rPr, link)
            val sb = StringBuilder()
            fun flush() {
                if (sb.isNotEmpty()) {
                    runs.add(DocRun(sb.toString(), style))
                    sb.setLength(0)
                }
            }
            for (c in r.childElements()) {
                when (c.localNameOrEmpty) {
                    "t" -> sb.append(c.textContentRaw())
                    "tab", "ptab" -> sb.append('\t')
                    "br", "cr" -> {
                        val type = c.attr("type")
                        if (type == "page") {
                            flush()
                            // Page breaks inside runs are rare; keep a newline placeholder.
                            runs.add(DocRun("\n", style))
                        } else sb.append('\n')
                    }
                    "noBreakHyphen" -> sb.append('-')
                    "softHyphen" -> {}
                    "sym" -> {
                        val code = c.attr("char")?.toIntOrNull(16)
                        if (code != null) sb.append(code.toChar())
                    }
                    "drawing" -> {
                        flush()
                        parseDrawing(c, images)
                    }
                    "pict" -> {
                        flush()
                        parsePict(c, images)
                    }
                    "footnoteReference" -> {
                        val id = c.attr("id")
                        val n = nextNoteNumber("fn", id.orEmpty(), id?.let { footnotes[it] })
                        if (n > 0) {
                            flush()
                            runs.add(DocRun(n.toString(), style.copy(superscript = true)))
                        }
                    }
                    "endnoteReference" -> {
                        val id = c.attr("id")
                        val n = nextNoteNumber("en", id.orEmpty(), id?.let { endnotes[it] })
                        if (n > 0) {
                            flush()
                            runs.add(DocRun(n.toString(), style.copy(superscript = true)))
                        }
                    }
                }
            }
            flush()
        }

        private fun toInlineStyle(rPr: RPr, link: String?): InlineStyle {
            val fam = rPr.fontFamily
            val isCode = fam != null && Regex("(?i)(courier|consolas|mono|menlo|inconsolata|lucida console|source code)").containsMatchIn(fam)
            val vert = rPr.vertAlign?.lowercase()
            return InlineStyle(
                bold = rPr.bold == true,
                italic = rPr.italic == true,
                underline = rPr.underline == true,
                strike = rPr.strike == true,
                superscript = vert == "superscript",
                subscript = vert == "subscript",
                code = isCode,
                caps = rPr.caps == true,
                color = colorHex(rPr.color),
                background = colorHex(rPr.highlight ?: rPr.shading),
                fontSizePt = rPr.sizeHalfPt?.let { it / 2f },
                fontFamily = fam,
                link = link,
            )
        }

        private fun parseDrawing(drawing: Element, images: MutableList<DocBlock.Image>) {
            val extent = drawing.firstDescendant("extent")
            val widthPx = extent?.attr("cx")?.toFloatOrNull()?.div(EMU_PER_PX)
            val heightPx = extent?.attr("cy")?.toFloatOrNull()?.div(EMU_PER_PX)
            val docPr = drawing.firstDescendant("docPr")
            val alt = docPr?.attr("descr")?.takeIf { it.isNotBlank() } ?: docPr?.attr("name").orEmpty()
            val rid = drawing.descendants("blip").firstNotNullOfOrNull { it.attr("embed") ?: it.attr("link") }
                ?: drawing.descendants("imagedata").firstNotNullOfOrNull { it.attr("id") }
                ?: return
            val img = loadImage(rid, widthPx, heightPx, alt) ?: return
            images.add(img)
        }

        private fun parsePict(pict: Element, images: MutableList<DocBlock.Image>) {
            val data = pict.firstDescendant("imagedata") ?: return
            val rid = data.attr("id") ?: return
            val shape = pict.firstDescendant("shape")
            val style = shape?.attr("style").orEmpty()
            val wPt = Regex("width:([0-9.]+)pt").find(style)?.groupValues?.get(1)?.toFloatOrNull()
            val hPt = Regex("height:([0-9.]+)pt").find(style)?.groupValues?.get(1)?.toFloatOrNull()
            val alt = data.attr("title") ?: data.attr("alt").orEmpty()
            val img = loadImage(rid, wPt?.let { it * 96f / 72f }, hPt?.let { it * 96f / 72f }, alt) ?: return
            images.add(img)
        }

        private fun loadImage(rid: String, widthPx: Float?, heightPx: Float?, alt: String): DocBlock.Image? {
            val target = rels[rid] ?: return null
            if (target.startsWith("http://", true) || target.startsWith("https://", true)) return null
            val path = resolveZipPath("word", target)
            val data = files[path] ?: return null
            val mime = mimeFromExtension(path)
            if (mime == "application/octet-stream") return null // EMF/WMF thumbnails are not renderable
            return DocBlock.Image(
                data = data,
                mime = mime,
                widthPx = widthPx?.takeIf { it > 1f && it < 4000f },
                heightPx = heightPx?.takeIf { it > 1f && it < 4000f },
                alt = alt,
            )
        }

        private fun parseTable(tbl: Element): DocBlock.Table {
            val tblPr = tbl.firstChildNamed("tblPr")
            val jc = tblPr?.firstChildNamed("jc")?.attr("val")
            val tableAlign = when (jc) {
                "center" -> DocAlign.CENTER
                "right", "end" -> DocAlign.RIGHT
                else -> DocAlign.LEFT
            }
            val gridCols = tbl.firstChildNamed("tblGrid")?.childrenNamed("gridCol")
            val widths = gridCols?.mapNotNull { it.attr("w")?.toFloatOrNull()?.takeIf { w -> w > 0f } } ?: emptyList()
            val rowsEl = tbl.childrenNamed("tr")
            val outRows = ArrayList<DocTableRow>()
            val active = HashMap<Int, CellSlot>()
            var headerRows = 0
            var seenNonHeader = false

            for (tr in rowsEl) {
                val trPr = tr.firstChildNamed("trPr")
                val header = trPr?.firstChildNamed("tblHeader") != null
                if (header && !seenNonHeader) headerRows++
                if (!header) seenNonHeader = true
                val slots = ArrayList<Pair<Int, CellSlot>>()
                var col = 0
                for (tc in tr.childrenNamed("tc")) {
                    val tcPr = tc.firstChildNamed("tcPr")
                    val gridSpan = tcPr?.firstChildNamed("gridSpan")?.attr("val")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    val vMergeEl = tcPr?.firstChildNamed("vMerge")
                    val vMerge = when {
                        vMergeEl == null -> ""
                        vMergeEl.attr("val") == "restart" -> "restart"
                        else -> "continue"
                    }
                    val bg = colorHex(tcPr?.firstChildNamed("shd")?.fillOrVal())
                    val vAlign = tcPr?.firstChildNamed("vAlign")?.attr("val")
                    // Skip columns held by an active merge restart only when this row has no matching continue cell.
                    if (vMerge != "continue") {
                        while (active.containsKey(col)) col++
                    }
                    if (vMerge == "continue" && active.containsKey(col)) {
                        val original = active[col]!!
                        original.rowSpan += 1
                        slots.add(col to CellSlot(emptyList(), gridSpan, null, null, null, rowSpan = 1, covered = true))
                        col += gridSpan
                        continue
                    }
                    val cellBlocks = ArrayList<DocBlock>()
                    parseBlocks(tc, cellBlocks)
                    val align = when (tcPr?.firstChildNamed("jc")?.attr("val")?.lowercase()) {
                        "center" -> DocAlign.CENTER
                        "right", "end" -> DocAlign.RIGHT
                        else -> null
                    }
                    val slot = CellSlot(cellBlocks, gridSpan, bg, vAlign, align)
                    if (vMerge == "restart") {
                        active[col] = slot
                    } else {
                        for (k in 0 until gridSpan) active.remove(col + k)
                    }
                    slots.add(col to slot)
                    col += gridSpan
                }
                outRows.add(buildRow(slots, header))
            }
            // Attach header flag to rows as well (renderer uses headerRows + row.header).
            return DocBlock.Table(
                rows = outRows,
                columnWidths = widths.map { it / 15f },
                headerRows = headerRows,
                align = tableAlign,
            )
        }

        private fun buildRow(slots: List<Pair<Int, CellSlot>>, header: Boolean): DocTableRow {
            val cells = ArrayList<DocTableCell>()
            var col = 0
            for ((c, slot) in slots.sortedBy { it.first }) {
                while (col < c) {
                    cells.add(DocTableCell(blocks = emptyList(), covered = true))
                    col++
                }
                cells.add(
                    DocTableCell(
                        blocks = slot.blocks,
                        colSpan = slot.colSpan,
                        rowSpan = slot.rowSpan,
                        background = slot.background,
                        align = slot.align,
                        valign = slot.valign,
                        covered = slot.covered,
                    ),
                )
                col = c + slot.colSpan
            }
            return DocTableRow(cells, header)
        }
    }

    private class CellSlot(
        val blocks: List<DocBlock>,
        val colSpan: Int,
        val background: String?,
        val valign: String?,
        val align: DocAlign?,
        var rowSpan: Int = 1,
        val covered: Boolean = false,
    )

    private fun Element.fillOrVal(): String? = attr("fill") ?: attr("val")

    // -----------------------------------------------------------------------
    // List counter formatting
    // -----------------------------------------------------------------------

    private fun formatCounter(value: Int, numFmt: String): String = when (numFmt.lowercase()) {
        "lowerletter" -> alpha(value, upper = false)
        "upperletter" -> alpha(value, upper = true)
        "lowerroman" -> roman(value).lowercase()
        "upperroman" -> roman(value)
        "decimalzero" -> if (value in 0..9) "0$value" else value.toString()
        "russianlower" -> value.toString()
        "russianupper" -> value.toString()
        "none" -> ""
        else -> value.toString()
    }

    private fun alpha(value: Int, upper: Boolean): String {
        if (value <= 0) return value.toString()
        var v = value
        val sb = StringBuilder()
        while (v > 0) {
            v--
            sb.insert(0, ('a' + (v % 26)))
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
        for ((n, sym) in pairs) {
            while (v >= n) {
                sb.append(sym)
                v -= n
            }
        }
        return sb.toString()
    }
}
