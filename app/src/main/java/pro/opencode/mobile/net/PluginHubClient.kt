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
import pro.opencode.mobile.data.resolvePluginSource
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class HubHttpException(val code: Int, message: String) : Exception(message)

/**
 * Fetches display-plugin catalogs from arbitrary sources without touching the OpenCode server:
 * GitHub repositories/folders (via the public contents API, `plugins/` by default) and direct
 * JSON links (single plugin, array of plugins or a `{ "plugins": [...] }` index).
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

    suspend fun fetch(source: PluginSource): List<CatalogPlugin> = withContext(Dispatchers.IO) {
        when (val ref = resolvePluginSource(source.url)) {
            null -> throw IllegalArgumentException("Некорректный URL источника")
            is PluginSourceRef.Direct -> fetchDirect(source, ref.url)
            is PluginSourceRef.GitHubDir -> fetchGitHubDir(source, ref)
        }
    }

    private fun httpGet(url: String, accept: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "OCV2-Android")
            .header("Accept", accept)
            .build()
        val resp = try {
            client.newCall(req).execute()
        } catch (e: IOException) {
            throw IOException("Нет связи: ${e.message ?: "ошибка сети"}")
        }
        resp.use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw httpError(r.code, body)
            return body
        }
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

    private suspend fun fetchGitHubDir(source: PluginSource, ref: PluginSourceRef.GitHubDir): List<CatalogPlugin> {
        return try {
            fetchGitHubContents(source, ref, ref.path)
        } catch (e: HubHttpException) {
            // A repo URL without an explicit path looks in `plugins/` first, then at the repo root.
            if (e.code == 404 && ref.path == "plugins") fetchGitHubContents(source, ref, "") else throw e
        }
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
            data class FileRef(val name: String, val url: String)

            val arr = JSONArray(trimmed)
            val files = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.mapNotNull { o ->
                val name = o.optString("name")
                if (o.optString("type") != "file" || !name.endsWith(".json", ignoreCase = true)) return@mapNotNull null
                val dl = o.optString("download_url").takeIf { it.isNotBlank() }
                val apiUrl = o.optString("url").takeIf { it.isNotBlank() }
                if (dl == null && apiUrl == null) return@mapNotNull null
                FileRef(name, dl ?: apiUrl!!)
            }
            if (files.isEmpty()) {
                throw IllegalStateException("В папке «${path.ifBlank { "корень" }}» нет JSON-плагинов")
            }
            val sem = Semaphore(6)
            val results = coroutineScope {
                files.map { f ->
                    async {
                        sem.withPermit {
                            runCatching {
                                val isApi = f.url.startsWith("https://api.github.com/")
                                val text = httpGet(f.url, if (isApi) "application/vnd.github.raw" else "application/json")
                                entryFromJson(source, text, f.name, f.url)
                            }
                        }
                    }
                }.awaitAll()
            }
            val entries = results.mapNotNull { it.getOrNull() }
            if (entries.isEmpty()) {
                val err = results.firstNotNullOfOrNull { it.exceptionOrNull() }
                throw IllegalStateException(err?.message ?: "В источнике нет корректных плагинов")
            }
            return entries.sortedBy { it.plugin.name.lowercase() }
        }
        if (trimmed.startsWith("{")) {
            val o = runCatching { JSONObject(trimmed) }.getOrNull()
                ?: throw IllegalStateException("Некорректный ответ GitHub API")
            val dl = o.optString("download_url").takeIf { it.isNotBlank() }
            val apiUrl = o.optString("url").takeIf { it.isNotBlank() }
            if (dl != null || (apiUrl != null && !o.has("tools") && !o.has("server"))) {
                val target = dl ?: apiUrl!!
                val isApi = target.startsWith("https://api.github.com/")
                val text = httpGet(target, if (isApi) "application/vnd.github.raw" else "application/json")
                val name = o.optString("name").ifBlank { target.substringAfterLast('/') }
                val entry = entryFromJson(source, text, name, target)
                    ?: throw IllegalStateException("Файл «$name» — не плагин (нужны id и tools/server)")
                return listOf(entry)
            }
            val entry = entryFromJson(source, trimmed, path.substringAfterLast('/').ifBlank { "plugin.json" }, api)
                ?: throw IllegalStateException("По ссылке не плагин (нужны id и tools/server)")
            return listOf(entry)
        }
        throw IllegalStateException("GitHub вернул не JSON — проверьте URL")
    }

    private suspend fun fetchDirect(source: PluginSource, url: String): List<CatalogPlugin> {
        val raw = httpGet(url, "application/json, text/plain, */*")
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
                val text = httpGet(next, "application/json, text/plain, */*")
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
