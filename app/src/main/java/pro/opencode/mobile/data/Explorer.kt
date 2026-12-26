package pro.opencode.mobile.data

import org.json.JSONObject

/** One entry of GET /api/fs/list; [path] is relative to the project (location) root. */
data class FsEntry(val path: String, val type: String) {
    val isDir: Boolean get() = type == "directory"
    val name: String get() = ExplorerFiles.fileName(path)
}

/** Raw file bytes + Content-Type from GET /api/fs/read (wildcard path). */
class FsFile(val bytes: ByteArray, val contentType: String?)

fun parseFsEntries(o: JSONObject): List<FsEntry> {
    val arr = o.optJSONArray("data") ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        val e = arr.optJSONObject(i) ?: return@mapNotNull null
        val path = e.optString("path")
        if (path.isBlank()) null else FsEntry(path, e.optString("type", "file"))
    }
}

enum class ExplorerKind {
    HTML, MARKDOWN, IMAGE, CODE, TEXT, BINARY,
    PDF, DOCX, ODT, RTF, XLSX, ODS, PPTX, CSV,
}

/** Pure helpers for the project file explorer (unit-testable). */
object ExplorerFiles {

    private val HTML_EXTS = setOf("html", "htm", "xhtml")
    private val MD_EXTS = setOf("md", "markdown", "mdx")
    private val IMAGE_EXTS = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "ico")
    private val TEXT_EXTS = setOf("txt", "log", "rst", "adoc", "tex", "org")
    private val PDF_EXTS = setOf("pdf")
    private val DOCX_EXTS = setOf("docx", "docm", "dotx", "dotm")
    private val ODT_EXTS = setOf("odt", "ott")
    private val RTF_EXTS = setOf("rtf")
    private val XLSX_EXTS = setOf("xlsx", "xlsm", "xltx", "xltm")
    private val ODS_EXTS = setOf("ods", "ots")
    private val PPTX_EXTS = setOf("pptx", "pptm", "ppsx", "potx")
    private val CSV_EXTS = setOf("csv", "tsv")
    private val CODE_EXTS = setOf(
        "kt", "kts", "java", "js", "mjs", "cjs", "ts", "tsx", "jsx", "py", "rb", "go", "rs",
        "c", "h", "cpp", "hpp", "cc", "cs", "php", "swift", "dart", "lua", "sh", "bash", "zsh",
        "ps1", "bat", "cmd", "json", "jsonc", "xml", "yaml", "yml", "toml", "ini", "cfg", "conf",
        "properties", "gradle", "sql", "css", "scss", "less", "sass", "vue", "svelte", "proto",
        "graphql", "gql", "dockerfile", "gitignore", "gitattributes", "editorconfig", "env",
        "lock", "cmake", "mk", "makefile", "tex", "diff", "patch", "svg",
    )

    /** Makes list keys unique while keeping the first key unchanged (for LazyColumn safety). */
    fun uniqueKeys(keys: List<String>): List<String> {
        if (keys.isEmpty()) return emptyList()
        val seen = HashMap<String, Int>(keys.size)
        return keys.map { key ->
            val count = (seen[key] ?: 0) + 1
            seen[key] = count
            if (count == 1) key else "$key#$count"
        }
    }

    fun fileName(path: String): String {
        val norm = path.replace('\\', '/').trimEnd('/')
        return norm.substringAfterLast('/')
    }

    fun extension(path: String): String {
        val name = fileName(path).lowercase()
        if (name.startsWith(".") && name.count { it == '.' } == 1) return name.removePrefix(".") // .gitignore
        return if (name.contains('.')) name.substringAfterLast('.') else ""
    }

    /** Forward-slash path relative to the project root, without leading/trailing slashes. */
    fun normalizeRel(path: String): String =
        path.replace('\\', '/').trim().trim('/').replace(Regex("/+"), "/")

    /** Parent of a project-relative path; null when already at the root. */
    fun parentRel(relPath: String): String? {
        val norm = normalizeRel(relPath)
        if (norm.isEmpty()) return null
        val idx = norm.lastIndexOf('/')
        return if (idx < 0) "" else norm.substring(0, idx)
    }

    fun kindOf(path: String): ExplorerKind {
        val ext = extension(path)
        return when {
            ext in HTML_EXTS -> ExplorerKind.HTML
            ext in MD_EXTS -> ExplorerKind.MARKDOWN
            ext in IMAGE_EXTS -> ExplorerKind.IMAGE
            ext in PDF_EXTS -> ExplorerKind.PDF
            ext in DOCX_EXTS -> ExplorerKind.DOCX
            ext in ODT_EXTS -> ExplorerKind.ODT
            ext in RTF_EXTS -> ExplorerKind.RTF
            ext in XLSX_EXTS -> ExplorerKind.XLSX
            ext in ODS_EXTS -> ExplorerKind.ODS
            ext in PPTX_EXTS -> ExplorerKind.PPTX
            ext in CSV_EXTS -> ExplorerKind.CSV
            ext in TEXT_EXTS -> ExplorerKind.TEXT
            ext in CODE_EXTS -> ExplorerKind.CODE
            else -> ExplorerKind.BINARY
        }
    }

    fun mimeForPath(path: String): String = when (extension(path)) {
        "html", "htm", "xhtml" -> "text/html"
        "css" -> "text/css"
        "js", "mjs", "cjs" -> "application/javascript"
        "json", "jsonc" -> "application/json"
        "xml" -> "application/xml"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        "ico" -> "image/x-icon"
        "md", "markdown", "mdx" -> "text/markdown"
        "txt", "log", "rst" -> "text/plain"
        "csv" -> "text/csv"
        "tsv" -> "text/tab-separated-values"
        "apk" -> "application/vnd.android.package-archive"
        "zip" -> "application/zip"
        "pdf" -> "application/pdf"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "docm" -> "application/vnd.ms-word.document.macroEnabled.12"
        "dotx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.template"
        "odt" -> "application/vnd.oasis.opendocument.text"
        "rtf" -> "application/rtf"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "xlsm" -> "application/vnd.ms-excel.sheet.macroEnabled.12"
        "ods" -> "application/vnd.oasis.opendocument.spreadsheet"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "pptm" -> "application/vnd.ms-powerpoint.presentation.macroEnabled.12"
        "ppsx" -> "application/vnd.openxmlformats-officedocument.presentationml.slideshow"
        else -> "application/octet-stream"
    }

    fun isTextual(kind: ExplorerKind): Boolean =
        kind == ExplorerKind.HTML || kind == ExplorerKind.MARKDOWN || kind == ExplorerKind.CODE || kind == ExplorerKind.TEXT

    /** Heuristic: a NUL byte or a high share of control bytes in the first 8 KB means binary. */
    fun isProbablyText(bytes: ByteArray): Boolean {
        val n = minOf(bytes.size, 8192)
        if (n == 0) return true
        var bad = 0
        for (i in 0 until n) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) return false
            if (b < 0x09 || (b in 0x0E..0x1F)) bad++
        }
        return bad * 20 < n
    }

    /**
     * Resolve a relative link/image found inside [baseFileRel] (e.g. "docs/a.md" + "../img/x.png"
     * -> "img/x.png"). Returns null for absolute URLs, data: and empty links.
     */
    fun resolveRelative(baseFileRel: String, href: String): String? {
        val h = href.trim().substringBefore('#').substringBefore('?')
        if (h.isEmpty()) return null
        val lower = h.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("data:") ||
            lower.startsWith("mailto:") || lower.startsWith("javascript:")
        ) return null
        val base = normalizeRel(baseFileRel)
        val dir = if (base.contains('/')) base.substringBeforeLast('/') else ""
        val raw = when {
            h.startsWith("/") -> h.trimStart('/')
            dir.isEmpty() -> h
            else -> "$dir/$h"
        }
        val parts = ArrayList<String>()
        for (seg in raw.replace('\\', '/').split('/')) {
            when (seg) {
                "", "." -> {}
                ".." -> { if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex) }
                else -> parts.add(seg)
            }
        }
        return parts.joinToString("/").ifEmpty { null }
    }

    /** Directories first, then files; case-insensitive by name. */
    fun sortEntries(entries: List<FsEntry>): List<FsEntry> =
        entries.sortedWith(compareBy({ if (it.isDir) 0 else 1 }, { it.name.lowercase() }))
}
