package pro.opencode.mobile.data

import org.w3c.dom.Element
import java.util.Base64
import kotlin.math.roundToInt

/**
 * OOXML PresentationML (.pptx/.ppsx) parser: slides in presentation order, theme colors,
 * absolute shape geometry (including group transforms and layout/master placeholder
 * inheritance), text formatting, bullets, tables and pictures. Produces an HTML deck.
 */
object PptxParser {
    private const val EMU_PER_PX = 9525f

    fun parse(bytes: ByteArray): SlideDeck {
        val files = DocZip.unzip(bytes)
        val presBytes = files["ppt/presentation.xml"]
            ?: throw IllegalArgumentException("Файл не является презентацией PPTX")
        val pres = DocXml.parse(presBytes) ?: throw IllegalArgumentException("Не удалось разобрать presentation.xml")
        val presRoot = pres.documentElement
        val rels = parseRels(files["ppt/_rels/presentation.xml.rels"])
        val sldSz = presRoot.firstChildNamed("sldSz")
        val slideW = (sldSz?.attr("cx")?.toFloatOrNull() ?: 12_192_000f) / EMU_PER_PX
        val slideH = (sldSz?.attr("cy")?.toFloatOrNull() ?: 6_858_000f) / EMU_PER_PX
        val theme = parseTheme(files)
        val colorParser = ColorResolver(theme)
        val slideRefs = presRoot.firstChildNamed("sldIdLst")?.childrenNamed("sldId").orEmpty()
        val slides = ArrayList<String>()
        for (sldId in slideRefs) {
            val rid = sldId.rAttr("id") ?: continue
            val target = rels[rid] ?: continue
            val path = resolveZipPath("ppt", target)
            val xml = files[path] ?: continue
            val dom = DocXml.parse(xml) ?: continue
            val slideDir = path.substringBeforeLast('/', "")
            val slideName = path.substringAfterLast('/')
            val slideRels = parseRels(files["$slideDir/_rels/$slideName.rels"])
            val ctx = SlideCtx(files, slideRels, slideDir, colorParser)
            val layoutShapes = loadLayoutPlaceholders(files, slideRels, slideDir, colorParser)
            val html = renderSlide(dom.documentElement, ctx, layoutShapes, slideW, slideH)
            slides.add(html)
        }
        if (slides.isEmpty()) throw IllegalArgumentException("В презентации нет слайдов")
        val title = files["docProps/core.xml"]?.let {
            DocXml.parse(it)?.documentElement?.firstDescendant("title")?.textContentRaw()?.trim()
        }?.takeIf { it.isNotEmpty() }
        return SlideDeck(slideW, slideH, slides, title)
    }

    fun deckHtml(deck: SlideDeck, dark: Boolean): String {
        val bg = if (dark) "#0b0c0e" else "#d8d3c8"
        val w = deck.widthPx.coerceIn(320f, 4000f)
        return buildString {
            append("<!doctype html><html><head><meta charset=\"utf-8\">")
            append("<meta name=\"viewport\" content=\"width=${w.roundToInt()}\">")
            append("<title>").append(HtmlEscape.text(deck.title.orEmpty())).append("</title><style>")
            append("*{box-sizing:border-box;}")
            append("html,body{margin:0;padding:0;background:$bg;}")
            append("body{padding:14px 0 28px;display:flex;flex-direction:column;align-items:center;gap:18px;")
            append("font-family:-apple-system,'Segoe UI',Roboto,'Noto Sans',Arial,sans-serif;}")
            append(".slide{position:relative;width:${w}px;height:${deck.heightPx}px;overflow:hidden;")
            append("box-shadow:0 3px 14px rgba(0,0,0,.35);flex:0 0 auto;background:#fff;color:#111;}")
            append(".snum{position:absolute;top:6px;right:8px;font-size:11px;color:#8a8d94;z-index:50;}")
            append(".tx{position:absolute;overflow:hidden;display:flex;}")
            append(".tx p{margin:0 0 .28em;line-height:1.15;}")
            append(".tx p:last-child{margin-bottom:0;}")
            append(".li{display:flex;gap:.4em;}.li .mk{flex:0 0 auto;}")
            append(".tbl{position:absolute;border-collapse:collapse;table-layout:fixed;font-size:14px;}")
            append(".tbl td{border:1px solid #888;padding:3px 6px;vertical-align:top;overflow:hidden;}")
            append(".pic{position:absolute;object-fit:contain;}")
            append("</style></head><body>")
            for ((i, slide) in deck.slides.withIndex()) {
                append("<div class=\"slide-wrap\">")
                append("<div class=\"snum\">${i + 1} / ${deck.slides.size}</div>")
                append(slide)
                append("</div>")
            }
            append("</body></html>")
        }
    }

