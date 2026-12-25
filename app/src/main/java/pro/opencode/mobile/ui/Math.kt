package pro.opencode.mobile.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------------------------------------------------------------------------
// Inline formulas: compact Unicode rendering inside regular text
// ---------------------------------------------------------------------------

private val greekCommands = mapOf(
    "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ", "epsilon" to "ε", "varepsilon" to "ε",
    "zeta" to "ζ", "eta" to "η", "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ",
    "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ", "pi" to "π", "rho" to "ρ", "sigma" to "σ",
    "tau" to "τ", "upsilon" to "υ", "phi" to "φ", "varphi" to "φ", "chi" to "χ", "psi" to "ψ", "omega" to "ω",
    "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ", "Xi" to "Ξ", "Pi" to "Π",
    "Sigma" to "Σ", "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
)

private val mathSymbols = mapOf(
    "cdot" to "·", "times" to "×", "div" to "÷", "pm" to "±", "mp" to "∓", "le" to "≤", "leq" to "≤",
    "ge" to "≥", "geq" to "≥", "ne" to "≠", "neq" to "≠", "approx" to "≈", "equiv" to "≡", "sim" to "∼",
    "infty" to "∞", "to" to "→", "rightarrow" to "→", "leftarrow" to "←", "leftrightarrow" to "↔",
    "Rightarrow" to "⇒", "Leftarrow" to "⇐", "sum" to "∑", "prod" to "∏", "int" to "∫", "oint" to "∮",
    "partial" to "∂", "nabla" to "∇", "in" to "∈", "notin" to "∉", "subset" to "⊂", "subseteq" to "⊆",
    "supset" to "⊃", "cup" to "∪", "cap" to "∩", "forall" to "∀", "exists" to "∃", "emptyset" to "∅",
    "ldots" to "…", "cdots" to "⋯", "dots" to "…", "equiv" to "≡", "propto" to "∝", "angle" to "∠",
    "degree" to "°", "circ" to "∘", "perp" to "⊥", "parallel" to "∥", "hbar" to "ℏ", "ell" to "ℓ",
    "langle" to "⟨", "rangle" to "⟩", "lceil" to "⌈", "rceil" to "⌉", "lfloor" to "⌊", "rfloor" to "⌋",
)

private val superscriptMap = mapOf(
    '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴', '5' to '⁵', '6' to '⁶', '7' to '⁷',
    '8' to '⁸', '9' to '⁹', '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾', 'n' to 'ⁿ',
    'i' to 'ⁱ', 'x' to 'ˣ', 'a' to 'ᵃ', 'b' to 'ᵇ', 'c' to 'ᶜ', 'd' to 'ᵈ', 'e' to 'ᵉ', 'k' to 'ᵏ',
    'm' to 'ᵐ', 't' to 'ᵗ', 'y' to 'ʸ',
)

private val subscriptMap = mapOf(
    '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄', '5' to '₅', '6' to '₆', '7' to '₇',
    '8' to '₈', '9' to '₉', '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
    'a' to 'ₐ', 'e' to 'ₑ', 'h' to 'ₕ', 'i' to 'ᵢ', 'j' to 'ⱼ', 'k' to 'ₖ', 'l' to 'ₗ', 'm' to 'ₘ',
    'n' to 'ₙ', 'o' to 'ₒ', 'p' to 'ₚ', 'r' to 'ᵣ', 's' to 'ₛ', 't' to 'ₜ', 'u' to 'ᵤ', 'v' to 'ᵥ',
    'x' to 'ₓ',
)

private fun mapScript(s: String, map: Map<Char, Char>): String =
    s.map { map[it] ?: it }.joinToString("")

private fun readBraced(s: String, start: Int): Pair<String, Int> {
    if (start >= s.length || s[start] != '{') return "" to start
    var depth = 0
    val sb = StringBuilder()
    var i = start
    while (i < s.length) {
        val c = s[i]
        if (c == '{') {
            depth++
            if (depth > 1) sb.append(c)
        } else if (c == '}') {
            depth--
            if (depth == 0) return sb.toString() to (i + 1)
            sb.append(c)
        } else sb.append(c)
        i++
    }
    return sb.toString() to i
}

/** Converts a LaTeX-ish formula into readable Unicode for inline use in text. */
private val mathDelimiterRegex = Regex("\\\\(left|right)\\s*")
private val mathCommandRegex = Regex("\\\\([A-Za-z]+)")
private val mathBracedScriptRegex = Regex("([\\^_])\\{([^{}]*)\\}")
private val mathBareScriptRegex = Regex("([\\^_])([A-Za-z0-9+\\-])")
private val mathSpacesRegex = Regex("\\s+")

