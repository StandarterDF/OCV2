package pro.opencode.mobile.data

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.EntityResolver
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/** Small DOM helpers shared by OOXML / OpenDocument parsers. Namespace-agnostic: matches by local name. */
internal object DocXml {
    fun parse(bytes: ByteArray): Document? = runCatching {
        val f = DocumentBuilderFactory.newInstance()
        f.isNamespaceAware = true
        f.isExpandEntityReferences = false
        runCatching { f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { f.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { f.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        val b = f.newDocumentBuilder()
        b.setEntityResolver(EntityResolver { _, _ -> InputSource(ByteArrayInputStream(ByteArray(0))) })
        b.parse(ByteArrayInputStream(bytes))
    }.getOrNull()
}

internal val Node.localNameOrEmpty: String
    get() = (localName ?: nodeName ?: "").substringAfter(':')

internal fun Node.childElements(): List<Element> {
    val out = ArrayList<Element>()
    var n = firstChild
    while (n != null) {
        if (n is Element) out.add(n)
        n = n.nextSibling
    }
    return out
}

internal fun Element.childrenNamed(name: String): List<Element> =
    childElements().filter { it.localNameOrEmpty == name }

internal fun Element.firstChildNamed(name: String): Element? =
    childElements().firstOrNull { it.localNameOrEmpty == name }

/**
 * Relationship attribute (`r:id`, `r:embed`, ...). Unlike [attr] this never matches
 * an unqualified attribute with the same local name, e.g. `<p:sldId id="256" r:id="rId1"/>`.
 */
internal fun Element.rAttr(name: String): String? {
    val attrs = attributes
    for (i in 0 until attrs.length) {
        val a = attrs.item(i) ?: continue
        val node = a.nodeName ?: ""
        val local = a.localName ?: node.substringAfter(':')
        if (local != name) continue
        if (node.startsWith("r:") || a.prefix == "r" || a.namespaceURI == "http://schemas.openxmlformats.org/officeDocument/2006/relationships") {
            return a.nodeValue
        }
    }
    return null
}

/** Attribute lookup by local name (ignores the namespace prefix: r:id, w:val, xlink:href, ...). */
internal fun Element.attr(name: String): String? {
    if (hasAttribute(name)) return getAttribute(name)
    val attrs = attributes
    for (i in 0 until attrs.length) {
        val a = attrs.item(i)
        val local = a.localName ?: a.nodeName.substringAfter(':')
        if (local == name) return a.nodeValue
    }
    return null
}

internal fun Element.descendants(name: String): List<Element> {
    val list = getElementsByTagNameNS("*", name)
    if (list.length == 0) return emptyList()
    val out = ArrayList<Element>(list.length)
    for (i in 0 until list.length) {
        val e = list.item(i)
        if (e is Element) out.add(e)
    }
    return out
}

internal fun Element.firstDescendant(name: String): Element? = descendants(name).firstOrNull()

/** Concatenated text of w:t / a:t / text:t style nodes, preserving spaces. */
internal fun Element.textContentRaw(): String = textContent ?: ""

/** Resolves a relative part path like "media/image1.png" against base dir "word" (handles ../). */
internal fun resolveZipPath(baseDir: String, target: String): String {
    val t = target.replace('\\', '/')
    if (t.startsWith("/")) return normalizeZipPath(t)
    val base = normalizeZipPath(baseDir)
    val combined = if (base.isEmpty()) t else "$base/$t"
    return normalizeZipPath(combined)
}

internal fun normalizeZipPath(path: String): String {
    val parts = ArrayList<String>()
    for (seg in path.replace('\\', '/').split('/')) {
        when (seg) {
            "", "." -> {}
            ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
            else -> parts.add(seg)
        }
    }
    return parts.joinToString("/")
}

/** Reads a ZIP archive from memory with size limits (guards against zip bombs). */
internal object DocZip {
    private const val MAX_ENTRY = 48 * 1024 * 1024
    private const val MAX_TOTAL = 128 * 1024 * 1024

    fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val out = HashMap<String, ByteArray>()
        var total = 0
        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                while (true) {
                    val e = zis.nextEntry ?: break
                    if (!e.isDirectory) {
                        val name = normalizeZipPath(e.name)
                        if (name.isNotEmpty()) {
                            val data = readEntry(zis, MAX_ENTRY)
                            if (data != null && total + data.size <= MAX_TOTAL) {
                                out[name] = data
                                total += data.size
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }
        }
        return out
    }

    private fun readEntry(zis: ZipInputStream, limit: Int): ByteArray? {
        val bos = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = zis.read(buf)
            if (n <= 0) break
            if (bos.size() + n > limit) {
                // Drain the rest of the entry so the stream stays usable, then skip it.
                while (zis.read(buf) > 0) { /* drain */ }
                return null
            }
            bos.write(buf, 0, n)
        }
        return bos.toByteArray()
    }
}

internal fun mimeFromExtension(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
    "png" -> "image/png"
    "jpg", "jpeg" -> "image/jpeg"
    "gif" -> "image/gif"
    "bmp" -> "image/bmp"
    "webp" -> "image/webp"
    "svg" -> "image/svg+xml"
    else -> "application/octet-stream"
}