    // -----------------------------------------------------------------------
    // Themes & colors
    // -----------------------------------------------------------------------

    private fun parseTheme(files: Map<String, ByteArray>): Map<String, String> {
        val out = HashMap<String, String>()
        val themeBytes = files["ppt/theme/theme1.xml"]
            ?: files.entries.firstOrNull { it.key.startsWith("ppt/theme/") && it.key.endsWith(".xml") }?.value
            ?: return out
        val root = DocXml.parse(themeBytes)?.documentElement ?: return out
        val scheme = root.firstDescendant("clrScheme") ?: return out
        for (c in scheme.childElements()) {
            val name = c.localNameOrEmpty
            val color = c.childElements().firstOrNull()
            if (color == null) continue
            val hex = when (color.localNameOrEmpty) {
                "srgbClr" -> color.attr("val")?.let { normalizeHex(it) }
                "sysClr" -> (color.attr("lastClr") ?: color.attr("val"))?.let { normalizeHex(it) }
                else -> null
            }
            if (hex != null) out[name] = hex
        }
        return out
    }

    private fun normalizeHex(v: String): String? {
        val s = v.trim().trimStart('#')
        return if (Regex("^[0-9a-fA-F]{6}$").matches(s)) "#${s.lowercase()}" else null
    }

    private class ColorResolver(private val theme: Map<String, String>) {
        fun parse(container: Element?): String? {
            if (container == null) return null
            val colorEl = findColor(container) ?: return null
            var hex = baseColor(colorEl) ?: return null
            for (mod in colorEl.childElements()) {
                val valPct = mod.attr("val")?.toDoubleOrNull()?.div(100000.0) ?: continue
                when (mod.localNameOrEmpty) {
                    "tint", "lumOff" -> hex = blend(hex, "#ffffff", valPct.coerceIn(0.0, 1.0))
                    "shade", "lumMod", "satMod" -> hex = blend(hex, "#000000", (1.0 - valPct).coerceIn(0.0, 1.0))
                }
            }
            return hex
        }

        private fun findColor(el: Element): Element? {
            for (c in el.childElements()) {
                if (c.localNameOrEmpty in COLOR_TAGS) return c
                val nested = findColor(c)
                if (nested != null) return nested
            }
            return null
        }

        private fun baseColor(el: Element): String? = when (el.localNameOrEmpty) {
            "srgbClr" -> el.attr("val")?.let { normalizeHex(it) }
            "sysClr" -> (el.attr("lastClr") ?: el.attr("val"))?.let { normalizeHex(it) }
            "schemeClr" -> {
                val name = el.attr("val") ?: return null
                val mapped = when (name) {
                    "tx1" -> "dk1"; "bg1" -> "lt1"; "tx2" -> "dk2"; "bg2" -> "lt2"
                    else -> name
                }
                theme[mapped] ?: theme[name] ?: when (mapped) {
                    "dk1" -> "#000000"; "lt1" -> "#ffffff"; "dk2" -> "#1f497d"; "lt2" -> "#eeece1"
                    "accent1" -> "#4f81bd"; "accent2" -> "#c0504d"; "accent3" -> "#9bbb59"
                    "accent4" -> "#8064a2"; "accent5" -> "#4bacc6"; "accent6" -> "#f79646"
                    "hlink" -> "#0000ff"; "folHlink" -> "#800080"
                    else -> null
                }
            }
            "prstClr" -> PRST_COLORS[el.attr("val")?.lowercase()]
            else -> null
        }