fun mathToUnicode(latex: String): String {
    var s = latex.trim()
    // \frac{a}{b}
    var guard = 0
    while (guard++ < 50) {
        val idx = s.indexOf("\\frac")
        if (idx < 0) break
        var j = idx + 5
        while (j < s.length && s[j] == ' ') j++
        val (a, afterA) = readBraced(s, j)
        if (afterA == j) { s = s.removeRange(idx, idx + 5); continue }
        j = afterA
        while (j < s.length && s[j] == ' ') j++
        val (b, afterB) = readBraced(s, j)
        if (afterB == j) { s = s.replaceRange(idx, afterA, "($a)/") ; continue }
        val simpleA = if (a.length <= 1) a else "($a)"
        val simpleB = if (b.length <= 1) b else "($b)"
        s = s.replaceRange(idx, afterB, "$simpleA/$simpleB")
    }
    // \sqrt{x} -> √(x)
    guard = 0
    while (guard++ < 50) {
        val idx = s.indexOf("\\sqrt")
        if (idx < 0) break
        var j = idx + 5
        while (j < s.length && s[j] == ' ') j++
        val (a, after) = readBraced(s, j)
        s = s.replaceRange(idx, after, "√(" + mathToUnicode(a) + ")")
    }
    // \text{...}, \mathrm{...}, \mathbf{...}
    for (cmd in listOf("\\text", "\\mathrm", "\\mathbf", "\\mathit", "\\operatorname", "\\mathbb")) {
        guard = 0
        while (guard++ < 40) {
            val idx = s.indexOf(cmd)
            if (idx < 0) break
            var j = idx + cmd.length
            while (j < s.length && s[j] == ' ') j++
            val (a, after) = readBraced(s, j)
            s = s.replaceRange(idx, after, a)
        }
    }
    // \left / \right delimiters
    s = mathDelimiterRegex.replace(s, "")
    // Spacing commands
    s = s.replace("\\quad", "  ").replace("\\qquad", "   ").replace("\\,", " ").replace("\\;", " ")
        .replace("\\:", " ").replace("\\!", "")
    // Command symbols
    val cmdRegex = mathCommandRegex
    s = cmdRegex.replace(s) { m ->
        val name = m.groupValues[1]
        greekCommands[name] ?: mathSymbols[name] ?: name
    }
    s = s.replace("\\\\", " ").replace("\\{", "{").replace("\\}", "}").replace("\\%", "%")
    // Superscripts and subscripts
    guard = 0
    while (guard++ < 100) {
        val m = mathBracedScriptRegex.find(s) ?: break
        val mapped = mapScript(m.groupValues[2], if (m.groupValues[1] == "^") superscriptMap else subscriptMap)
        s = s.replaceRange(m.range, mapped)
    }
    guard = 0
    while (guard++ < 100) {
        val m = mathBareScriptRegex.find(s) ?: break
        val ch = m.groupValues[2].first()
        val mapped = if (m.groupValues[1] == "^") superscriptMap[ch] else subscriptMap[ch]
        if (mapped == null) {
            s = s.replaceRange(m.range, m.groupValues[1] + m.groupValues[2])
            break
        }
        s = s.replaceRange(m.range, mapped.toString())
    }
    s = s.replace("{", "").replace("}", "")
    return s.replace(mathSpacesRegex, " ").trim()
}

// ---------------------------------------------------------------------------
// Block formulas: native layout for fractions, roots, scripts, big operators
// ---------------------------------------------------------------------------

sealed interface MathNode {
    data class Text(val text: String, val italic: Boolean = false) : MathNode
    data class Row(val children: List<MathNode>) : MathNode
    data class Frac(val num: MathNode, val den: MathNode) : MathNode
    data class Sqrt(val index: MathNode?, val body: MathNode) : MathNode
    data class Script(val base: MathNode, val sup: MathNode?, val sub: MathNode?) : MathNode
    data class Space(val em: Float) : MathNode
    data class BigOp(val symbol: String, val sub: MathNode?, val sup: MathNode?) : MathNode
}

private class MathParser(private val src: String) {
    private var pos = 0

