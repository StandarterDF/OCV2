package pro.opencode.mobile.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import pro.opencode.mobile.data.AppPlugin
import pro.opencode.mobile.data.CatalogPlugin
import pro.opencode.mobile.data.PluginSource
import pro.opencode.mobile.data.PluginSourceRef
import pro.opencode.mobile.data.jsDelivrGithubRawUrl
import pro.opencode.mobile.data.resolvePluginSource
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class HubHttpException(val code: Int, message: String) : Exception(message)

/**
 * Fetches display-plugin catalogs from arbitrary sources without touching the OpenCode server:
 * GitHub repositories/folders (via the public contents API, `plugins/` by default) and direct
 * JSON links (single plugin, array of plugins or a `{ "plugins": [...] }` index).
 *
 * Network fallbacks matter here: some mobile networks block `raw.githubusercontent.com` or
 * `api.github.com`, so file contents are also fetched through jsDelivr's GitHub CDN, and folder
 * listings fall back to jsDelivr's package API when the GitHub API is unreachable.
 */
class PluginHubClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val validId = Regex("[A-Za-z0-9_.-]{1,64}")

    private data class FileRef(
        val name: String,
        val relPath: String,
        val downloadUrl: String?,
        val apiUrl: String?,
    )

    suspend fun fetch(source: PluginSource): List<CatalogPlugin> = withContext(Dispatchers.IO) {
        when (val ref = resolvePluginSource(source.url)) {
            null -> throw IllegalArgumentException("Некорректный URL источника")
            is PluginSourceRef.Direct -> fetchDirect(source, ref.url)
            is PluginSourceRef.GitHubDir -> fetchGitHubDir(source, ref)
        }
    }

    private fun hostOf(url: String): String =
        runCatching { URI(url).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: url

    private fun httpGet(url: String, accept: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "OCV2-Android")
            .header("Accept", accept)
            .build()
        val host = hostOf(url)
        var last: IOException? = null
        repeat(2) { attempt ->
            val resp = try {
                client.newCall(req).execute()
            } catch (e: IOException) {
                last = e
                if (attempt == 0) {
                    runCatching { Thread.sleep(350) }
                    return@repeat
                }
                throw IOException("Нет связи с $host: ${e.message ?: "ошибка сети"}")
            }
            resp.use { r ->
                val body = r.body?.string().orEmpty()
                if (!r.isSuccessful) throw httpError(r.code, body)
                return body
            }
        }
        throw IOException("Нет связи с $host: ${last?.message ?: "ошибка сети"}")
    }

    private fun httpError(code: Int, body: String): HubHttpException {
        val msg = when {
            code == 404 -> "Не найдено (404): проверьте URL и что репозиторий публичный"
            code == 401 -> "Доступ запрещён (401): репозиторий приватный"
            code == 403 || code == 429 ->
                if (body.contains("rate limit", ignoreCase = true)) "GitHub ограничил число запросов — попробуйте позже"
                else "Доступ запрещён ($code)"
            else -> "Сервер вернул HTTP $code"
        }
        return HubHttpException(code, msg)
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** Fetch one URL; if it fails and is a raw GitHub file, retry via jsDelivr's CDN mirror. */
    private fun httpGetWithMirror(url: String, accept: String): String {
        return try {
            httpGet(url, accept)
        } catch (e: Exception) {
            val mirror = jsDelivrGithubRawUrl(url) ?: throw e
            try {
                httpGet(mirror, accept)
            } catch (_: Exception) {
                throw e
            }
        }
    }

    private suspend fun fetchGitHubDir(source: PluginSource, ref: PluginSourceRef.GitHubDir): List<CatalogPlugin> {
        var apiError: Exception? = null
        try {
            return fetchGitHubContents(source, ref, ref.path)
        } catch (e: Exception) {
            apiError = e
            if (e is HubHttpException && e.code == 404 && ref.path == "plugins") {
                try {
                    return fetchGitHubContents(source, ref, "")
                } catch (e2: Exception) {
                    apiError = e2
                }
            }
        }
        // GitHub API unreachable / rate-limited: use jsDelivr's package listing instead.
        val paths = if (ref.path == "plugins") listOf("plugins", "") else listOf(ref.path)
        for (path in paths) {
            val mirrored = runCatching { fetchJsDelivrDir(source, ref, path) }.getOrNull()
            if (!mirrored.isNullOrEmpty()) return mirrored
        }
        throw apiError ?: IllegalStateException("Не удалось загрузить каталог с GitHub")
    }

    private fun refFromApiUrl(apiUrl: String): String? =
        Regex("[?&]ref=([^&]+)").find(apiUrl)?.groupValues?.getOrNull(1)?.let { raw ->
            runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
        }

    private suspend fun fetchGitHubContents(
        source: PluginSource,
        ref: PluginSourceRef.GitHubDir,
        path: String,
    ): List<CatalogPlugin> {
        val api = buildString {
            append("https://api.github.com/repos/${enc(ref.owner)}/${enc(ref.repo)}/contents")
            if (path.isNotBlank()) {
                append('/')
                append(path.split('/').filter { it.isNotBlank() }.joinToString("/") { enc(it) })
            }
            if (!ref.ref.isNullOrBlank()) append("?ref=").append(enc(ref.ref))
        }
        val raw = httpGet(api, "application/vnd.github+json")
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            val files = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.mapNotNull { o ->
                val name = o.optString("name")
                if (o.optString("type") != "file" || !name.endsWith(".json", ignoreCase = true)) return@mapNotNull null
                val dl = o.optString("download_url").takeIf { it.isNotBlank() }
                val apiUrl = o.optString("url").takeIf { it.isNotBlank() }
                if (dl == null && apiUrl == null) return@mapNotNull null
                val relPath = o.optString("path").ifBlank {
                    if (path.isBlank()) name else "$path/$name"
                }
                FileRef(name, relPath, dl, apiUrl)
            }
            if (files.isEmpty()) {
                throw IllegalStateException("В папке «${path.ifBlank { "корень" }}» нет JSON-плагинов")
            }
            val sem = Semaphore(6)
            val results = coroutineScope {
                files.map { f ->
                    async {
                        sem.withPermit {
                            runCatching { fetchGitHubFile(source, ref, f, f.name, f.relPath) }
                        }
                    }
                }.awaitAll()
            }
            val entries = results.mapNotNull { it.getOrNull() }
            if (entries.isEmpty()) {
                val err = results.firstNotNullOfOrNull { it.exceptionOrNull()?.message }
                throw IllegalStateException(err ?: "В источнике нет корректных плагинов")
            }
            return entries.sortedBy { it.plugin.name.lowercase() }
        }
        if (trimmed.startsWith("{")) {
            val o = runCatching { JSONObject(trimmed) }.getOrNull()
                ?: throw IllegalStateException("Некорректный ответ GitHub API")
            val dl = o.optString("download_url").takeIf { it.isNotBlank() }
            val apiUrl = o.optString("url").takeIf { it.isNotBlank() }
            if (dl != null || (apiUrl != null && !o.has("tools") && !o.has("server"))) {
                val name = o.optString("name").ifBlank { o.optString("path").substringAfterLast('/') }
                val relPath = o.optString("path").ifBlank { name }
                val file = FileRef(name, relPath, dl, apiUrl)
                return listOf(fetchGitHubFile(source, ref, file, name.ifBlank { "plugin.json" }, relPath))
            }
            val entry = entryFromJson(source, trimmed, path.substringAfterLast('/').ifBlank { "plugin.json" }, api)
                ?: throw IllegalStateException("По ссылке не плагин (нужны id и tools/server)")
            return listOf(entry)
        }
        throw IllegalStateException("GitHub вернул не JSON — проверьте URL")
    }

    /**
     * Try several routes for one repository file: jsDelivr CDN (works where raw.githubusercontent
     * is blocked), the official raw URL, and finally the GitHub contents API with raw media type.
     */
    private suspend fun fetchGitHubFile(
        source: PluginSource,
        ref: PluginSourceRef.GitHubDir,
        file: FileRef,
        fileName: String,
        relPath: String,
    ): CatalogPlugin {
        val branch = ref.ref ?: file.apiUrl?.let(::refFromApiUrl) ?: "main"
        val candidates = buildList {
            if (relPath.isNotBlank()) {
                add(jsDelivrGithubRawUrl(ref.owner, ref.repo, branch, relPath) to "application/json, text/plain, */*")
            }
            file.downloadUrl?.let { add(it to "application/json, text/plain, */*") }
            file.apiUrl?.let { add(it to "application/vnd.github.raw") }
        }
        var lastError: Exception? = null
        for ((url, accept) in candidates) {
            try {
                val text = httpGet(url, accept)
                val entry = entryFromJson(source, text, fileName, file.downloadUrl ?: url)
                if (entry != null) return entry
                lastError = IllegalStateException("Файл «$fileName» — не плагин (нужны id и tools/server)")
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Не удалось загрузить файл «$fileName»")
    }

    /** jsDelivr package API fallback: lists a repository folder without hitting api.github.com. */
    private suspend fun fetchJsDelivrDir(
        source: PluginSource,
        ref: PluginSourceRef.GitHubDir,
        path: String,
    ): List<CatalogPlugin> {
        val branches = ref.ref?.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: listOf("main", "master")
        var lastError: Exception? = null
        for (branch in branches) {
            try {
                val listUrl = "https://data.jsdelivr.com/v1/packages/gh/${enc(ref.owner)}/${enc(ref.repo)}@${enc(branch)}?structure=flat"
                val raw = httpGet(listUrl, "application/json")
                val files = JSONObject(raw).optJSONArray("files") ?: JSONArray()
                val prefix = if (path.isBlank()) "/" else "/" + path.trim('/') + "/"
                val names = (0 until files.length()).mapNotNull { i ->
                    val name = files.optJSONObject(i)?.optString("name").orEmpty()
                    if (!name.startsWith(prefix)) return@mapNotNull null
                    val rel = name.removePrefix(prefix)
                    if (rel.isBlank() || rel.contains('/') || !rel.endsWith(".json", ignoreCase = true)) return@mapNotNull null
                    rel
                }
                if (names.isEmpty()) {
                    lastError = IllegalStateException("В папке «${path.ifBlank { "корень" }}» нет JSON-плагинов")
                    continue
                }
                val sem = Semaphore(6)
                val results = coroutineScope {
                    names.map { name ->
                        async {
                            sem.withPermit {
                                runCatching {
                                    val url = jsDelivrGithubRawUrl(ref.owner, ref.repo, branch, if (path.isBlank()) name else "$path/$name")
                                    val text = httpGet(url, "application/json, text/plain, */*")
                                    entryFromJson(source, text, name, url)
                                }
                            }
                        }
                    }.awaitAll()
                }
                val entries = results.mapNotNull { it.getOrNull() }
                if (entries.isNotEmpty()) return entries.sortedBy { it.plugin.name.lowercase() }
                lastError = IllegalStateException(
                    results.firstNotNullOfOrNull { it.exceptionOrNull()?.message } ?: "В источнике нет корректных плагинов"
                )
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Не удалось загрузить каталог через jsDelivr")
    }

    private suspend fun fetchDirect(source: PluginSource, url: String): List<CatalogPlugin> {
        val raw = httpGetWithMirror(url, "application/json, text/plain, */*")
        val trimmed = raw.trim()
        if (trimmed.startsWith("<")) {
            throw IllegalStateException("По ссылке HTML-страница, а не JSON. Укажите ссылку на репозиторий GitHub или прямой JSON-файл")
        }
        val entries = mutableListOf<CatalogPlugin>()
        val pending = mutableListOf<String>()
        var lastError: String? = null

        fun addJsonObject(o: JSONObject, fileName: String, downloadUrl: String) {
            val entry = entryFromJson(source, o.toString(2), fileName, downloadUrl)
            if (entry != null) {
                entries += entry
                return
            }
            val nested = listOf("download_url", "raw_url", "url")
                .map { o.optString(it).trim() }
                .firstOrNull { it.startsWith("http://") || it.startsWith("https://") }
            if (nested != null) pending += nested
            else lastError = "Файл «$fileName» — не плагин (нужны id и tools/server)"
        }

        if (trimmed.startsWith("[")) {
            val arr = runCatching { JSONArray(trimmed) }.getOrNull()
                ?: throw IllegalStateException("Некорректный JSON-массив")
            for (i in 0 until arr.length()) {
                when {
                    arr.optJSONObject(i) != null -> addJsonObject(arr.optJSONObject(i)!!, "${source.name}-$i.json", url)
                    arr.optString(i).startsWith("http") -> pending += arr.optString(i)
                }
            }
        } else if (trimmed.startsWith("{")) {
            val o = runCatching { JSONObject(trimmed) }.getOrNull()
                ?: throw IllegalStateException("Некорректный JSON")
            val pluginsArr = o.optJSONArray("plugins")
            if (pluginsArr != null) {
                for (i in 0 until pluginsArr.length()) {
                    pluginsArr.optJSONObject(i)?.let { addJsonObject(it, "${source.name}-$i.json", url) }
                }
            } else {
                addJsonObject(o, url.substringAfterLast('/').substringBefore('?').ifBlank { "plugin.json" }, url)
            }
        } else {
            throw IllegalStateException("По ссылке не JSON-плагин")
        }

        for (next in pending.take(100)) {
            runCatching {
                val text = httpGetWithMirror(next, "application/json, text/plain, */*")
                val name = next.substringAfterLast('/').substringBefore('?').ifBlank { "plugin.json" }
                entryFromJson(source, text, name, next)
            }.onSuccess { e ->
                if (e != null) entries += e else lastError = "Файл «${next.substringAfterLast('/')}» — не плагин"
            }.onFailure { e ->
                lastError = e.message
            }
        }

        if (entries.isEmpty()) {
            throw IllegalStateException(lastError ?: "По ссылке не найдено ни одного плагина")
        }
        return entries.distinctBy { it.plugin.id }.sortedBy { it.plugin.name.lowercase() }
    }

    private fun entryFromJson(source: PluginSource, raw: String, fileName: String, downloadUrl: String): CatalogPlugin? {
        val obj = runCatching { JSONObject(raw.trim()) }.getOrNull() ?: return null
        val plugin = AppPlugin.parse(obj) ?: return null
        if (!validId.matches(plugin.id)) return null
        return CatalogPlugin(
            plugin = plugin,
            rawJson = obj.toString(2),
            fileName = fileName,
            downloadUrl = downloadUrl,
            sourceId = source.id,
            sourceName = source.name,
        )
    }
}