        private fun blend(a: String, b: String, ratio: Double): String {
            fun ch(hex: String, i: Int) = hex.substring(1 + i * 2, 3 + i * 2).toInt(16)
            val out = StringBuilder("#")
            for (i in 0..2) {
                val v = (ch(a, i) + (ch(b, i) - ch(a, i)) * ratio).roundToInt().coerceIn(0, 255)
                out.append("%02x".format(v))
            }
            return out.toString()
        }
    }

    private val COLOR_TAGS = setOf("srgbClr", "schemeClr", "sysClr", "prstClr")

    private val PRST_COLORS = mapOf(
        "black" to "#000000", "white" to "#ffffff", "red" to "#ff0000", "green" to "#008000",
        "blue" to "#0000ff", "yellow" to "#ffff00", "cyan" to "#00ffff", "magenta" to "#ff00ff",
        "gray" to "#808080", "grey" to "#808080", "darkgray" to "#a9a9a9", "lightgray" to "#d3d3d3",
        "orange" to "#ffa500", "purple" to "#800080", "navy" to "#000080", "teal" to "#008080",
    )

    // -----------------------------------------------------------------------
    // Layout / placeholder geometry
    // -----------------------------------------------------------------------

    private data class Box(val x: Float, val y: Float, val w: Float, val h: Float, val rot: Float = 0f)

    private class Placeholder(val key: String, val box: Box?, val bodyAnchor: String?, val insets: FloatArray?)

    private fun parseRels(bytes: ByteArray?): Map<String, String> {
        if (bytes == null) return emptyMap()
        val root = DocXml.parse(bytes)?.documentElement ?: return emptyMap()
        val out = HashMap<String, String>()
        for (rel in root.childrenNamed("Relationship")) {
            val id = rel.attr("Id") ?: continue
            val target = rel.attr("Target") ?: continue
            val type = rel.attr("Type").orEmpty()
            out[id] = target
            if (type.endsWith("/slideLayout") || type.endsWith("/slideMaster")) out["type:$type"] = target
        }
        return out
    }

    private fun readBox(xfrm: Element?): Box? {
        val off = xfrm?.firstChildNamed("off") ?: return null
        val ext = xfrm.firstChildNamed("ext") ?: return null
        val x = off.attr("x")?.toFloatOrNull() ?: return null
        val y = off.attr("y")?.toFloatOrNull() ?: return null
        val cx = ext.attr("cx")?.toFloatOrNull() ?: return null
        val cy = ext.attr("cy")?.toFloatOrNull() ?: return null
        val rot = (xfrm.attr("rot")?.toFloatOrNull() ?: 0f) / 60000f
        return Box(x / EMU_PER_PX, y / EMU_PER_PX, cx / EMU_PER_PX, cy / EMU_PER_PX, rot)
    }

    private fun parsePlaceholders(files: Map<String, ByteArray>, path: String, colorParser: ColorResolver): List<Placeholder> {
        val bytes = files[path] ?: return emptyList()
        val root = DocXml.parse(bytes)?.documentElement ?: return emptyList()
        val out = ArrayList<Placeholder>()
        val tree = root.firstDescendant("spTree") ?: return out
        for (sp in tree.childrenNamed("sp")) {
            val nv = sp.firstChildNamed("nvSpPr")
            val ph = nv?.firstChildNamed("nvPr")?.firstChildNamed("ph") ?: continue
            val idx = ph.attr("idx")
            val type = ph.attr("type")
            val key = if (idx != null) "idx:$idx" else "type:${type ?: "body"}"
            val box = readBox(sp.firstChildNamed("spPr")?.firstChildNamed("xfrm"))
                ?: sp.firstChildNamed("spPr")?.firstChildNamed("xfrm")?.let { readBox(it) }
            val bodyPr = sp.firstChildNamed("txBody")?.firstChildNamed("bodyPr")
            val anchor = bodyPr?.attr("anchor")
            val insets = bodyPr?.let { parseInsets(it) }
            out.add(Placeholder(key, box, anchor, insets))
            if (type != null && idx != null) out.add(Placeholder("type:$type", box, anchor, insets))
        }
        return out
    }

