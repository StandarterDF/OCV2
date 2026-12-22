package pro.opencode.mobile.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/** Repository / URL the plugin catalog can be pulled from. */
data class PluginSource(
    val id: String,
    val name: String,
    val url: String,
)

/** One plugin found in a source's catalog (raw JSON is kept for a lossless install). */
data class CatalogPlugin(
    val plugin: AppPlugin,
    val rawJson: String,
    val fileName: String,
    val downloadUrl: String,
    val sourceId: String,
    val sourceName: String,
) {
    val key: String get() = "$sourceId:${plugin.id}:$fileName"
}

/** Where a plugin source URL points: a GitHub folder listing or a direct JSON document. */
sealed class PluginSourceRef {
    /** GitHub contents API folder: owner/repo, optional branch/tag, folder path. */
    data class GitHubDir(val owner: String, val repo: String, val ref: String?, val path: String) : PluginSourceRef()
    /** Direct HTTP(S) URL: one JSON plugin, an array of plugins or a raw file. */
    data class Direct(val url: String) : PluginSourceRef()
}

const val OFFICIAL_SOURCE_ID = "official"
const val OFFICIAL_SOURCE_URL = "https://github.com/StandarterDF/OCV2"

/** The app ships with one built-in source: this project's own `plugins/` folder on GitHub. */
fun defaultPluginSources(): List<PluginSource> = listOf(
    PluginSource(OFFICIAL_SOURCE_ID, "OC V2", OFFICIAL_SOURCE_URL),
)

fun normalizePluginSourceUrl(input: String): String {
    var s = input.trim()
    if (s.isEmpty()) return ""
    if (!s.startsWith("http://", ignoreCase = true) && !s.startsWith("https://", ignoreCase = true)) {
        s = "https://$s"
    }
    return s.trimEnd('/')
}

/**
 * Resolve a user-supplied URL into a fetchable reference:
 * - `https://github.com/OWNER/REPO` → `plugins` folder of the default branch;
 * - `https://github.com/OWNER/REPO/tree/REF/PATH` → that folder (default `plugins`);
 * - `https://github.com/OWNER/REPO/blob/REF/PATH.json` → raw file URL;
 * - `https://api.github.com/repos/OWNER/REPO/contents/PATH?ref=REF` → GitHub folder;
 * - any other HTTP(S) URL → direct JSON.
 */
fun resolvePluginSource(rawUrl: String): PluginSourceRef? {
    val url = normalizePluginSourceUrl(rawUrl)
    if (url.isEmpty()) return null
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return null
    val host = uri.host?.lowercase() ?: return null
    val segs = uri.path.orEmpty().trim('/').split('/').filter { it.isNotEmpty() }

    if (host == "github.com" || host == "www.github.com") {
        if (segs.size < 2) return null
        val owner = segs[0]
        val repo = segs[1].removeSuffix(".git")
        if (owner.isBlank() || repo.isBlank()) return null
        if (segs.size >= 4 && segs[2] == "tree") {
            val ref = segs[3]
            val path = segs.drop(4).joinToString("/").ifBlank { "plugins" }
            return PluginSourceRef.GitHubDir(owner, repo, ref, path)
        }
        if (segs.size >= 5 && segs[2] == "blob") {
            val ref = segs[3]
            val path = segs.drop(4).joinToString("/")
            return PluginSourceRef.Direct("https://raw.githubusercontent.com/$owner/$repo/$ref/$path")
        }
        if (segs.size == 2) return PluginSourceRef.GitHubDir(owner, repo, null, "plugins")
        // Non-standard short link like github.com/owner/repo/plugins
        if (segs[2] != "issues" && segs[2] != "pull" && segs[2] != "releases" && segs[2] != "actions" && segs[2] != "blob" && segs[2] != "tree") {
            val path = segs.drop(2).joinToString("/")
            return PluginSourceRef.GitHubDir(owner, repo, null, path)
        }
        return null
    }
    if (host == "api.github.com") {
        if (segs.size >= 4 && segs[0] == "repos" && segs[3] == "contents") {
            val owner = segs[1]
            val repo = segs[2]
            val path = segs.drop(4).joinToString("/").ifBlank { "plugins" }
            val ref = uri.rawQuery.orEmpty().split('&')
                .firstOrNull { it.startsWith("ref=") }
                ?.substringAfter('=')
                ?.takeIf { it.isNotBlank() }
            return PluginSourceRef.GitHubDir(owner, repo, ref, path)
        }
        return PluginSourceRef.Direct(url)
    }
    return PluginSourceRef.Direct(url)
}

/** jsDelivr CDN URL for a file in a GitHub repository (used as a mirror when raw GitHub is blocked). */
fun jsDelivrGithubRawUrl(owner: String, repo: String, ref: String, path: String): String {
    val cleanPath = path.trim('/').split('/').filter { it.isNotBlank() }.joinToString("/") {
        java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20")
    }
    val o = java.net.URLEncoder.encode(owner, "UTF-8").replace("+", "%20")
    val r = java.net.URLEncoder.encode(repo, "UTF-8").replace("+", "%20")
    val v = java.net.URLEncoder.encode(ref, "UTF-8").replace("+", "%20")
    return "https://cdn.jsdelivr.net/gh/$o/$r@$v/$cleanPath"
}