    fun parse(): List<MathNode> {
        val rows = ArrayList<MathNode>()
        while (pos < src.length) {
            rows.add(parseRow())
            if (pos < src.length && src.startsWith("\\\\", pos)) pos += 2
            else if (pos < src.length) pos++
        }
        return rows
    }

    private fun parseRow(): MathNode {
        val out = ArrayList<MathNode>()
        while (pos < src.length) {
            val c = src[pos]
            if (c == '}' || src.startsWith("\\\\", pos)) break
            if (c == '&') { out.add(MathNode.Space(0.6f)); pos++; continue }
            if (c.isWhitespace()) { pos++; continue }
            when (c) {
                '{' -> { pos++; out.add(parseRow()); if (pos < src.length && src[pos] == '}') pos++ }
                '^', '_' -> {
                    pos++
                    val arg = parseArg()
                    val prev = out.removeLastOrNull() ?: MathNode.Text("")
                    if (prev is MathNode.Script) {
                        out.add(if (c == '^') prev.copy(sup = arg) else prev.copy(sub = arg))
                    } else {
                        out.add(if (c == '^') MathNode.Script(prev, arg, null) else MathNode.Script(prev, null, arg))
                    }
                }
                '\\' -> parseCommand()?.let { out.add(it) }
                else -> {
                    val sb = StringBuilder()
                    while (pos < src.length) {
                        val ch = src[pos]
                        if (ch.isWhitespace() || ch in "{}^_&\\") break
                        sb.append(ch); pos++
                    }
                    if (sb.isNotEmpty()) out.add(MathNode.Text(sb.toString()))
                }
            }
        }
        return if (out.size == 1) out[0] else MathNode.Row(out)
    }

    private fun parseArg(): MathNode {
        while (pos < src.length && src[pos].isWhitespace()) pos++
        if (pos >= src.length) return MathNode.Text("")
        if (src[pos] == '{') {
            pos++
            val r = parseRow()
            if (pos < src.length && src[pos] == '}') pos++
            return r
        }
        if (src[pos] == '\\') return parseCommand() ?: MathNode.Text("")
        val c = src[pos]; pos++
        return MathNode.Text(c.toString())
    }

    private fun readCommandName(): String {
        pos++ // backslash
        if (pos >= src.length) return ""
        if (!src[pos].isLetter()) {
            val c = src[pos]; pos++
            return c.toString()
        }
        val sb = StringBuilder()
        while (pos < src.length && src[pos].isLetter()) { sb.append(src[pos]); pos++ }
        return sb.toString()
    }

    private fun parseRawGroup(): String {
        while (pos < src.length && src[pos].isWhitespace()) pos++
        if (pos >= src.length) return ""
        if (src[pos] == '{') {
            var depth = 0
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                if (c == '{') { depth++; if (depth > 1) sb.append(c) }
                else if (c == '}') { depth--; if (depth == 0) break; sb.append(c) }
                else sb.append(c)
            }
            return sb.toString()
        }
        return src[pos++].toString()
    }

    private fun parseCommand(): MathNode? {
        val name = readCommandName()
        return when (name) {
            "frac", "dfrac", "tfrac" -> MathNode.Frac(parseArg(), parseArg())
            "sqrt" -> {
                while (pos < src.length && src[pos].isWhitespace()) pos++
                var index: MathNode? = null
                if (pos < src.length && src[pos] == '[') {
                    val end = src.indexOf(']', pos)
                    if (end > pos) {
                        val raw = src.substring(pos + 1, end)
                        index = MathParser(raw).parseRowAll()
                        pos = end + 1
                    }
                }
                MathNode.Sqrt(index, parseArg())
            }
            "text", "mathrm", "mathbf", "mathit", "operatorname", "mathbb", "mathcal" -> MathNode.Text(parseRawGroup())
            "left", "right", "big", "Big", "bigg", "Bigg" -> {
                while (pos < src.length && src[pos].isWhitespace()) pos++
                if (pos < src.length) {
                    if (src[pos] == '\\') { val n = readCommandName(); if (n !in setOf("langle", "rangle", "lceil", "rceil", "lfloor", "rfloor", "{", "}")) return null }
                    else { val c = src[pos++]; if (c != '.') return MathNode.Text(c.toString()) }
                }
                null
            }
            "begin", "end" -> { parseRawGroup(); null }
            "sum", "prod", "int", "oint", "lim", "bigcup", "bigcap" -> {
                val sym = when (name) {
                    "sum" -> "∑"; "prod" -> "∏"; "int" -> "∫"; "oint" -> "∮"; "lim" -> "lim"
                    "bigcup" -> "⋃"; "bigcap" -> "⋂"; else -> name
                }
                var sub: MathNode? = null
                var sup: MathNode? = null
                while (pos < src.length) {
                    while (pos < src.length && src[pos].isWhitespace()) pos++
                    if (pos < src.length && src[pos] == '_') { pos++; sub = parseArg() }
                    else if (pos < src.length && src[pos] == '^') { pos++; sup = parseArg() }
                    else break
                }
                MathNode.BigOp(sym, sub, sup)
            }
            ",", ";", ":", " ", "quad", "qquad" -> MathNode.Space(if (name == "qquad") 2f else if (name == "quad") 1f else 0.3f)
            "!", "" -> null
            else -> MathNode.Text(greekCommands[name] ?: mathSymbols[name] ?: name)
        }
    }

    fun parseRowAll(): MathNode {
        val out = ArrayList<MathNode>()
        while (pos < src.length) {
            val before = pos
            out.add(parseRow())
            if (pos == before) pos++
        }
        return if (out.size == 1) out[0] else MathNode.Row(out)
    }
}