    private fun loadLayoutPlaceholders(
        files: Map<String, ByteArray>,
        slideRels: Map<String, String>,
        slideDir: String,
        colorParser: ColorResolver,
    ): List<Placeholder> {
        val layoutTarget = slideRels["type:http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout"]
            ?: slideRels.entries.firstOrNull { it.key.startsWith("type:") && it.key.endsWith("/slideLayout") }?.value
            ?: return emptyList()
        val layoutPath = resolveZipPath(slideDir, layoutTarget)
        val fromLayout = parsePlaceholders(files, layoutPath, colorParser)
        // Fall back to the master shapes for placeholders defined there.
        val layoutDir = layoutPath.substringBeforeLast('/', "")
        val layoutName = layoutPath.substringAfterLast('/')
        val layoutRels = parseRels(files["$layoutDir/_rels/$layoutName.rels"])
        val masterTarget = layoutRels.entries.firstOrNull { it.key.startsWith("type:") && it.key.endsWith("/slideMaster") }?.value
        if (masterTarget != null) {
            val masterPath = resolveZipPath(layoutDir, masterTarget)
            val fromMaster = parsePlaceholders(files, masterPath, colorParser)
            val have = fromLayout.map { it.key }.toSet()
            return fromLayout + fromMaster.filter { it.key !in have }
        }
        return fromLayout
    }

    private fun parseInsets(bodyPr: Element): FloatArray {
        val l = (bodyPr.attr("lIns")?.toFloatOrNull() ?: 91440f) / EMU_PER_PX
        val t = (bodyPr.attr("tIns")?.toFloatOrNull() ?: 45720f) / EMU_PER_PX
        val r = (bodyPr.attr("rIns")?.toFloatOrNull() ?: 91440f) / EMU_PER_PX
        val b = (bodyPr.attr("bIns")?.toFloatOrNull() ?: 45720f) / EMU_PER_PX
        return floatArrayOf(l.coerceIn(0f, 80f), t.coerceIn(0f, 80f), r.coerceIn(0f, 80f), b.coerceIn(0f, 80f))
    }

    // -----------------------------------------------------------------------
    // Slide rendering
    // -----------------------------------------------------------------------

    private class SlideCtx(
        val files: Map<String, ByteArray>,
        val rels: Map<String, String>,
        val slideDir: String,
        val colors: ColorResolver,
    )

    private fun renderSlide(
        root: Element,
        ctx: SlideCtx,
        layoutPh: List<Placeholder>,
        slideW: Float,
        slideH: Float,
    ): String {
        val cSld = root.firstChildNamed("cSld")
        val bgColor = cSld?.firstChildNamed("bg")?.let { bg ->
            ctx.colors.parse(bg.firstChildNamed("bgPr")) ?: ctx.colors.parse(bg.firstChildNamed("bgRef")) ?: "#ffffff"
        } ?: "#ffffff"
        val tree = cSld?.firstChildNamed("spTree") ?: return "<div class=\"slide\" style=\"background:$bgColor\"></div>"
        val sb = StringBuilder()
        sb.append("<div class=\"slide\" style=\"background:$bgColor\">")
        for (child in tree.childElements()) {
            when (child.localNameOrEmpty) {
                "sp", "pic", "graphicFrame", "grpSp", "cxnSp" ->
                    sb.append(renderNode(child, ctx, layoutPh, null, slideW, slideH))
            }
        }
        sb.append("</div>")
        return sb.toString()
    }

    /** [groupXf] maps child coordinates inside a group back to slide coordinates. */
    private data class GroupXf(val offX: Float, val offY: Float, val chOffX: Float, val chOffY: Float, val scaleX: Float, val scaleY: Float)

    private fun renderNode(
        node: Element,
        ctx: SlideCtx,
        layoutPh: List<Placeholder>,
        group: GroupXf?,
        slideW: Float,
        slideH: Float,
    ): String = when (node.localNameOrEmpty) {
        "sp" -> renderSp(node, ctx, layoutPh, group)
        "pic" -> renderPic(node, ctx, group)
        "graphicFrame" -> renderGraphicFrame(node, ctx, group)
        "grpSp" -> renderGroup(node, ctx, layoutPh, group, slideW, slideH)
        "cxnSp" -> renderLine(node, ctx, group)
        else -> ""
    }

