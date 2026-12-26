package pro.opencode.mobile.data

import org.json.JSONArray
import org.json.JSONObject

/** One published GitHub release of OC V2 that has an APK asset. */
data class AppRelease(
    val version: String,
    val tag: String,
    val title: String,
    val notes: String,
    val apkName: String,
    val apkUrl: String,
    val apkSize: Long,
    val publishedAt: String,
    val pageUrl: String,
    /** SHA-256 of the APK from the release's SHA256SUMS.txt asset, when present. */
    val sha256: String? = null,
    /** URL of the release's SHA256SUMS.txt asset, when present. */
    val sumsUrl: String? = null,
)

private val VERSION_RE = Regex("^(\\d+(?:\\.\\d+){0,3})(?:[-+].*)?$")

/**
 * "v2.4.1" / "V2.4.1" / "2.4.1-beta" -> "2.4.1". Returns null for non-version tags.
 */
fun normalizeVersion(raw: String): String? {
    val t = raw.trim().removePrefix("v").removePrefix("V")
    if (t.isEmpty()) return null
    return VERSION_RE.matchEntire(t)?.groupValues?.get(1)
}

/** Numeric dotted-version comparison: 2.10.0 > 2.9.9, 2.4 == 2.4.0. */
fun compareVersions(a: String, b: String): Int {
    val pa = normalizeVersion(a)?.split('.')?.map { it.toIntOrNull() ?: 0 }.orEmpty()
    val pb = normalizeVersion(b)?.split('.')?.map { it.toIntOrNull() ?: 0 }.orEmpty()
    if (pa.isEmpty() && pb.isEmpty()) return 0
    if (pa.isEmpty()) return -1
    if (pb.isEmpty()) return 1
    val count = maxOf(pa.size, pb.size)
    for (i in 0 until count) {
        val x = pa.getOrElse(i) { 0 }
        val y = pb.getOrElse(i) { 0 }
        if (x != y) return x.compareTo(y)
    }
    return 0
}

fun isNewerVersion(latest: String, current: String): Boolean = compareVersions(latest, current) > 0

private data class ApkAsset(val name: String, val url: String, val size: Long)

private fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key, "").trim()

private fun parseRelease(obj: JSONObject): AppRelease? {
    if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) return null
    val tag = obj.text("tag_name")
    val version = normalizeVersion(tag) ?: return null
    val rawAssets = obj.optJSONArray("assets") ?: JSONArray()
    val apks = buildList {
        for (i in 0 until rawAssets.length()) {
            val a = rawAssets.optJSONObject(i) ?: continue
            val name = a.text("name")
            val url = a.text("browser_download_url")
            if (!name.endsWith(".apk", ignoreCase = true)) continue
            if (url.isBlank() || !url.startsWith("https://")) continue
            add(ApkAsset(name = name, url = url, size = a.optLong("size", 0L)))
        }
    }
    val expected = "OCV2-$version-release.apk"
    val apk = apks.firstOrNull { it.name.equals(expected, ignoreCase = true) }
        ?: apks.firstOrNull { it.name.contains("release", ignoreCase = true) }
        ?: apks.firstOrNull()
        ?: return null
    var sumsUrl: String? = null
    for (i in 0 until rawAssets.length()) {
        val a = rawAssets.optJSONObject(i) ?: continue
        if (!a.text("name").equals("SHA256SUMS.txt", ignoreCase = true)) continue
        val url = a.text("browser_download_url")
        if (url.startsWith("https://")) {
            sumsUrl = url
            break
        }
    }
    val page = obj.text("html_url").ifBlank { "https://github.com/StandarterDF/OCV2/releases/tag/$tag" }
    val published = obj.text("published_at").ifBlank { obj.text("created_at") }
    return AppRelease(
        version = version,
        tag = tag.ifBlank { "v$version" },
        title = obj.text("name").ifBlank { "OC V2 $version" },
        notes = obj.text("body"),
        apkName = apk.name,
        apkUrl = apk.url,
        apkSize = apk.size.coerceAtLeast(0L),
        publishedAt = published,
        pageUrl = page,
        sumsUrl = sumsUrl,
    )
}

/** Extracts the SHA-256 hex digest of [fileName] from a `sha256sum`-style text file. */
fun parseSha256Sums(text: String, fileName: String): String? {
    val wanted = fileName.trim()
    if (wanted.isEmpty()) return null
    for (line in text.lineSequence()) {
        val t = line.trim()
        if (t.isEmpty() || t.startsWith("#")) continue
        val parts = t.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.size < 2) continue
        val hash = parts[0].removePrefix("*").lowercase()
        val name = parts.last().removePrefix("*").trimStart('.', '/')
        if (name != wanted && !name.endsWith("/$wanted")) continue
        if (hash.length == 64 && hash.all { it in '0'..'9' || it in 'a'..'f' }) return hash
    }
    return null
}

/**
 * Parses a GitHub releases list (`/releases`) or a single release object (`/releases/latest`).
 * Drafts, prereleases and releases without a downloadable APK asset are skipped.
 */
fun parseAppReleases(json: String): List<AppRelease> {
    val trimmed = json.trim()
    if (trimmed.startsWith("[")) {
        val arr = JSONArray(trimmed)
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                parseRelease(o)?.let { add(it) }
            }
        }
    }
    val obj = JSONObject(trimmed)
    return listOfNotNull(parseRelease(obj))
}

/** Highest semantic version among parsed stable releases that have an APK. */
fun latestStableRelease(releases: List<AppRelease>): AppRelease? =
    releases.maxWithOrNull(Comparator { a, b -> compareVersions(a.version, b.version) })