private class MathLayout(
    val width: Float,
    val height: Float,
    val baseline: Float,
    val draw: (Canvas, Float, Float) -> Unit,
)

private fun textLayout(text: String, sizePx: Float, color: Int, italic: Boolean = false): MathLayout {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = sizePx * if (italic) 1f else 1f
        typeface = Typeface.create(Typeface.SERIF, if (italic) Typeface.ITALIC else Typeface.NORMAL)
    }
    val w = paint.measureText(text)
    val fm = paint.fontMetrics
    val h = (fm.descent - fm.ascent).coerceAtLeast(sizePx)
    val base = -fm.ascent
    return MathLayout(w, h, base) { canvas, x, y -> canvas.drawText(text, x, y + base, paint) }
}

private fun layoutMath(node: MathNode, sizePx: Float, color: Int): MathLayout = when (node) {
    is MathNode.Text -> textLayout(node.text, sizePx, color, italic = node.italic || (node.text.length == 1 && node.text[0].isLetter()))
    is MathNode.Space -> MathLayout(sizePx * node.em, sizePx * 0.2f, sizePx * 0.15f) { _, _, _ -> }
    is MathNode.Row -> {
        val children = node.children.map { layoutMath(it, sizePx, color) }
        val baseline = children.maxOfOrNull { it.baseline } ?: 0f
        val below = children.maxOfOrNull { it.height - it.baseline } ?: 0f
        val width = children.sumOf { it.width.toDouble() }.toFloat()
        MathLayout(width, baseline + below, baseline) { canvas, x, y ->
            var cx = x
            for (c in children) {
                c.draw(canvas, cx, y + baseline - c.baseline)
                cx += c.width
            }
        }
    }
    is MathNode.Frac -> {
        val small = sizePx * 0.9f
        val num = layoutMath(node.num, small, color)
        val den = layoutMath(node.den, small, color)
        val gap = sizePx * 0.14f
        val bar = (sizePx * 0.06f).coerceAtLeast(1f)
        val pad = sizePx * 0.14f
        val width = maxOf(num.width, den.width) + pad * 2
        val height = num.height + gap + bar + gap + den.height
        val baseline = num.height + gap + bar / 2f
        MathLayout(width, height, baseline) { canvas, x, y ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; strokeWidth = bar }
            num.draw(canvas, x + (width - num.width) / 2f, y)
            canvas.drawLine(x + pad * 0.5f, y + num.height + gap + bar / 2f, x + width - pad * 0.5f, y + num.height + gap + bar / 2f, paint)
            den.draw(canvas, x + (width - den.width) / 2f, y + num.height + gap + bar + gap)
        }
    }
    is MathNode.Sqrt -> {
        val body = layoutMath(node.body, sizePx, color)
        val pad = sizePx * 0.10f
        val radicalW = sizePx * 0.52f
        val width = radicalW + body.width + pad * 2f
        val height = body.height + pad * 2f
        val baseline = body.baseline + pad
        MathLayout(width, height, baseline) { canvas, x, y ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color; style = Paint.Style.STROKE; strokeWidth = (sizePx * 0.055f).coerceAtLeast(1.2f)
                strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            }
            val path = Path()
            val top = y + pad
            val bottom = y + height - pad
            val mid = y + height * 0.62f
            path.moveTo(x + radicalW * 0.05f, mid)
            path.lineTo(x + radicalW * 0.28f, mid - sizePx * 0.08f)
            path.lineTo(x + radicalW * 0.55f, bottom)
            path.lineTo(x + radicalW, top)
            path.lineTo(x + width - pad, top)
            canvas.drawPath(path, paint)
            body.draw(canvas, x + radicalW + pad * 0.4f, top + pad)
        }
    }
    is MathNode.Script -> {
        val base = layoutMath(node.base, sizePx, color)
        val small = sizePx * 0.68f
        val sup = node.sup?.let { layoutMath(it, small, color) }
        val sub = node.sub?.let { layoutMath(it, small, color) }
        val scriptW = maxOf(sup?.width ?: 0f, sub?.width ?: 0f)
        val width = base.width + (if (scriptW > 0f) scriptW + sizePx * 0.04f else 0f)
        val supShift = sizePx * 0.42f
        val subShift = sizePx * 0.20f
        val supTop = sup?.let { base.baseline - supShift - it.height } ?: base.height
        val subTop = sub?.let { base.baseline + subShift } ?: 0f
        val topPad = minOf(0f, supTop)
        val bottom = maxOf(base.height, (sub?.let { subTop + it.height } ?: 0f))
        val height = bottom - topPad
        val baseline = base.baseline - topPad
        MathLayout(width, height, baseline) { canvas, x, y ->
            base.draw(canvas, x, y - topPad)
            sup?.draw(canvas, x + base.width + sizePx * 0.02f, y + supTop - topPad)
            sub?.draw(canvas, x + base.width + sizePx * 0.02f, y + subTop - topPad)
        }
    }
    is MathNode.BigOp -> {
        val sym = textLayout(node.symbol, sizePx * 1.35f, color)
        val small = sizePx * 0.68f
        val sup = node.sup?.let { layoutMath(it, small, color) }
        val sub = node.sub?.let { layoutMath(it, small, color) }
        val rightW = maxOf(sup?.width ?: 0f, sub?.width ?: 0f) + sizePx * 0.05f
        val width = sym.width + (if (rightW > 0f) rightW else 0f)
        val topPad = sup?.let { it.height * 0.8f } ?: 0f
        val height = sym.height + topPad + (sub?.height?.times(0.9f) ?: 0f)
        val baseline = topPad + sym.baseline
        MathLayout(width, height, baseline) { canvas, x, y ->
            sym.draw(canvas, x, y + topPad)
            sup?.draw(canvas, x + sym.width + sizePx * 0.05f, y)
            sub?.draw(canvas, x + sym.width + sizePx * 0.05f, y + topPad + sym.height - sizePx * 0.15f)
        }
    }
}