    private fun renderGroup(node: Element, ctx: SlideCtx, layoutPh: List<Placeholder>, parent: GroupXf?, slideW: Float, slideH: Float): String {
        val xfrm = node.firstChildNamed("grpSpPr")?.firstChildNamed("xfrm")
        val off = xfrm?.firstChildNamed("off")
        val ext = xfrm?.firstChildNamed("ext")
        val chOff = xfrm?.firstChildNamed("chOff")
        val chExt = xfrm?.firstChildNamed("chExt")
        val ox = off?.attr("x")?.toFloatOrNull() ?: 0f
        val oy = off?.attr("y")?.toFloatOrNull() ?: 0f
        val cx = ext?.attr("cx")?.toFloatOrNull() ?: 0f
        val cy = ext?.attr("cy")?.toFloatOrNull() ?: 0f
        val cox = chOff?.attr("x")?.toFloatOrNull() ?: 0f
        val coy = chOff?.attr("y")?.toFloatOrNull() ?: 0f
        val ccx = chExt?.attr("cx")?.toFloatOrNull() ?: 0f
        val ccy = chExt?.attr("cy")?.toFloatOrNull() ?: 0f
        val sx = if (ccx > 0f) cx / ccx else 1f
        val sy = if (ccy > 0f) cy / ccy else 1f
        val xf = GroupXf(ox, oy, cox, coy, sx, sy)
        val merged = if (parent == null) xf else GroupXf(
            parent.offX + (xf.offX - parent.chOffX) * parent.scaleX,
            parent.offY + (xf.offY - parent.chOffY) * parent.scaleY,
            xf.chOffX,
            xf.chOffY,
            xf.scaleX * parent.scaleX,
            xf.scaleY * parent.scaleY,
        )
        val sb = StringBuilder()
        for (child in node.childElements()) {
            if (child.localNameOrEmpty in setOf("sp", "pic", "graphicFrame", "grpSp", "cxnSp")) {
                sb.append(renderNode(child, ctx, layoutPh, merged, slideW, slideH))
            }
        }
        return sb.toString()
    }

    private fun toSlideBox(box: Box, group: GroupXf?): Box {
        if (group == null) return box
        val x = group.offX + (box.x - group.chOffX) * group.scaleX
        val y = group.offY + (box.y - group.chOffY) * group.scaleY
        return Box(x, y, box.w * group.scaleX, box.h * group.scaleY, box.rot)
    }

    private fun boxStyle(box: Box): String {
        val style = StringBuilder()
        style.append("left:${fmtPx(box.x)};top:${fmtPx(box.y)};width:${fmtPx(box.w)};height:${fmtPx(box.h)};")
        if (box.rot != 0f) style.append("transform:rotate(${fmtPx(box.rot)}deg);transform-origin:center;")
        return style.toString()
    }

    private fun fmtPx(v: Float): String {
        val r = (v * 100f).roundToInt() / 100f
        return if (r == r.toInt().toFloat()) "${r.toInt()}px" else "${r}px"
    }

