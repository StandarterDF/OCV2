package pro.opencode.mobile.net

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import pro.opencode.mobile.data.AgentInfo
import pro.opencode.mobile.data.ArtifactInfo
import pro.opencode.mobile.data.AutomationInfo
import pro.opencode.mobile.data.CommandInfo
import pro.opencode.mobile.data.ContextUsage
import pro.opencode.mobile.data.ExplorerFiles
import pro.opencode.mobile.data.FileDiff
import pro.opencode.mobile.data.FormInfo
import pro.opencode.mobile.data.LocalSites
import pro.opencode.mobile.data.FsEntry
import pro.opencode.mobile.data.FsFile
import pro.opencode.mobile.data.InboxItem
import pro.opencode.mobile.data.IntegrationInfo
import pro.opencode.mobile.data.KieTaskInfo
import pro.opencode.mobile.data.KieVoiceModel
import pro.opencode.mobile.data.kieSpeechInput
import pro.opencode.mobile.data.parseKieModels
import pro.opencode.mobile.data.parseKieTask
import pro.opencode.mobile.data.McpServer
import pro.opencode.mobile.data.BlobInfo
import pro.opencode.mobile.data.ProviderInfo
import pro.opencode.mobile.data.PtyInfo
import pro.opencode.mobile.data.WorktreeInfo
import pro.opencode.mobile.data.SavedPermission
import pro.opencode.mobile.data.VcsBranchInfo
import pro.opencode.mobile.data.VcsStatusFile
import pro.opencode.mobile.data.ModelInfo
import pro.opencode.mobile.data.ModelRef
import pro.opencode.mobile.data.PermissionRequestInfo
import pro.opencode.mobile.data.ProjectInfo
import pro.opencode.mobile.data.ServerInfo
import pro.opencode.mobile.data.SessionInfo
import pro.opencode.mobile.data.SessionsPage
import pro.opencode.mobile.data.SkillInfo
import pro.opencode.mobile.data.parseCommands
import pro.opencode.mobile.data.parseFileDiffs
import pro.opencode.mobile.data.parseForms
import pro.opencode.mobile.data.parseFsEntries
import pro.opencode.mobile.data.parseInbox
import pro.opencode.mobile.data.parseSavedPermissions
import pro.opencode.mobile.data.parseSessionsPage
import pro.opencode.mobile.data.parseSkills
import pro.opencode.mobile.data.parseVcsBranch
import pro.opencode.mobile.data.parseVcsStatus
import pro.opencode.mobile.data.parseArtifacts
import pro.opencode.mobile.data.parseAutomations
import pro.opencode.mobile.data.parseBlobs
import pro.opencode.mobile.data.parseIntegrations
import pro.opencode.mobile.data.parseProviders
import pro.opencode.mobile.data.parsePty
import pro.opencode.mobile.data.parseWorktrees
import pro.opencode.mobile.data.parseWorktreeCreated
import pro.opencode.mobile.data.DEEPSEEK_ASR_MAX_BYTES
import pro.opencode.mobile.data.parseDeepSeekAsr
import pro.opencode.mobile.data.deepSeekTtsRequest
import pro.opencode.mobile.data.deepSeekTtsTextLimit
import pro.opencode.mobile.data.isCompleteWav
import pro.opencode.mobile.data.parseGoogleSpeech
import pro.opencode.mobile.data.googleSpeechRequest
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ApiException(val status: Int, message: String) : IOException(message)

data class MessagesPage(
    val data: List<JSONObject>,
    val nextCursor: String?,
    val prevCursor: String?,
    /** Approximate raw page size for history-fetch memory budgets. */
    val approxChars: Int = 0,
)

data class ShellJobInfo(val id: String, val status: String, val exit: Int?)
data class ShellOutputPage(val output: String, val cursor: Long, val size: Long, val truncated: Boolean)