/** Convert a `raw.githubusercontent.com` link to its jsDelivr mirror, or null for other hosts. */
fun jsDelivrGithubRawUrl(rawUrl: String): String? {
    val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return null
    if (!uri.host.equals("raw.githubusercontent.com", ignoreCase = true)) return null
    val segs = uri.path.orEmpty().trim('/').split('/').filter { it.isNotBlank() }
    if (segs.size < 4) return null
    return jsDelivrGithubRawUrl(segs[0], segs[1], segs[2], segs.drop(3).joinToString("/"))
}

/** Default human name for a newly added source: repo name for GitHub, file/host otherwise. */
fun defaultSourceName(currentUrl: String): String {
    val ref = resolvePluginSource(currentUrl) ?: return "Источник"
    return when (ref) {
        is PluginSourceRef.GitHubDir -> ref.repo
        is PluginSourceRef.Direct -> {
            val uri = runCatching { URI(ref.url) }.getOrNull()
            val file = uri?.path.orEmpty().substringAfterLast('/').removeSuffix(".json").removeSuffix(".JSON")
            file.ifBlank { uri?.host ?: "Источник" }
        }
    }
}

fun parsePluginSources(raw: String?): List<PluginSource> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        val seen = HashSet<String>()
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").trim()
            val name = o.optString("name").trim()
            val url = o.optString("url").trim()
            if (id.isEmpty() || url.isEmpty() || !seen.add(id)) return@mapNotNull null
            PluginSource(id, name.ifBlank { defaultSourceName(url) }, url)
        }
    }.getOrDefault(emptyList())
}

fun pluginSourcesToJson(list: List<PluginSource>): String {
    val arr = JSONArray()
    list.forEach { s ->
        arr.put(JSONObject().put("id", s.id).put("name", s.name).put("url", s.url))
    }
    return arr.toString()
}

fun parsePluginAliases(raw: String?): Map<String, String> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
        val o = JSONObject(raw)
        val out = LinkedHashMap<String, String>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = o.optString(k).trim()
            if (k.isNotBlank() && v.isNotEmpty()) out[k] = v
        }
        out
    }.getOrDefault(emptyMap())
}

fun pluginAliasesToJson(map: Map<String, String>): String {
    val o = JSONObject()
    map.forEach { (k, v) -> if (k.isNotBlank() && v.isNotBlank()) o.put(k, v.trim()) }
    return o.toString()
}

/**
 * Apply the user-assigned display name to a raw plugin JSON before installing: writes the alias
 * into the `name` field. Empty alias leaves the JSON untouched.
 */
fun applyPluginAlias(rawJson: String, alias: String): String {
    val a = alias.trim()
    if (a.isEmpty()) return rawJson
    return runCatching {
        val o = JSONObject(rawJson)
        o.put("name", a)
        o.toString(2)
    }.getOrDefault(rawJson)
}

/** Deep equality for org.json values (Android's JSONObject has no `similar`). */
fun jsonEquivalent(a: JSONObject, b: JSONObject): Boolean = jsonValueEquivalent(a, b)

private fun jsonValueEquivalent(a: Any?, b: Any?): Boolean {
    val aNull = a == null || a == JSONObject.NULL
    val bNull = b == null || b == JSONObject.NULL
    if (aNull || bNull) return aNull && bNull
    if (a is JSONObject && b is JSONObject) {
        val ka = a.keys().asSequence().toSet()
        val kb = b.keys().asSequence().toSet()
        if (ka != kb) return false
        return ka.all { jsonValueEquivalent(a.opt(it), b.opt(it)) }
    }
    if (a is JSONArray && b is JSONArray) {
        if (a.length() != b.length()) return false
        return (0 until a.length()).all { jsonValueEquivalent(a.opt(it), b.opt(it)) }
    }
    if (a is Number && b is Number) return a.toDouble() == b.toDouble()
    return a == b
}

/** Filter catalog entries by source and free-text query (name, alias, description, id, server, tools). */
fun filterCatalogPlugins(
    items: List<CatalogPlugin>,
    query: String,
    sourceId: String?,
    aliases: Map<String, String> = emptyMap(),
): List<CatalogPlugin> {
    val q = query.trim().lowercase()
    val terms = q.split(' ').filter { it.isNotEmpty() }
    return items.filter { item ->
        if (sourceId != null && item.sourceId != sourceId) return@filter false
        if (terms.isEmpty()) return@filter true
        val p = item.plugin
        val hay = buildString {
            append(p.name).append(' ')
            append(aliases[p.id].orEmpty()).append(' ')
            append(p.description).append(' ')
            append(p.id).append(' ')
            append(p.server).append(' ')
            append(p.accent).append(' ')
            append(p.icon).append(' ')
            append(p.tools.joinToString(" ")).append(' ')
            append(item.sourceName).append(' ')
            append(item.fileName)
        }.lowercase()
        terms.all { hay.contains(it) }
    }
}