    private fun renderSp(node: Element, ctx: SlideCtx, layoutPh: List<Placeholder>, group: GroupXf?): String {
        val nv = node.firstChildNamed("nvSpPr")
        val ph = nv?.firstChildNamed("nvPr")?.firstChildNamed("ph")
        val spPr = node.firstChildNamed("spPr")
        val txBody = node.firstChildNamed("txBody")
        val explicitBox = readBox(spPr?.firstChildNamed("xfrm"))
            ?: readBox(node.firstChildNamed("xfrm"))
        val matchedPh: Placeholder? = if (ph != null) {
            val idx = ph.attr("idx")
            val type = ph.attr("type")
            layoutPh.firstOrNull { idx != null && it.key == "idx:$idx" }
                ?: layoutPh.firstOrNull { type != null && it.key == "type:$type" }
                ?: layoutPh.firstOrNull { it.key == (if (idx != null) "idx:$idx" else "type:${type ?: "body"}") }
        } else null
        val box = explicitBox ?: matchedPh?.box ?: placeholderFallback(ph)
        if (box == null) return ""
        val slideBox = toSlideBox(box, group)
        if (slideBox.w <= 0f || slideBox.h <= 0f) return ""
        if (txBody == null) {
            // Decorative shape with fill only.
            val fill = ctx.colors.parse(spPr?.firstChildNamed("solidFill"))
            val line = ctx.colors.parse(spPr?.firstChildNamed("ln"))
            if (fill == null && line == null) return ""
            return "<div style=\"position:absolute;${boxStyle(slideBox)}background:${fill ?: "transparent"};" +
                "border:1.5px solid ${line ?: "transparent"};border-radius:2px;\"></div>"
        }
        val bodyPr = txBody.firstChildNamed("bodyPr")
        val anchor = bodyPr?.attr("anchor") ?: matchedPh?.bodyAnchor ?: "t"
        val insets = bodyPr?.let { parseInsets(it) } ?: matchedPh?.insets ?: floatArrayOf(7.2f, 3.6f, 7.2f, 3.6f)
        val fill = ctx.colors.parse(spPr?.firstChildNamed("solidFill"))
        val line = ctx.colors.parse(spPr?.firstChildNamed("ln"))
        val content = renderTextBody(txBody, ctx)
        if (content.isBlank() && fill == null) return ""
        val justify = when (anchor) {
            "ctr" -> "center"
            "b" -> "flex-end"
            else -> "flex-start"
        }
        val css = StringBuilder()
        css.append("position:absolute;").append(boxStyle(slideBox))
        css.append("display:flex;flex-direction:column;justify-content:$justify;overflow:hidden;")
        css.append("padding:${fmtPx(insets[1])} ${fmtPx(insets[2])} ${fmtPx(insets[3])} ${fmtPx(insets[0])};")
        if (fill != null) css.append("background:$fill;")
        if (line != null) css.append("border:1.5px solid $line;")
        css.append("color:#111;")
        return "<div class=\"tx\" style=\"$css\">$content</div>"
    }

    private fun placeholderFallback(ph: Element?): Box? {
        if (ph == null) return null
        val type = ph.attr("type") ?: "body"
        return when (type) {
            "title", "ctrTitle" -> Box(60f, 34f, 1160f, 110f)
            "subTitle" -> Box(180f, 170f, 920f, 160f)
            "dt", "ftr", "sldNum" -> Box(60f, 640f, 600f, 36f)
            else -> Box(60f, 170f, 1160f, 420f)
        }
    }