private class BlockMathLayout(val width: Float, val height: Float, val draw: (Canvas) -> Unit)

private fun buildBlockMath(latex: String, sizePx: Float, color: Int): BlockMathLayout {
    val rows = MathParser(latex).parse()
    val layouts = rows.map { layoutMath(it, sizePx, color) }
    val gap = sizePx * 0.45f
    val width = layouts.maxOfOrNull { it.width } ?: 0f
    val height = layouts.sumOf { it.height.toDouble() }.toFloat() + gap * (layouts.size - 1).coerceAtLeast(0)
    return BlockMathLayout(width, height) { canvas ->
        var y = 0f
        for (l in layouts) {
            val x = (width - l.width) / 2f
            l.draw(canvas, x, y)
            y += l.height + gap
        }
    }
}

/** Renders a display formula ($$…$$ or \[…\]) with a native layout: fractions, roots, scripts. */
@Composable
fun MathBlock(latex: String, color: Color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface) {
    val density = LocalDensity.current
    val sizePx = with(density) { 17.sp.toPx() }
    val colorArgb = color.toArgb()
    val layout = remember(latex, sizePx, colorArgb) {
        runCatching { buildBlockMath(latex, sizePx, colorArgb) }.getOrNull()
    }
    if (layout == null || layout.width <= 0f || layout.height <= 0f) return
    Box(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        androidx.compose.foundation.Canvas(
            modifier = Modifier
                .padding(vertical = 4.dp)
                .size(with(density) { layout.width.toDp() }, with(density) { layout.height.toDp() })
        ) {
            drawIntoCanvas { canvas -> layout.draw(canvas.nativeCanvas) }
        }
    }
}