class ApiClient(
    private val baseUrlProvider: () -> String,
    private val passwordProvider: () -> String,
    connectTimeoutSec: Long = 12,
    readTimeoutSec: Long = 180,
) {

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(connectTimeoutSec, TimeUnit.SECONDS)
        .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val sseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build()

    /** Direct client for external speech-to-text providers (DeepSeek, Google). */
    private val voiceClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(150, TimeUnit.SECONDS)
        .writeTimeout(150, TimeUnit.SECONDS)
        .build()

    /** Client for public documentation (model price reference). */
    private val publicDocsClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val baseUrl: String get() = baseUrlProvider().trim().trimEnd('/')

    private fun urlBuilder(path: String, query: List<Pair<String, String>> = emptyList()): HttpUrl? {
        val base = baseUrl.toHttpUrlOrNull() ?: return null
        if (base.scheme == "http" && !LocalSites.isLocalHost(base.host)) {
            throw ApiException(0, "Для внешнего сервера нужен HTTPS — пароль не отправляется открытым текстом")
        }
        val b = base.newBuilder()
        path.split('/').filter { it.isNotEmpty() }.forEach { b.addPathSegment(it) }
        query.forEach { (k, v) -> b.addQueryParameter(k, v) }
        return b.build()
    }

    private fun Request.Builder.auth(): Request.Builder {
        val pw = passwordProvider()
        if (pw.isNotEmpty()) header("Authorization", Credentials.basic("opencode", pw))
        return this
    }

    private fun errorFrom(response: Response, body: String): ApiException {
        var msg = body.take(400)
        try {
            val o = JSONObject(body)
            msg = o.optString("message").ifBlank {
                o.optString("error").ifBlank { o.optString("_tag").ifBlank { msg } }
            }
            if (o.optString("_tag").isNotBlank() && !msg.contains(o.optString("_tag"))) {
                msg = "${o.optString("_tag")}: $msg"
            }
        } catch (_: Exception) {
        }
        val friendly = when (response.code) {
            401 -> "Неверный пароль или сервер требует авторизацию"
            404 -> "Не найдено на сервере: $msg"
            else -> msg.ifBlank { "HTTP ${response.code}" }
        }
        return ApiException(response.code, friendly)
    }

    private fun execute(request: Request, allowEmpty: Boolean = false): String {
        client.newCall(request).execute().use { resp ->
            val body = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw errorFrom(resp, body)
            if (body.isBlank() && !allowEmpty) return ""
            return body
        }
    }

    private suspend fun get(path: String, query: List<Pair<String, String>> = emptyList()): String = withContext(Dispatchers.IO) {
        val url = urlBuilder(path, query) ?: throw ApiException(0, "Некорректный адрес сервера: $baseUrl")
        execute(Request.Builder().url(url).auth().get().build())
    }

    /** Runs request plus JSON parsing off the main thread. */
    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

    private suspend fun send(method: String, path: String, query: List<Pair<String, String>> = emptyList(), body: JSONObject? = null): String =
        withContext(Dispatchers.IO) {
            val url = urlBuilder(path, query) ?: throw ApiException(0, "Некорректный адрес сервера: $baseUrl")
            val rb = (body?.toString() ?: "").toRequestBody(jsonType)
            val builder = Request.Builder().url(url).auth()
            when (method) {
                "POST" -> builder.post(rb)
                "PUT" -> builder.put(rb)
                "PATCH" -> builder.patch(rb)
                "DELETE" -> builder.delete()
                else -> builder.get()
            }
            execute(builder.build(), allowEmpty = true)
        }

    private fun loc(dir: String?): List<Pair<String, String>> =
        if (dir.isNullOrBlank()) emptyList() else listOf("location[directory]" to dir)

    // ---- server / meta -----------------------------------------------------

    suspend fun getInfo(): ServerInfo = io { ServerInfo.parse(JSONObject(get("/api/info"))) }

    suspend fun listProjects(archived: Boolean = false): List<ProjectInfo> = io {
        val raw = get("/api/project", if (archived) listOf("archived" to "true") else emptyList())
        val arr = if (raw.trimStart().startsWith("[")) JSONArray(raw) else JSONObject(raw).optJSONArray("data") ?: JSONArray()
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(ProjectInfo::parse) }
    }

    suspend fun listProviders(): Map<String, String> = io {
        val o = JSONObject(get("/api/provider"))
        val arr = o.optJSONArray("data") ?: JSONArray()
        val map = LinkedHashMap<String, String>()
        for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            map[p.optString("id")] = p.optString("name").ifBlank { p.optString("id") }
        }
        map
    }

    /** Lists models for the location; [types] such as "transcription" or "speech" selects non-chat models. */
    suspend fun listModels(
        dir: String?,
        types: List<String> = emptyList(),
        providers: Map<String, String>? = null,
    ): List<ModelInfo> = io {
        val providerNames = providers ?: runCatching { listProviders() }.getOrDefault(emptyMap())
        val query = loc(dir) + types.map { "types" to it }
        val o = JSONObject(get("/api/model", query))
        val arr = o.optJSONArray("data") ?: JSONArray()
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let { m -> ModelInfo.parse(m, providerNames) } }
    }

    suspend fun getDefaultModel(dir: String?, providers: Map<String, String>? = null): ModelInfo? = io {
        val providerNames = providers ?: runCatching { listProviders() }.getOrDefault(emptyMap())
        val o = JSONObject(get("/api/model/default", loc(dir)))
        val data = o.optJSONObject("data")
        if (data == null) null else ModelInfo.parse(data, providerNames)
    }

    suspend fun listAgents(dir: String?): List<AgentInfo> = io {
        val o = JSONObject(get("/api/agent", loc(dir)))
        val arr = o.optJSONArray("data") ?: JSONArray()
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(AgentInfo::parse) }
    }

    suspend fun listCommands(dir: String?): List<CommandInfo> =
        io { parseCommands(JSONObject(get("/api/command", loc(dir)))) }

    suspend fun listSkills(dir: String?): List<SkillInfo> =
        io { parseSkills(JSONObject(get("/api/skill", loc(dir)))) }

    suspend fun listMcp(dir: String?): List<McpServer> = io {
        val o = JSONObject(get("/api/mcp", loc(dir)))
        val arr = o.optJSONArray("data") ?: JSONArray()
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(McpServer::parse) }
    }

    suspend fun mcpConnect(name: String, dir: String?) {
        send("POST", "/api/experimental/mcp/${enc(name)}/connect", loc(dir))
    }

    suspend fun mcpDisconnect(name: String, dir: String?) {
        send("POST", "/api/experimental/mcp/${enc(name)}/disconnect", loc(dir))
    }

    suspend fun mcpAdd(name: String, config: JSONObject, dir: String?) {
        send("PUT", "/api/experimental/mcp/${enc(name)}", loc(dir), JSONObject().put("config", config))
    }

    suspend fun mcpRemove(name: String, dir: String?) {
        send("DELETE", "/api/experimental/mcp/${enc(name)}", loc(dir))
    }

    // ---- sessions ----------------------------------------------------------

    suspend fun listSessions(
        limit: Int = 100,
        parentID: String? = null,
        archived: Boolean? = null,
        directory: String? = null,
        project: String? = null,
        search: String? = null,
        cursor: String? = null,
        order: String = "desc",
    ): SessionsPage = io {
        val q = ArrayList<Pair<String, String>>()
        q += "limit" to limit.toString()
        q += "order" to order
        if (parentID != null) q += "parentID" to parentID
        if (archived != null) q += "archived" to archived.toString()
        if (!directory.isNullOrBlank()) q += "directory" to directory
        if (!project.isNullOrBlank()) q += "project" to project
        if (!search.isNullOrBlank()) q += "search" to search
        if (!cursor.isNullOrBlank()) q += "cursor" to cursor
        parseSessionsPage(JSONObject(get("/api/session", q)))
    }

    suspend fun getSession(id: String): SessionInfo =
        io { SessionInfo.parse(JSONObject(get("/api/session/${enc(id)}")).getJSONObject("data")) }

    /** Marks the idle transition the viewer has seen as read (clears the unread reply). */
    suspend fun viewSession(id: String, idle: Long) {
        send("POST", "/api/session/${enc(id)}/view", emptyList(), JSONObject().put("idle", idle))
    }

    suspend fun createSession(dir: String, agent: String? = null, model: ModelRef? = null, title: String? = null): SessionInfo = io {
        val body = JSONObject()
        body.put("location", JSONObject().put("directory", dir))
        if (!title.isNullOrBlank()) body.put("title", title)
        if (!agent.isNullOrBlank()) body.put("agent", agent)
        if (model != null) body.put("model", model.toJson())
        val o = JSONObject(send("POST", "/api/session", emptyList(), body))
        SessionInfo.parse(o.getJSONObject("data"))
    }

    suspend fun updateSession(id: String, title: String? = null, archived: Boolean? = null, autoApprove: Boolean? = null) {
        val body = JSONObject()
        if (title != null) body.put("title", title)
        if (archived != null) body.put("archived", archived)
        if (autoApprove != null) {
            // Session-only ruleset: "*" + "*" allow = auto-approve every tool permission in this session
            // (and its child subagent sessions). An empty ruleset clears the override.
            body.put(
                "permissions",
                if (autoApprove) {
                    JSONArray().put(JSONObject().put("action", "*").put("resource", "*").put("effect", "allow"))
                } else {
                    JSONArray()
                },
            )
        }
        send("PATCH", "/api/session/${enc(id)}", emptyList(), body)
    }

    suspend fun deleteSession(id: String) {
        send("DELETE", "/api/session/${enc(id)}")
    }

    suspend fun forkSession(id: String, before: String? = null): SessionInfo = io {
        val body = JSONObject()
        if (before != null) body.put("before", before)
        val o = JSONObject(send("POST", "/api/session/${enc(id)}/fork", emptyList(), body))
        SessionInfo.parse(o.getJSONObject("data"))
    }

    suspend fun compactSession(id: String) {
        send("POST", "/api/session/${enc(id)}/compact", emptyList(), JSONObject())
    }

    suspend fun setModel(id: String, model: ModelRef) {
        send("POST", "/api/session/${enc(id)}/model", emptyList(), JSONObject().put("model", model.toJson()))
    }

    suspend fun setAgent(id: String, agent: String) {
        send("POST", "/api/session/${enc(id)}/agent", emptyList(), JSONObject().put("agent", agent))
    }

    suspend fun sendPrompt(
        id: String,
        text: String,
        files: List<JSONObject> = emptyList(),
        delivery: String? = null,
        agents: List<JSONObject> = emptyList(),
        skills: List<JSONObject> = emptyList(),
    ) {
        val body = JSONObject().put("text", text)
        if (files.isNotEmpty()) body.put("files", JSONArray(files))
        if (agents.isNotEmpty()) body.put("agents", JSONArray(agents))
        if (skills.isNotEmpty()) body.put("skills", JSONArray(skills))
        if (delivery != null) body.put("delivery", delivery)
        send("POST", "/api/session/${enc(id)}/prompt", emptyList(), body)
    }

    suspend fun runCommand(id: String, name: String, text: String) {
        send("POST", "/api/session/${enc(id)}/command", emptyList(), JSONObject().put("name", name).put("text", text))
    }

    /** Returns whether the server actually interrupted an active execution. */
    suspend fun interrupt(id: String): Boolean = io {
        val o = JSONObject(send("POST", "/api/session/${enc(id)}/interrupt", emptyList(), JSONObject()))
        o.optBoolean("interrupted", false) ||
            o.optJSONObject("data")?.optBoolean("interrupted", false) == true
    }

    suspend fun getMessages(sessionId: String, limit: Int = 30, cursor: String? = null, order: String = "desc"): MessagesPage = io {
        val q = ArrayList<Pair<String, String>>()
        // The server rejects "cursor" combined with "order"/"limit": a cursor carries them itself.
        if (!cursor.isNullOrBlank()) {
            q += "cursor" to cursor
        } else {
            q += "limit" to limit.toString()
            q += "order" to order
        }
        val raw = get("/api/session/${enc(sessionId)}/message", q)
        val o = JSONObject(raw)
        val arr = o.optJSONArray("data") ?: JSONArray()
        val data = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
        val c = o.optJSONObject("cursor")
        MessagesPage(
            data,
            c?.optString("next")?.takeIf { it.isNotBlank() && it != "null" },
            c?.optString("previous")?.takeIf { it.isNotBlank() && it != "null" },
            raw.length,
        )
    }

    suspend fun getActiveSessions(): Set<String> = io {
        val o = JSONObject(get("/api/session/active"))
        val data = o.optJSONObject("data") ?: return@io emptySet<String>()
        data.keys().asSequence().toSet()
    }

    suspend fun getUsage(sessionId: String): ContextUsage? = io {
        runCatching {
            val o = JSONObject(get("/api/experimental/session/${enc(sessionId)}/context/usage"))
            ContextUsage.parse(o.getJSONObject("data"))
        }.getOrNull()
    }

    // ---- permissions -------------------------------------------------------

    suspend fun listPermissions(dir: String?): List<PermissionRequestInfo> = io {
        val o = JSONObject(get("/api/permission/request", loc(dir)))
        val arr = o.optJSONArray("data") ?: JSONArray()
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(PermissionRequestInfo::parse) }
    }

    suspend fun replyPermission(sessionId: String, requestId: String, decision: String) {
        send(
            "POST", "/api/session/${enc(sessionId)}/permission/${enc(requestId)}/reply", emptyList(),
            JSONObject().put("decision", decision)
        )
    }

    /** Public OpenCode Console model reference with voice prices absent from /api/model. */
    suspend fun fetchVoicePriceDoc(): String? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url("https://opencode.ai/docs/console/models.md").get().build()
            publicDocsClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull()
    }

    /** Stateless text generation with the server's default model (used for auto session titles). */
    suspend fun generateText(prompt: String): String = io {
        val o = JSONObject(send("POST", "/api/experimental/generate/text", emptyList(), JSONObject().put("prompt", prompt)))
        o.optJSONObject("data")?.optString("text").orEmpty()
    }

    /** Generate speech audio (mp3 bytes) for [text] using a speech-capable model. */
    suspend fun speech(model: ModelRef, text: String, format: String = "mp3"): ByteArray = withContext(Dispatchers.IO) {
        val url = urlBuilder("/api/experimental/generate/speech") ?: throw ApiException(0, "Некорректный адрес сервера: $baseUrl")
        val body = JSONObject().put("model", model.toJson()).put("text", text).put("format", format)
        val req = Request.Builder().url(url).auth().post(body.toString().toRequestBody(jsonType)).build()
        client.newCall(req).execute().use { resp ->
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            if (!resp.isSuccessful) throw errorFrom(resp, bytes.toString(Charsets.UTF_8))
            bytes
        }
    }

    // ---- worktrees ---------------------------------------------------------------------------

    suspend fun listWorktrees(projectID: String): List<WorktreeInfo> =
        io { parseWorktrees(get("/api/worktree", listOf("projectID" to projectID))) }

    suspend fun createWorktree(projectID: String, name: String? = null, branch: String? = null, from: String? = null): String? = io {
        val body = JSONObject().put("projectID", projectID)
        if (!name.isNullOrBlank()) body.put("name", name.trim())
        if (!branch.isNullOrBlank()) body.put("branch", branch.trim())
        if (!from.isNullOrBlank()) body.put("from", from.trim())
        parseWorktreeCreated(send("POST", "/api/worktree", emptyList(), body))
    }

    suspend fun removeWorktree(projectID: String, directory: String, force: Boolean = false) = withContext(Dispatchers.IO) {
        val url = urlBuilder("/api/worktree") ?: throw ApiException(0, "Некорректный адрес сервера: $baseUrl")
        val body = JSONObject().put("projectID", projectID).put("directory", directory).put("force", force).toString()
        val req = Request.Builder().url(url).auth().method("DELETE", body.toRequestBody(jsonType)).build()
        execute(req)
    }

    /** Raw JSON export of a session (portable transcript for sharing/backup). */
    suspend fun exportSession(sessionId: String): String = get("/api/experimental/session/${enc(sessionId)}/export")

    /** Transcribe recorded audio (base64) with the given audio-capable model. */
    suspend fun transcribe(model: ModelRef, audioBase64: String, mime: String = "audio/mp4", name: String = "voice.m4a"): String = io {
        val body = JSONObject()
            .put("model", model.toJson())
            .put("audio", JSONObject().put("data", audioBase64).put("mime", mime).put("name", name))
        val o = JSONObject(send("POST", "/api/experimental/generate/transcription", emptyList(), body))
        o.optJSONObject("data")?.optString("text").orEmpty()
    }

    // ---- external speech-to-text providers ---------------------------------

    private suspend fun voicePost(url: String, headers: Map<String, String>, body: RequestBody, provider: String): String =
        withContext(Dispatchers.IO) {
            val builder = Request.Builder().url(url).post(body)
            headers.forEach { (k, v) -> builder.header(k, v) }
            voiceClient.newCall(builder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw ApiException(resp.code, voiceErrorMessage(provider, resp.code, raw))
                raw
            }
        }

    private fun errorMessageOf(raw: String): String = runCatching {
        val o = JSONObject(raw)
        o.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
            ?: o.optString("message").takeIf { it.isNotBlank() }
            ?: o.optString("detail").takeIf { it.isNotBlank() }
    }.getOrNull().orEmpty()

    private fun voiceErrorMessage(provider: String, code: Int, raw: String): String {
        val msg = errorMessageOf(raw).take(240)
        return when (provider) {
            "deepseek_tts" -> when (code) {
                400 -> "DeepSeek TTS не принял текст (пустой текст или проверка контента)"
                401, 403 -> "Неверный API-ключ DeepSeek"
                402 -> "Недостаточно средств на счёте DeepSeek"
                413 -> "Текст слишком длинный для DeepSeek TTS"
                429 -> "Слишком много запросов к DeepSeek, повторите позже"
                503, 504 -> "DeepSeek TTS временно недоступен, повторите позже"
                else -> msg.ifBlank { "Ошибка DeepSeek TTS (HTTP $code)" }
            }
            "deepseek" -> when (code) {
                400 -> "DeepSeek ASR не принял аудио (нужен WAV/Ogg Opus до 8 МБ и 120 с)"
                401, 403 -> "Неверный API-ключ DeepSeek"
                402 -> "Недостаточно средств на счёте DeepSeek"
                413 -> "Аудио больше 8 МБ — сократите запись"
                429 -> "Слишком много запросов к DeepSeek, повторите позже"
                503, 504 -> "DeepSeek ASR временно недоступен, повторите позже"
                else -> msg.ifBlank { "Ошибка DeepSeek ASR (HTTP $code)" }
            }
            "google" -> when (code) {
                400 -> when {
                    msg.contains("API key", true) -> "Неверный API-ключ Google"
                    msg.contains("too long", true) || msg.contains("duration", true) -> "Запись длиннее минуты — Google Speech принимает короче"
                    msg.contains("language", true) -> "Google Speech не поддерживает выбранный язык"
                    else -> msg.ifBlank { "Google Speech не принял аудио (HTTP 400)" }
                }
                401, 403 -> "Проверьте API-ключ Google, включённый Speech-to-Text API и биллинг"
                429 -> "Превышена квота Google Speech, повторите позже"
                503 -> "Google Speech временно недоступен"
                else -> msg.ifBlank { "Ошибка Google Speech (HTTP $code)" }
            }
            else -> msg.ifBlank { "HTTP $code" }
        }
    }

    /**
     * DeepSeek Speech-to-Text: POST https://api.deepseek.com/v1/tools/asr
     * multipart/form-data, field "file", 16-bit PCM WAV or Ogg Opus, ≤ 8 MiB / ≤ 120 s.
     * Language is auto-detected; the response carries "text" and "duration_ms".
     */
    suspend fun transcribeDeepSeek(apiKey: String, wav: ByteArray): String = io {
        if (apiKey.isBlank()) throw ApiException(401, "Не указан API-ключ DeepSeek")
        if (wav.isEmpty()) throw ApiException(400, "Пустая запись")
        if (wav.size > DEEPSEEK_ASR_MAX_BYTES) throw ApiException(413, "Аудио больше 8 МБ — сократите запись")
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", "voice.wav", wav.toRequestBody("audio/wav".toMediaType()))
            .build()
        val raw = voicePost(
            "https://api.deepseek.com/v1/tools/asr",
            mapOf("Authorization" to "Bearer ${apiKey.trim()}"),
            body,
            "deepseek",
        )
        parseDeepSeekAsr(raw)
    }

    /**
     * DeepSeek Text-to-Speech: POST https://api.deepseek.com/v1/tools/tts
     * JSON {text, voice_id, format: wav, filter_markdown}; returns WAV bytes.
     */
    suspend fun synthesizeDeepSeek(apiKey: String, text: String, voiceId: String? = null): ByteArray {
        if (apiKey.isBlank()) throw ApiException(401, "Не указан API-ключ DeepSeek")
        val bodyText = deepSeekTtsTextLimit(text).trim()
        if (bodyText.isEmpty()) throw ApiException(400, "Пустой текст для озвучки")
        val requestBody = deepSeekTtsRequest(bodyText, voiceId).toRequestBody(jsonType)
        return withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("https://api.deepseek.com/v1/tools/tts")
                .header("Authorization", "Bearer ${apiKey.trim()}")
                .post(requestBody)
                .build()
            voiceClient.newCall(req).execute().use { resp ->
                val bytes = resp.body?.bytes() ?: ByteArray(0)
                if (!resp.isSuccessful) {
                    val raw = bytes.toString(Charsets.UTF_8)
                    throw ApiException(resp.code, voiceErrorMessage("deepseek_tts", resp.code, raw))
                }
                if (bytes.isEmpty()) throw ApiException(500, "DeepSeek TTS вернул пустое аудио")
                if (!isCompleteWav(bytes)) {
                    throw ApiException(502, "DeepSeek TTS вернул неполное или повреждённое аудио — повторите")
                }
                bytes
            }
        }
    }

    // ---- KIE AI (api.kie.ai) ------------------------------------------------

    private fun kieErrorMessage(code: Int, raw: String): String {
        val msg = runCatching { JSONObject(raw).optString("msg") }.getOrNull().orEmpty()
            .ifBlank { errorMessageOf(raw) }
            .take(240)
        return when (code) {
            401, 403 -> "Неверный API-ключ KIE"
            402 -> "Недостаточно кредитов на счёте KIE"
            422 -> msg.ifBlank { "KIE не принял параметры запроса" }
            429 -> "Слишком много запросов к KIE, повторите позже"
            433 -> "Превышен лимит суб-ключа KIE"
            455 -> "KIE временно недоступен, повторите позже"
            else -> msg.ifBlank { "Ошибка KIE (код $code)" }
        }
    }

    private suspend fun kieRequest(url: HttpUrl, method: String, apiKey: String, body: JSONObject? = null): String =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) throw ApiException(401, "Не указан API-ключ KIE")
            val builder = Request.Builder().url(url).header("Authorization", "Bearer ${apiKey.trim()}")
            if (method == "POST") {
                builder.post((body?.toString() ?: "{}").toRequestBody(jsonType))
            } else {
                builder.get()
            }
            voiceClient.newCall(builder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw ApiException(resp.code, kieErrorMessage(resp.code, raw))
                raw
            }
        }

    private fun kieChecked(raw: String): JSONObject {
        val o = runCatching { JSONObject(raw) }.getOrNull()
            ?: throw ApiException(502, "KIE вернул неожиданный ответ")
        val code = o.optInt("code", 200)
        if (code != 200) throw ApiException(code, kieErrorMessage(code, raw))
        return o
    }

    /** KIE catalog filtered by task type, e.g. "Speech to Text" or "Text to Speech". */
    suspend fun listKieModels(apiKey: String, taskType: String): List<KieVoiceModel> = io {
        val base = "https://api.kie.ai/api/v1/models".toHttpUrlOrNull()
            ?: throw ApiException(0, "Некорректный адрес KIE")
        val url = base.newBuilder().addQueryParameter("taskType", taskType).build()
        val raw = kieRequest(url, "GET", apiKey)
        kieChecked(raw)
        parseKieModels(raw)
    }

    /** KIE temporary file upload (base64 JSON); returns a public download URL. */
    private suspend fun uploadKieFile(
        apiKey: String,
        bytes: ByteArray,
        mime: String,
        fileName: String,
        uploadPath: String,
    ): String {
        if (bytes.isEmpty()) throw ApiException(400, "Пустой файл для KIE")
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val body = JSONObject()
            .put("base64Data", "data:$mime;base64,$b64")
            .put("uploadPath", uploadPath)
            .put("fileName", fileName)
        val url = "https://kieai.redpandaai.co/api/file-base64-upload".toHttpUrlOrNull()
            ?: throw ApiException(0, "Некорректный адрес загрузки KIE")
        val raw = kieRequest(url, "POST", apiKey, body)
        val o = runCatching { JSONObject(raw) }.getOrNull()
            ?: throw ApiException(502, "KIE не принял файл")
        val code = o.optInt("code", 200)
        if (o.optBoolean("success", true).not() || code != 200) {
            throw ApiException(code, kieErrorMessage(code, raw))
        }
        val downloadUrl = o.optJSONObject("data")?.optString("downloadUrl").orEmpty()
        if (downloadUrl.isBlank()) throw ApiException(502, "KIE не вернул ссылку на загруженный файл")
        return downloadUrl
    }

    private suspend fun createKieTask(apiKey: String, model: String, input: JSONObject): String {
        val url = "https://api.kie.ai/api/v1/jobs/createTask".toHttpUrlOrNull()
            ?: throw ApiException(0, "Некорректный адрес KIE")
        val body = JSONObject().put("model", model).put("input", input)
        val raw = kieRequest(url, "POST", apiKey, body)
        val o = kieChecked(raw)
        val taskId = o.optJSONObject("data")?.optString("taskId").orEmpty()
        if (taskId.isBlank()) throw ApiException(502, "KIE не вернул taskId")
        return taskId
    }

    private suspend fun getKieTask(apiKey: String, taskId: String): KieTaskInfo {
        val base = "https://api.kie.ai/api/v1/jobs/recordInfo".toHttpUrlOrNull()
            ?: throw ApiException(0, "Некорректный адрес KIE")
        val url = base.newBuilder().addQueryParameter("taskId", taskId).build()
        val raw = kieRequest(url, "GET", apiKey)
        val o = kieChecked(raw)
        val data = o.optJSONObject("data")
            ?: throw ApiException(502, "KIE вернул пустой статус задачи")
        return parseKieTask(data)
    }

    private suspend fun waitKieTask(apiKey: String, taskId: String, timeoutMs: Long): KieTaskInfo {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val info = getKieTask(apiKey, taskId)
            when (info.state.lowercase()) {
                "success" -> return info
                "fail" -> throw ApiException(
                    502,
                    "KIE: " + info.failMsg.ifBlank { info.failCode.ifBlank { "задача завершилась ошибкой" } },
                )
            }
            if (System.currentTimeMillis() >= deadline) throw ApiException(504, "KIE не ответил вовремя")
            delay(2_000)
        }
    }

    private suspend fun downloadKieResult(url: String): ByteArray = withContext(Dispatchers.IO) {
        val u = url.toHttpUrlOrNull() ?: throw ApiException(502, "Некорректная ссылка на результат KIE")
        val req = Request.Builder().url(u).get().build()
        voiceClient.newCall(req).execute().use { resp ->
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            if (!resp.isSuccessful) {
                throw ApiException(resp.code, "Не удалось скачать результат KIE (HTTP ${resp.code})")
            }
            bytes
        }
    }

    /**
     * KIE speech-to-text: uploads the recording to the temporary file service, creates a
     * task for [model] (e.g. nvidia/nemotron-3-5-transcribe) and polls until the transcript is ready.
     */
    suspend fun transcribeKie(apiKey: String, model: String, wav: ByteArray): String = io {
        if (apiKey.isBlank()) throw ApiException(401, "Не указан API-ключ KIE")
        val audioUrl = uploadKieFile(apiKey, wav, "audio/wav", "voice.wav", "audio/user-uploads")
        val taskId = createKieTask(
            apiKey,
            model,
            JSONObject().put("audio_url", audioUrl),
        )
        val info = waitKieTask(apiKey, taskId, 180_000)
        if (info.text.isNotBlank()) info.text
        else throw ApiException(502, "KIE не вернул текст распознавания")
    }

    /**
     * KIE text-to-speech: creates a task for [model], polls it and downloads the audio bytes.
     * Supports ElevenLabs (single voice/dialogue) and Gemini TTS models.
     */
    suspend fun synthesizeKie(apiKey: String, model: String, text: String, voice: String? = null): ByteArray = io {
        if (apiKey.isBlank()) throw ApiException(401, "Не указан API-ключ KIE")
        val bodyText = text.trim()
        if (bodyText.isEmpty()) throw ApiException(400, "Пустой текст для озвучки")
        val taskId = createKieTask(apiKey, model, kieSpeechInput(model, bodyText, voice))
        val info = waitKieTask(apiKey, taskId, 240_000)
        val audioUrl = info.urls.firstOrNull() ?: throw ApiException(502, "KIE не вернул аудио")
        val bytes = downloadKieResult(audioUrl)
        if (bytes.isEmpty()) throw ApiException(502, "KIE вернул пустое аудио")
        bytes
    }

    /**
     * Google Cloud Speech-to-Text: POST https://speech.googleapis.com/v1/speech:recognize?key=…
     * Send mono 16-bit LINEAR16 WAV inline; the API key stays out of error messages and logs.
     */
    suspend fun transcribeGoogle(apiKey: String, language: String, wav: ByteArray, sampleRate: Int = 16_000): String = io {
        if (apiKey.isBlank()) throw ApiException(401, "Не указан API-ключ Google")
        if (wav.isEmpty()) throw ApiException(400, "Пустая запись")
        val url = "https://speech.googleapis.com/v1/speech:recognize"
        val b64 = Base64.encodeToString(wav, Base64.NO_WRAP)
        val body = googleSpeechRequest(b64, language, sampleRate).toRequestBody(jsonType)
        val raw = voicePost(url, mapOf("X-Goog-Api-Key" to apiKey.trim()), body, "google")
        parseGoogleSpeech(raw)
    }

    // ---- forms / inbox / diff / revert / saved permissions / vcs / automations ------------

    suspend fun listForms(sessionId: String): List<FormInfo> =
        io { parseForms(JSONObject(get("/api/session/${enc(sessionId)}/form"))) }

    suspend fun replyForm(sessionId: String, formId: String, answer: JSONObject) {
        send("POST", "/api/session/${enc(sessionId)}/form/${enc(formId)}/reply", emptyList(), JSONObject().put("answer", answer))
    }

    suspend fun cancelForm(sessionId: String, formId: String) {
        send("DELETE", "/api/session/${enc(sessionId)}/form/${enc(formId)}")
    }

    suspend fun listInbox(sessionId: String): List<InboxItem> =
        io { parseInbox(JSONObject(get("/api/session/${enc(sessionId)}/inbox"))) }

    suspend fun setInboxDelivery(sessionId: String, inboxId: String, delivery: String) {
        send("PATCH", "/api/session/${enc(sessionId)}/inbox/${enc(inboxId)}", emptyList(), JSONObject().put("delivery", delivery))
    }

    suspend fun deleteInbox(sessionId: String, inboxId: String) {
        send("DELETE", "/api/session/${enc(sessionId)}/inbox/${enc(inboxId)}")
    }

    suspend fun sessionDiff(sessionId: String): List<FileDiff> =
        io { parseFileDiffs(JSONObject(get("/api/session/${enc(sessionId)}/diff"))) }

    /** Stage a revert of the changes made by [messageID] (working tree files included). */
    suspend fun stageRevert(sessionId: String, messageID: String, files: Boolean = true) {
        send("POST", "/api/session/${enc(sessionId)}/revert/stage", emptyList(), JSONObject().put("messageID", messageID).put("files", files))
    }

    suspend fun commitRevert(sessionId: String) {
        send("POST", "/api/session/${enc(sessionId)}/revert/commit", emptyList(), JSONObject())
    }

    suspend fun clearRevert(sessionId: String) {
        send("DELETE", "/api/session/${enc(sessionId)}/revert")
    }

    suspend fun listSavedPermissions(projectID: String? = null): List<SavedPermission> = io {
        val q = if (projectID.isNullOrBlank()) emptyList() else listOf("projectID" to projectID)
        parseSavedPermissions(JSONObject(get("/api/permission/saved", q)))
    }

    suspend fun deleteSavedPermission(id: String) {
        send("DELETE", "/api/permission/saved/${enc(id)}")
    }

    suspend fun vcsStatus(dir: String?): List<VcsStatusFile> = io { parseVcsStatus(JSONObject(get("/api/vcs/status", loc(dir)))) }
    suspend fun vcsDiff(dir: String?): List<FileDiff> = io { parseFileDiffs(JSONObject(get("/api/vcs/diff", loc(dir)))) }
    suspend fun vcsBranch(dir: String?): VcsBranchInfo = io { parseVcsBranch(JSONObject(get("/api/vcs/branch", loc(dir)))) }

    suspend fun listAutomations(dir: String?): List<AutomationInfo> =
        io { parseAutomations(JSONObject(get("/api/experimental/automation", loc(dir)))) }

    suspend fun pauseAutomation(id: String) {
        send("POST", "/api/experimental/automation/${enc(id)}/pause", emptyList(), JSONObject())
    }

    suspend fun resumeAutomation(id: String) {
        send("POST", "/api/experimental/automation/${enc(id)}/resume", emptyList(), JSONObject())
    }

    suspend fun runAutomation(id: String) {
        send("POST", "/api/experimental/automation/${enc(id)}/run", emptyList(), JSONObject())
    }

    suspend fun deleteAutomation(id: String) {
        send("DELETE", "/api/experimental/automation/${enc(id)}")
    }

    suspend fun fsFind(dir: String?, query: String, limit: Int = 40): List<FsEntry> = io {
        val q = ArrayList<Pair<String, String>>()
        if (!dir.isNullOrBlank()) q += "location[directory]" to dir
        q += "query" to query
        q += "limit" to limit.toString()
        parseFsEntries(JSONObject(get("/api/fs/find", q)))
    }

    // ---- PTY (interactive terminal), providers / integrations, blobs, import, fs write ------

    suspend fun createPty(command: String, args: List<String>, cwd: String?, title: String = "Терминал"): PtyInfo? = io {
        val body = JSONObject().put("command", command).put("title", title)
        body.put("args", JSONArray().apply { args.forEach { put(it) } })
        if (!cwd.isNullOrBlank()) body.put("cwd", cwd)
        parsePty(JSONObject(send("POST", "/api/pty", emptyList(), body)))
    }

    /** Single-use WebSocket ticket for [ptyId] (requires the x-opencode-ticket: 1 guard header). */
    suspend fun ptyTicket(ptyId: String): String = withContext(Dispatchers.IO) {
        val url = urlBuilder("/api/pty/${enc(ptyId)}/connect-token") ?: throw ApiException(0, "Некорректный адрес сервера: $baseUrl")
        val req = Request.Builder().url(url).auth().header("x-opencode-ticket", "1")
            .post("{}".toRequestBody(jsonType)).build()
        val o = JSONObject(execute(req))
        o.optJSONObject("data")?.optString("ticket").orEmpty()
    }

    suspend fun resizePty(ptyId: String, rows: Int, cols: Int) {
        send("PUT", "/api/pty/${enc(ptyId)}", emptyList(), JSONObject().put("size", JSONObject().put("rows", rows).put("cols", cols)))
    }

    suspend fun deletePty(ptyId: String) {
        runCatching { send("DELETE", "/api/pty/${enc(ptyId)}") }
    }

    fun ptySocketUrl(ptyId: String, ticket: String): String? {
        val u = urlBuilder("/api/pty/$ptyId/connect", listOf("ticket" to ticket)) ?: return null
        return u.toString().replaceFirst("http", "ws")
    }

    fun openWebSocket(url: String, listener: okhttp3.WebSocketListener): okhttp3.WebSocket =
        client.newWebSocket(Request.Builder().url(url).build(), listener)

    suspend fun listProviders(dir: String?): List<ProviderInfo> = io { parseProviders(JSONObject(get("/api/provider", loc(dir)))) }

    suspend fun listIntegrations(dir: String?): List<IntegrationInfo> = io { parseIntegrations(JSONObject(get("/api/integration", loc(dir)))) }

    suspend fun listArtifacts(dir: String?, sessionId: String? = null): List<ArtifactInfo> = io {
        val q = ArrayList<Pair<String, String>>()
        if (!dir.isNullOrBlank()) q += "location[directory]" to dir
        if (!sessionId.isNullOrBlank()) q += "sessionID" to sessionId
        parseArtifacts(JSONObject(get("/api/experimental/artifacts", q)))
    }

    suspend fun listBlobs(sessionID: String? = null, limit: Int = 60): List<BlobInfo> = io {
        val q = ArrayList<Pair<String, String>>()
        if (!sessionID.isNullOrBlank()) q += "sessionID" to sessionID
        q += "limit" to limit.toString()
        parseBlobs(JSONObject(get("/api/experimental/blob", q)))
    }

    suspend fun fetchBlobContent(blobID: String): ByteArray? = fetchBytes("/api/experimental/blob/${enc(blobID)}/content")

    /** Import a session from an exported JSON document (`{data:{info,messages}}` or `{info,messages}`). */
    suspend fun importSession(exportJson: String): String = io {
        val root = JSONObject(exportJson)
        val data = root.optJSONObject("data") ?: root
        val info = data.optJSONObject("info") ?: throw ApiException(0, "В файле нет info сессии")
        val messages = data.optJSONArray("messages") ?: JSONArray()
        val res = JSONObject(send("POST", "/api/experimental/session/import", emptyList(), JSONObject().put("info", info).put("messages", messages)))
        res.optJSONObject("data")?.optString("id").orEmpty()
    }

    /** Write text to a project file (raw body, path relative to the location directory). */
    suspend fun fsWrite(dir: String?, path: String, content: String) = fsWriteBytes(dir, path, content.toByteArray(Charsets.UTF_8))

    /** Write raw bytes (attachments, images) to a project file. */
    suspend fun fsWriteBytes(dir: String?, path: String, content: ByteArray) = withContext(Dispatchers.IO) {
        val q = ArrayList<Pair<String, String>>()
        if (!dir.isNullOrBlank()) q += "location[directory]" to dir
        q += "path" to path
        val url = urlBuilder("/api/experimental/fs/write", q) ?: throw ApiException(0, "Некорректный адрес сервера: $baseUrl")
        val req = Request.Builder().url(url).auth()
            .post(content.toRequestBody("application/octet-stream".toMediaType()))
            .build()
        execute(req)
    }

    // ---- filesystem (project file explorer) --------------------------------

    suspend fun fsList(dir: String?, path: String? = null): List<FsEntry> = io {
        val q = ArrayList<Pair<String, String>>()
        if (!dir.isNullOrBlank()) q += "location[directory]" to dir
        if (!path.isNullOrBlank()) q += "path" to path
        parseFsEntries(JSONObject(get("/api/fs/list", q)))
    }

    suspend fun fsRead(dir: String?, path: String): FsFile = withContext(Dispatchers.IO) {
        val rel = ExplorerFiles.normalizeRel(path)
        val base = baseUrl.toHttpUrlOrNull() ?: throw ApiException(0, "Некорректный адрес сервера: $baseUrl")
        val b = base.newBuilder().addPathSegment("api").addPathSegment("fs").addPathSegment("read")
        rel.split('/').forEach { seg -> if (seg.isNotEmpty()) b.addPathSegment(seg) }
        if (!dir.isNullOrBlank()) b.addQueryParameter("location[directory]", dir)
        val req = Request.Builder().url(b.build()).auth().get().build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.bytes() ?: ByteArray(0)
            if (!resp.isSuccessful) throw errorFrom(resp, body.toString(Charsets.UTF_8))
            FsFile(body, resp.header("Content-Type"))
        }
    }

    // ---- shell jobs (used by the local-site relay in the built-in browser) ---

    suspend fun createShell(command: String, timeoutMs: Long = 30000, dir: String? = null): String = io {
        val body = JSONObject().put("command", command).put("timeout", timeoutMs)
        val o = JSONObject(send("POST", "/api/shell", loc(dir), body))
        o.getJSONObject("data").getString("id")
    }

    suspend fun getShell(id: String, dir: String? = null): ShellJobInfo = io {
        val o = JSONObject(get("/api/shell/${enc(id)}", loc(dir))).getJSONObject("data")
        ShellJobInfo(
            id = o.optString("id"),
            status = o.optString("status"),
            exit = if (o.has("exit") && !o.isNull("exit")) o.optInt("exit") else null,
        )
    }

    suspend fun getShellOutput(
        id: String,
        cursor: Long = 0,
        limit: Int = 1_500_000,
        dir: String? = null,
    ): ShellOutputPage = io {
        val q = ArrayList<Pair<String, String>>()
        if (cursor > 0) q += "cursor" to cursor.toString()
        q += "limit" to limit.toString()
        q += loc(dir)
        val o = JSONObject(get("/api/shell/${enc(id)}/output", q)).getJSONObject("data")
        ShellOutputPage(
            output = o.optString("output"),
            cursor = o.optLong("cursor"),
            size = o.optLong("size"),
            truncated = o.optBoolean("truncated"),
        )
    }

    suspend fun deleteShell(id: String, dir: String? = null) {
        runCatching { send("DELETE", "/api/shell/${enc(id)}", loc(dir)) }
    }

    /** Run one non-interactive shell command on the server and return its merged output. */
    suspend fun shellExec(command: String, timeoutMs: Long = 30000, waitMs: Long = 35000): String {
        val id = createShell(command, timeoutMs)
        try {
            val deadline = System.currentTimeMillis() + waitMs
            var job = getShell(id)
            while (job.status == "running" && System.currentTimeMillis() < deadline) {
                delay(60)
                job = getShell(id)
            }
            if (job.status == "running") throw ApiException(0, "Команда на компьютере не завершилась вовремя")
            val sb = StringBuilder()
            var cursor = 0L
            var guard = 0
            while (guard++ < 60) {
                val page = getShellOutput(id, cursor)
                if (page.output.isNotEmpty()) sb.append(page.output)
                if (page.cursor <= cursor || page.cursor >= page.size) break
                cursor = page.cursor
            }
            return sb.toString()
        } finally {
            deleteShell(id)
        }
    }

    // ---- raw bytes (images / media) ---------------------------------------

    suspend fun fetchBytes(path: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val base = baseUrl.toHttpUrlOrNull() ?: return@runCatching null
            val url = if (path.startsWith("http")) path.toHttpUrlOrNull() ?: return@runCatching null else base.resolve(path) ?: return@runCatching null
            client.newCall(Request.Builder().url(url).auth().get().build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.bytes() else null
            }
        }.getOrNull()
    }

    // ---- pairing -----------------------------------------------------------

    /** Redeems a short-lived pairing code (no password required) and returns the session token. */
    suspend fun redeemPairing(code: String): String = withContext(Dispatchers.IO) {
        val url = urlBuilder("/auth/connect/${code.trim()}") ?: throw ApiException(0, "Некорректный адрес сервера: $baseUrl")
        val body = execute(Request.Builder().url(url).header("Accept", "application/json").get().build())
        JSONObject(body).optString("token").ifBlank { throw ApiException(401, "Код недействителен или истёк") }
    }

    // ---- SSE ---------------------------------------------------------------

    /**
     * Server-sent events stream. [typeFilter] and [sessionFilter] are evaluated on the IO reader
     * before the JSON is emitted to the UI: in the background only notification-critical event
     * types pass, and chat-only events of other sessions are dropped before reaching main.
     */
    fun events(
        typeFilter: (String) -> Boolean = { true },
        sessionFilter: (type: String, sessionId: String?) -> Boolean = { _, _ -> true },
    ): Flow<JSONObject> = callbackFlow {
        val url = urlBuilder("/api/event") ?: run {
            close(ApiException(0, "Некорректный адрес сервера"))
            return@callbackFlow
        }
        val request = Request.Builder().url(url).auth().header("Accept", "text/event-stream").get().build()
        val call: Call = sseClient.newCall(request)
        val job = launch(Dispatchers.IO) {
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val body = resp.body?.string() ?: ""
                        close(errorFrom(resp, body))
                        return@use
                    }
                    val source = resp.body?.source()
                    if (source == null) {
                        close(IOException("Пустой поток событий"))
                        return@use
                    }
                    val data = StringBuilder()
                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        when {
                            line.startsWith("data:") -> {
                                if (data.isNotEmpty()) data.append('\n')
                                data.append(line.removePrefix("data:").trimStart())
                            }
                            line.isEmpty() -> {
                                if (data.isNotEmpty()) {
                                    val raw = data.toString()
                                    data.clear()
                                    val type = peekSseEventType(raw)
                                    if (type == null || typeFilter(type)) {
                                        val obj = runCatching { JSONObject(raw) }.getOrNull()
                                        if (obj != null) {
                                            val sid = obj.optJSONObject("data")?.optString("sessionID")?.takeIf { it.isNotBlank() }
                                            if (sessionFilter(type.orEmpty(), sid)) trySend(obj)
                                        }
                                    }
                                }
                            }
                            // comments / heartbeat lines are ignored
                        }
                    }
                    close(IOException("Поток событий завершён сервером"))
                }
            } catch (e: Exception) {
                if (!isClosedForSend) close(e)
            }
        }
        awaitClose {
            job.cancel()
            call.cancel()
        }
    }

    // Path segments are encoded by HttpUrl.Builder.addPathSegment; ids are passed as-is.
    private fun enc(s: String): String = s
}

/** Cheap peek at the top-level `"type":"…"` of an SSE data line without parsing the JSON. */
fun peekSseEventType(raw: String): String? {
    for (marker in listOf("\"type\":\"", "\"type\": \"")) {
        val idx = raw.indexOf(marker)
        if (idx >= 0) {
            val start = idx + marker.length
            val end = raw.indexOf('"', start)
            if (end > start) return raw.substring(start, end)
        }
    }
    return null
}

fun normalizeServerUrl(input: String): String {
    var s = input.trim().trimEnd('/')
    if (s.isEmpty()) return ""
    if (!s.startsWith("http://", true) && !s.startsWith("https://", true)) {
        val host = LocalSites.hostOf("http://$s")
        s = (if (LocalSites.isLocalHost(host)) "http://" else "https://") + s
    }
    return s
}