    private fun renderTextBody(txBody: Element, ctx: SlideCtx): String {
        val sb = StringBuilder()
        val counters = IntArray(9)
        for (p in txBody.childrenNamed("p")) {
            val pPr = p.firstChildNamed("pPr")
            val lvl = pPr?.attr("lvl")?.toIntOrNull()?.coerceIn(0, 8) ?: 0
            val align = when (pPr?.attr("algn")) {
                "ctr" -> "center"
                "r" -> "right"
                "just" -> "justify"
                else -> "left"
            }
            val defRPr = pPr?.firstChildNamed("defRPr")
            val defSz = defRPr?.attr("sz")?.toFloatOrNull()
            val defColor = ctx.colors.parse(defRPr)
            val defBold = boolAttr(defRPr?.attr("b"))
            val marL = pPr?.attr("marL")?.toFloatOrNull()?.div(EMU_PER_PX)
            val indent = pPr?.attr("indent")?.toFloatOrNull()?.div(EMU_PER_PX)
            val runsHtml = StringBuilder()
            var hasContent = false
            for (c in p.childElements()) {
                when (c.localNameOrEmpty) {
                    "r" -> {
                        val rPr = c.firstChildNamed("rPr")
                        val t = c.firstChildNamed("t")?.textContentRaw().orEmpty()
                        if (t.isEmpty()) continue
                        hasContent = true
                        runsHtml.append(renderRun(t, rPr, ctx, defSz, defColor, defBold))
                    }
                    "fld" -> {
                        val rPr = c.firstChildNamed("rPr")
                        val t = c.firstChildNamed("t")?.textContentRaw().orEmpty()
                        if (t.isNotEmpty()) {
                            hasContent = true
                            runsHtml.append(renderRun(t, rPr, ctx, defSz, defColor, defBold))
                        }
                    }
                    "br" -> {
                        hasContent = true
                        runsHtml.append("<br>")
                    }
                }
            }
            if (!hasContent) {
                sb.append("<p style=\"text-align:$align;font-size:6px\">&nbsp;</p>")
                continue
            }
            val buNone = pPr?.firstChildNamed("buNone") != null
            val buChar = pPr?.firstChildNamed("buChar")?.attr("char")
            val buAuto = pPr?.firstChildNamed("buAutoNum")
            val buBlip = pPr?.firstChildNamed("buBlip") != null
            var marker: String? = null
            if (!buNone && buChar != null) marker = buChar
            else if (!buNone && buAuto != null) {
                val start = buAuto.attr("startAt")?.toIntOrNull() ?: 1
                if (counters[lvl] < start - 1) counters[lvl] = start - 1
                counters[lvl]++
                for (k in lvl + 1 until 9) counters[k] = 0
                val type = buAuto.attr("type").orEmpty()
                val numText = when {
                    type.contains("AlphaLc") -> alpha(counters[lvl], false)
                    type.contains("AlphaUc") -> alpha(counters[lvl], true)
                    type.contains("RomanLc") -> roman(counters[lvl]).lowercase()
                    type.contains("RomanUc") -> roman(counters[lvl])
                    else -> counters[lvl].toString()
                }
                marker = when {
                    type.endsWith("ParenBoth") -> "($numText)"
                    type.endsWith("ParenR") -> "$numText)"
                    type.endsWith("Period") -> "$numText."
                    type.endsWith("Plain") -> numText
                    else -> "$numText."
                }
            } else if (!buNone && buBlip) marker = "•"
            val baseIndent = marL ?: (lvl * 28f)
            val fontCss = if (defSz != null) "font-size:${fmtPx(defSz * 0.0133333f)};" else ""
            if (marker != null) {
                val mk = if (marker.length == 1 && marker[0].code in 0xF000..0xF0FF) "•" else marker
                sb.append("<div class=\"li\" style=\"padding-left:${fmtPx(baseIndent)};text-align:$align;$fontCss\">")
                sb.append("<span class=\"mk\">").append(HtmlEscape.text(mk)).append("</span><span class=\"txr\">")
                sb.append(runsHtml).append("</span></div>")
            } else {
                val pad = baseIndent + if (indent != null && indent < 0f) indent else 0f
                sb.append("<p style=\"padding-left:${fmtPx(pad.coerceAtLeast(0f))};text-align:$align;$fontCss\">")
                sb.append(runsHtml).append("</p>")
            }
        }
        return sb.toString()
    }

    private fun renderRun(
        text: String,
        rPr: Element?,
        ctx: SlideCtx,
        defSz: Float?,
        defColor: String?,
        defBold: Boolean,
    ): String {
        val css = StringBuilder()
        val sz = rPr?.attr("sz")?.toFloatOrNull() ?: defSz
        if (sz != null && sz > 0f) css.append("font-size:${fmtPx(sz * 0.0133333f)};")
        val bold = rPr?.attr("b")?.let { boolAttr(it) } ?: defBold
        if (bold) css.append("font-weight:700;")
        val italic = boolAttr(rPr?.attr("i"))
        if (italic) css.append("font-style:italic;")
        val underlineAttr = rPr?.attr("u")
        if (underlineAttr != null && underlineAttr != "none") css.append("text-decoration:underline;")
        val strikeAttr = rPr?.attr("strike")
        if (strikeAttr != null && strikeAttr != "noStrike") css.append("text-decoration:line-through;")
        val baseline = rPr?.attr("baseline")?.toIntOrNull() ?: 0
        if (baseline > 0) css.append("vertical-align:super;font-size:.75em;")
        if (baseline < 0) css.append("vertical-align:sub;font-size:.75em;")
        val color = ctx.colors.parse(rPr) ?: defColor
        if (color != null) css.append("color:$color;")
        val face = rPr?.firstChildNamed("latin")?.attr("typeface")?.takeIf { it.isNotBlank() && !it.startsWith("+") }
        if (face != null) {
            val safe = face.replace("\"", "").replace("'", "").replace(";", "").replace("<", "").replace(">", "")
            css.append("font-family:'$safe',sans-serif;")
        }
        val safe = HtmlEscape.text(text).replace("\n", "<br>")
        return if (css.isEmpty()) safe else "<span style=\"$css\">$safe</span>"
    }

    private fun boolAttr(value: String?): Boolean {
        if (value == null) return false
        val v = value.trim().lowercase()
        return v != "" && v != "0" && v != "false" && v != "none"
    }

    private fun renderPic(node: Element, ctx: SlideCtx, group: GroupXf?): String {
        val box = toSlideBox(readBox(node.firstChildNamed("spPr")?.firstChildNamed("xfrm")) ?: return "", group)
        val blip = node.firstChildNamed("blipFill")?.firstChildNamed("blip") ?: return ""
        val rid = blip.attr("embed") ?: blip.attr("link") ?: return ""
        val target = ctx.rels[rid] ?: return ""
        val path = if (target.startsWith("http", true)) return "" else resolveZipPath(ctx.slideDir, target)
        val data = ctx.files[path] ?: return ""
        val mime = mimeFromExtension(path)
        if (mime == "application/octet-stream") return ""
        val b64 = Base64.getEncoder().encodeToString(data)
        return "<img class=\"pic\" src=\"data:$mime;base64,$b64\" alt=\"\" style=\"${boxStyle(box)}\">"
    }

    private fun renderLine(node: Element, ctx: SlideCtx, group: GroupXf?): String {
        val box = toSlideBox(readBox(node.firstChildNamed("spPr")?.firstChildNamed("xfrm")) ?: return "", group)
        val line = ctx.colors.parse(node.firstChildNamed("spPr")?.firstChildNamed("ln")) ?: "#888888"
        val w = if (box.w < 2f) "2px" else fmtPx(box.w)
        val h = if (box.h < 2f) "2px" else fmtPx(box.h)
        return "<div style=\"position:absolute;left:${fmtPx(box.x)};top:${fmtPx(box.y)};width:$w;height:$h;border-radius:1px;background:$line;\"></div>"
    }

    private fun renderGraphicFrame(node: Element, ctx: SlideCtx, group: GroupXf?): String {
        val box = toSlideBox(readBox(node.firstChildNamed("xfrm")) ?: return "", group)
        val tbl = node.firstDescendant("tbl") ?: return ""
        val gridCols = tbl.firstChildNamed("tblGrid")?.childrenNamed("gridCol").orEmpty()
        val widths = gridCols.mapNotNull { it.attr("w")?.toFloatOrNull()?.div(EMU_PER_PX) }
        val sb = StringBuilder()
        sb.append("<table class=\"tbl\" style=\"left:${fmtPx(box.x)};top:${fmtPx(box.y)};width:${fmtPx(box.w)};\">")
        if (widths.isNotEmpty()) {
            sb.append("<colgroup>")
            widths.forEach { sb.append("<col style=\"width:${fmtPx(it)}\">") }
            sb.append("</colgroup>")
        }
        for (tr in tbl.childrenNamed("tr")) {
            val h = tr.attr("h")?.toFloatOrNull()?.div(EMU_PER_PX)
            sb.append("<tr").append(h?.let { " style=\"height:${fmtPx(it)}\"" } ?: "").append(">")
            for (tc in tr.childrenNamed("tc")) {
                val covered = tc.attr("hMerge") == "1" || tc.attr("vMerge") == "1"
                if (covered) continue
                sb.append("<td")
                val gridSpan = tc.attr("gridSpan")?.toIntOrNull()
                if (gridSpan != null && gridSpan > 1) sb.append(" colspan=\"$gridSpan\"")
                val rowSpan = tc.attr("rowSpan")?.toIntOrNull()
                if (rowSpan != null && rowSpan > 1) sb.append(" rowspan=\"$rowSpan\"")
                val fill = ctx.colors.parse(tc.firstChildNamed("tcPr"))
                if (fill != null) sb.append(" style=\"background:$fill\"")
                sb.append(">")
                val txBody = tc.firstChildNamed("txBody")
                if (txBody != null) sb.append(renderTextBody(txBody, ctx))
                sb.append("</td>")
            }
            sb.append("</tr>")
        }
        sb.append("</table>")
        return sb.toString()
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
}
