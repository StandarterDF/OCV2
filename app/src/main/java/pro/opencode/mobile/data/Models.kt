package pro.opencode.mobile.data

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

internal fun JSONObject.str(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val v = opt(key)
    return if (v is String) v else null
}

internal fun JSONObject.strOr(key: String, fallback: String = ""): String = str(key) ?: fallback

internal fun JSONObject.longOr(key: String, fallback: Long = 0L): Long {
    if (!has(key) || isNull(key)) return fallback
    return when (val v = opt(key)) {
        is Number -> v.toLong()
        is String -> v.toLongOrNull() ?: fallback
        else -> fallback
    }
}

internal fun JSONObject.doubleOr(key: String, fallback: Double = 0.0): Double {
    if (!has(key) || isNull(key)) return fallback
    return when (val v = opt(key)) {
        is Number -> v.toDouble()
        is String -> v.toDoubleOrNull() ?: fallback
        else -> fallback
    }
}

internal fun JSONObject.obj(key: String): JSONObject? = if (has(key) && !isNull(key)) optJSONObject(key) else null
internal fun JSONObject.arr(key: String): JSONArray? = if (has(key) && !isNull(key)) optJSONArray(key) else null

// ---------------------------------------------------------------------------
// Models / agents / providers
// ---------------------------------------------------------------------------

@Immutable
data class ModelRef(val id: String, val providerID: String, val variant: String? = null) {
    val key: String get() = "$providerID/$id" + (variant?.let { "#$it" } ?: "")

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("providerID", providerID)
        if (!variant.isNullOrEmpty()) put("variant", variant)
    }

    companion object {
        fun parse(o: JSONObject?): ModelRef? {
            if (o == null) return null
            val id = o.str("id") ?: return null
            val provider = o.str("providerID") ?: return null
            return ModelRef(id, provider, o.str("variant")?.takeIf { it.isNotBlank() })
        }
    }
}

data class ModelInfo(
    val id: String,
    val modelID: String,
    val providerID: String,
    val providerName: String,
    val name: String,
    val variants: List<String>,
    val defaultVariant: String?,
    val enabled: Boolean,
    val status: String,
    val contextLimit: Long,
    val inputLimit: Long,
    val outputLimit: Long,
    val costIn: Double,
    val costOut: Double,
    val costCacheRead: Double = 0.0,
    val costCacheWrite: Double = 0.0,
    val inputModalities: List<String>,
    val type: String = "chat",
) {
    val ref: ModelRef get() = ModelRef(modelID, providerID)
    val key: String get() = "$providerID/$modelID"

    companion object {
        fun parse(o: JSONObject, providers: Map<String, String> = emptyMap()): ModelInfo {
            val providerID = o.strOr("providerID")
            val variants = o.arr("variants")?.let { a ->
                (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.str("id") }
            } ?: emptyList()
            val limit = o.obj("limit")
            val cost = o.arr("cost")?.optJSONObject(0)
            val caps = o.obj("capabilities")
            val inputs = caps?.arr("input")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
            return ModelInfo(
                id = o.strOr("id"),
                modelID = o.strOr("modelID", o.strOr("id")),
                providerID = providerID,
                providerName = providers[providerID] ?: providerID,
                name = o.strOr("name", o.strOr("modelID", o.strOr("id"))),
                variants = variants,
                defaultVariant = o.obj("experimental")?.str("defaultVariant"),
                enabled = o.optBoolean("enabled", true),
                status = o.strOr("status", "active"),
                contextLimit = limit?.longOr("context") ?: 0L,
                inputLimit = limit?.longOr("input") ?: 0L,
                outputLimit = limit?.longOr("output") ?: 0L,
                costIn = cost?.doubleOr("input") ?: 0.0,
                costOut = cost?.doubleOr("output") ?: 0.0,
                costCacheRead = cost?.obj("cache")?.doubleOr("read") ?: 0.0,
                costCacheWrite = cost?.obj("cache")?.doubleOr("write") ?: 0.0,
                inputModalities = inputs,
                type = o.strOr("type", "chat"),
            )
        }
    }
}

/** Models that should be offered in pickers: not hidden by the user. */
fun visibleModels(models: List<ModelInfo>, hidden: Set<String>): List<ModelInfo> =
    models.filter { it.key !in hidden }

data class AgentInfo(
    val id: String,
    val name: String,
    val description: String,
    val mode: String,
    val hidden: Boolean,
    val color: String?,
    val model: ModelRef?,
) {
    val isPrimary: Boolean get() = mode == "primary" || mode == "all"

    companion object {
        fun parse(o: JSONObject) = AgentInfo(
            id = o.strOr("id"),
            name = o.strOr("name", o.strOr("id")),
            description = o.strOr("description"),
            mode = o.strOr("mode", "all"),
            hidden = o.optBoolean("hidden", false),
            color = o.str("color"),
            model = ModelRef.parse(o.obj("model")),
        )
    }
}

/** A skill from GET /api/skill (only the fields the @ menu needs; the SKILL.md body is not kept). */
data class SkillInfo(
    val id: String,
    val name: String,
    val description: String,
)

/** A built-in / plugin command from GET /api/command. */
data class CommandInfo(
    val name: String,
    val description: String,
)

fun parseSkills(o: JSONObject): List<SkillInfo> {
    val arr = o.optJSONArray("data") ?: JSONArray()
    return (0 until arr.length()).mapNotNull { i ->
        val s = arr.optJSONObject(i) ?: return@mapNotNull null
        val id = s.strOr("id").ifBlank { s.strOr("name") }
        if (id.isBlank()) null else SkillInfo(id, s.strOr("name", id), s.strOr("description"))
    }
}

fun parseCommands(o: JSONObject): List<CommandInfo> {
    val arr = o.optJSONArray("data") ?: JSONArray()
    return (0 until arr.length()).mapNotNull { i ->
        val c = arr.optJSONObject(i) ?: return@mapNotNull null
        val name = c.strOr("name")
        if (name.isBlank()) null else CommandInfo(name, c.strOr("description"))
    }
}

data class ProjectInfo(
    val id: String,
    val name: String,
    val canonical: String,
    val iconColor: String?,
    val iconUrl: String?,
    val created: Long,
    val updated: Long,
    val active: Long,
) {
    companion object {
        fun parse(o: JSONObject): ProjectInfo {
            val icon = o.obj("icon")
            val time = o.obj("time")
            val canonical = o.strOr("canonical")
            val name = o.str("name")?.takeIf { it.isNotBlank() }
                ?: canonical.trimEnd('\\', '/').substringAfterLast('\\').substringAfterLast('/')
                    .ifBlank { canonical }
            return ProjectInfo(
                id = o.strOr("id"),
                name = name,
                canonical = canonical,
                iconColor = icon?.str("color") ?: icon?.str("override"),
                iconUrl = icon?.str("url"),
                created = time?.longOr("created") ?: 0L,
                updated = time?.longOr("updated") ?: 0L,
                active = time?.longOr("active") ?: 0L,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Sessions
// ---------------------------------------------------------------------------

@Immutable
data class TokenUsage(
    val input: Long = 0,
    val output: Long = 0,
    val reasoning: Long = 0,
    val cacheRead: Long = 0,
    val cacheWrite: Long = 0,
) {
    val total: Long get() = input + output + reasoning + cacheRead + cacheWrite

    operator fun plus(other: TokenUsage): TokenUsage = TokenUsage(
        input = input + other.input,
        output = output + other.output,
        reasoning = reasoning + other.reasoning,
        cacheRead = cacheRead + other.cacheRead,
        cacheWrite = cacheWrite + other.cacheWrite,
    )

    companion object {
        val ZERO = TokenUsage()
        fun parse(o: JSONObject?): TokenUsage {
            if (o == null) return ZERO
            val cache = o.obj("cache")
            return TokenUsage(
                input = o.longOr("input"),
                output = o.longOr("output"),
                reasoning = o.longOr("reasoning"),
                cacheRead = cache?.longOr("read") ?: 0L,
                cacheWrite = cache?.longOr("write") ?: 0L,
            )
        }
    }
}

data class SessionInfo(
    val id: String,
    val title: String,
    val projectID: String,
    val parentID: String?,
    val agent: String?,
    val model: ModelRef?,
    val cost: Double,
    val tokens: TokenUsage,
    val created: Long,
    val updated: Long,
    val archived: Long?,
    val locationDir: String,
    val outcome: String?,
    val subpath: String?,
    /** True when the session ruleset allows everything: tool permission requests are auto-approved. */
    val autoApprove: Boolean = false,
    /** Last idle transition (turn finished) reported by the server. */
    val idle: Long? = null,
    /** Idle transition the viewer has already marked as viewed. */
    val viewed: Long? = null,
) {
    val displayTitle: String get() = title.ifBlank { "Без названия" }
    val isArchived: Boolean get() = archived != null && archived > 0
    /** A finished turn newer than the last viewed idle transition is an unread reply. */
    val hasUnreadReply: Boolean
        get() = parentID == null && !isArchived && idle != null && idle > (viewed ?: 0L)

    companion object {
        /**
         * A session-level auto-approve ruleset is stored as [{action:"*", resource:"*", effect:"allow"}]
         * (the server may normalise a single rule to an object, so both shapes are accepted).
         */
        fun parseAutoApprove(o: JSONObject): Boolean {
            val rules = ArrayList<JSONObject>()
            when (val p = o.opt("permissions")) {
                is JSONObject -> rules.add(p)
                is JSONArray -> for (i in 0 until p.length()) p.optJSONObject(i)?.let { rules.add(it) }
            }
            return rules.any {
                it.str("effect") == "allow" &&
                    (it.str("action") == "*" || it.str("action") == "**") &&
                    (it.str("resource") == "*" || it.str("resource") == "**")
            }
        }

        fun parse(o: JSONObject): SessionInfo {
            val time = o.obj("time")
            return SessionInfo(
                id = o.strOr("id"),
                title = o.strOr("title"),
                projectID = o.strOr("projectID"),
                parentID = o.str("parentID"),
                agent = o.str("agent"),
                model = ModelRef.parse(o.obj("model")),
                cost = o.doubleOr("cost"),
                tokens = TokenUsage.parse(o.obj("tokens")),
                created = time?.longOr("created") ?: 0L,
                updated = time?.longOr("updated") ?: 0L,
                archived = time?.let { if (it.has("archived") && !it.isNull("archived")) it.longOr("archived") else null },
                locationDir = o.obj("location")?.strOr("directory") ?: "",
                outcome = o.str("outcome"),
                subpath = o.str("subpath"),
                autoApprove = parseAutoApprove(o),
                idle = time?.let { if (it.has("idle") && !it.isNull("idle")) it.longOr("idle") else null },
                viewed = time?.let { if (it.has("viewed") && !it.isNull("viewed")) it.longOr("viewed") else null },
            )
        }
    }
}

/**
 * Tokens spent by [session]: for a root session the whole subagent tree is included,
 * while a subagent child shows only what that concrete child spent itself.
 */
fun sessionTokensWithSubagents(session: SessionInfo, descendants: List<SessionInfo>): TokenUsage {
    if (session.parentID != null) return session.tokens
    return descendants.fold(session.tokens) { acc, child -> acc + child.tokens }
}

data class SessionsPage(val data: List<SessionInfo>, val nextCursor: String?, val prevCursor: String?)

fun parseSessionsPage(o: JSONObject): SessionsPage {
    val arr = o.arr("data") ?: JSONArray()
    val data = (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(SessionInfo::parse) }
    val cursor = o.obj("cursor")
    return SessionsPage(data, cursor?.str("next"), cursor?.str("previous"))
}

// ---------------------------------------------------------------------------
// MCP / permissions / misc
// ---------------------------------------------------------------------------

data class McpServer(
    val name: String,
    val title: String?,
    val status: String,
    val error: String?,
) {
    val isConnected: Boolean get() = status == "connected"
    val isDisabled: Boolean get() = status == "disabled"

    companion object {
        fun parse(o: JSONObject): McpServer {
            val st = o.obj("status")
            return McpServer(
                name = o.strOr("name"),
                title = o.str("title"),
                status = st?.strOr("status", "disabled") ?: "disabled",
                error = st?.str("error"),
            )
        }
    }
}

data class PermissionRequestInfo(
    val id: String,
    val sessionID: String,
    val action: String,
    val resources: List<String>,
    val save: List<String>,
    val message: String?,
    val metadata: String?,
) {
    companion object {
        fun parse(o: JSONObject): PermissionRequestInfo {
            val res = o.arr("resources")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
            val save = o.arr("save")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
            return PermissionRequestInfo(
                id = o.strOr("id"),
                sessionID = o.strOr("sessionID"),
                action = o.strOr("action"),
                resources = res,
                save = save,
                message = o.str("message"),
                metadata = o.obj("metadata")?.toString(),
            )
        }
    }
}

@Immutable
data class FileDiff(
    val file: String,
    val patch: String,
    val additions: Int,
    val deletions: Int,
    val status: String,
) {
    companion object {
        fun parse(o: JSONObject) = FileDiff(
            file = o.strOr("file"),
            patch = o.strOr("patch"),
            additions = o.longOr("additions").toInt(),
            deletions = o.longOr("deletions").toInt(),
            status = o.strOr("status", "modified"),
        )

        fun listFromMetadata(metadata: JSONObject?): List<FileDiff> {
            val arr = metadata?.arr("files") ?: return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.takeIf { it.has("file") || it.has("patch") }?.let(::parse)
            }
        }
    }
}

data class ServerInfo(
    val version: String,
    val hostname: String?,
    val urls: List<String>,
    val pid: Long,
) {
    companion object {
        fun parse(o: JSONObject): ServerInfo {
            val urls = o.arr("urls")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
            return ServerInfo(o.strOr("version"), o.str("hostname"), urls, o.longOr("pid"))
        }
    }
}

data class ContextUsage(
    val estimatedTotal: Long,
    val limit: Long,
    val measured: Long,
    val compactionCount: Int,
    val cacheRead: Long,
    val cacheWrite: Long,
) {
    val fraction: Float
        get() = if (limit > 0) (estimatedTotal.toFloat() / limit.toFloat()).coerceIn(0f, 1f) else 0f
    val percent: Int get() = (fraction * 100).toInt()

    companion object {
        fun parse(o: JSONObject): ContextUsage {
            val window = o.obj("window")
            val cache = o.obj("cache")?.obj("session")
            return ContextUsage(
                estimatedTotal = o.longOr("estimatedTotal"),
                limit = window?.longOr("limit") ?: 0L,
                measured = window?.longOr("measured") ?: 0L,
                compactionCount = o.longOr("compactionCount").toInt(),
                cacheRead = cache?.longOr("cacheRead") ?: 0L,
                cacheWrite = cache?.longOr("cacheWrite") ?: 0L,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Messages
// ---------------------------------------------------------------------------

@Immutable
data class AttachmentInfo(
    val name: String?,
    val mime: String?,
    val data: String?,
    val uri: String?,
)

@Immutable
data class TodoItem(val content: String, val status: String, val priority: String? = null) {
    val isDone: Boolean get() = status == "completed"
    val isActive: Boolean get() = status == "in_progress" || status == "in-progress" || status == "active"
}

@Immutable
sealed class ContentPart {
    @Immutable
    data class Text(val text: String, val streaming: Boolean = false) : ContentPart()
    @Immutable
    data class Reasoning(val text: String, val streaming: Boolean = false, val seconds: Long? = null) : ContentPart()
    @Immutable
    data class Tool(
        val callId: String,
        val name: String,
        val status: String, // streaming | running | completed | error
        val input: JSONObject? = null,
        val inputText: String = "",
        val output: String = "",
        val error: String? = null,
        val metadata: JSONObject? = null,
        val files: List<FileDiff> = emptyList(),
        /** Image attachments embedded in the tool result (data: URIs, e.g. the read tool on a picture). */
        val images: List<String> = emptyList(),
        val created: Long = 0L,
        val ran: Long? = null,
        val completed: Long? = null,
    ) : ContentPart()
}

@Immutable
/** A running session shell/terminal job shown in "About session". */
data class RunningShell(
    val sessionId: String,
    val shellId: String,
    val command: String,
    val started: Long,
    val cwd: String = "",
)

@Immutable
data class UiMessage(
    val id: String,
    val type: String, // user | assistant | system | synthetic | shell | compaction | skill | agent-switched | model-switched | location-switched | idle | error
    val created: Long,
    val text: String = "",
    val files: List<AttachmentInfo> = emptyList(),
    val agent: String? = null,
    val model: ModelRef? = null,
    val content: List<ContentPart> = emptyList(),
    val tokens: TokenUsage? = null,
    val cost: Double? = null,
    val finish: String? = null,
    val error: String? = null,
    val status: String? = null,
    val exitCode: Int? = null,
    val durationMs: Long? = null,
    val streaming: Boolean = false,
    val meta: String? = null,
    val output: String? = null,
    /** Assistant step timing (epoch ms): first streamed token, last streamed token, completion. */
    val firstTokenAt: Long? = null,
    val streamedAt: Long? = null,
    val completedAt: Long? = null,
    /** Local-only: the message failed to send and can be retried. */
    val localError: String? = null,
    /** Child session id carried in synthetic metadata (e.g. a finished subagent report). */
    val childSessionID: String? = null,
    /** Shell job id for `type == "shell"` messages (used to track running terminals). */
    val shellID: String = "",
)

fun parseAttachment(o: JSONObject): AttachmentInfo = AttachmentInfo(
    name = o.str("name"),
    mime = o.str("mime"),
    data = o.str("data"),
    uri = o.str("uri"),
)

fun parseAttachments(arr: JSONArray?): List<AttachmentInfo> {
    if (arr == null) return emptyList()
    return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseAttachment) }
}

fun toolContentText(arr: JSONArray?): String {
    if (arr == null) return ""
    val sb = StringBuilder()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        when (o.str("type")) {
            "text" -> {
                if (sb.isNotEmpty()) sb.append('\n')
                sb.append(o.strOr("text"))
            }
            "file" -> {
                if (sb.isNotEmpty()) sb.append('\n')
                val uri = o.str("uri") ?: o.str("url")
                val mime = o.strOr("mime", o.strOr("mediaType", ""))
                val isImage = uri?.startsWith("data:image", ignoreCase = true) == true || mime.startsWith("image/", ignoreCase = true)
                // Never dump a base64 data: URI into the text output.
                val label = o.str("name")?.takeIf { it.isNotBlank() }
                    ?: uri?.takeIf { it.isNotBlank() && !it.startsWith("data:", ignoreCase = true) && !LocalMedia.isRef(it) }
                    ?: if (isImage) "изображение" else o.strOr("mime", "file")
                sb.append("[файл] ").append(label)
            }
        }
    }
    return sb.toString()
}

/** Image attachments (`{"type":"file","uri":"data:image/..."}`) from a tool result. */
fun toolContentImages(arr: JSONArray?): List<String> {
    if (arr == null) return emptyList()
    val out = ArrayList<String>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        if (o.str("type") != "file") continue
        val uri = o.str("uri") ?: o.str("url") ?: o.str("data") ?: continue
        val mime = o.strOr("mime", o.strOr("mediaType", ""))
        val isImage = mime.startsWith("image/", ignoreCase = true) ||
            uri.startsWith("data:image", ignoreCase = true) ||
            uri.substringBefore('?').substringAfterLast('.', "").lowercase() in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif")
        if (isImage) out.add(uri)
    }
    return out
}

private fun parseMessageChildSessionId(o: JSONObject): String? {
    val meta = o.obj("metadata") ?: return null
    for (k in listOf("childID", "childId", "child_id", "sessionID", "sessionId", "session_id")) {
        val v = meta.str(k)
        if (!v.isNullOrBlank() && v != "null") return v
    }
    return null
}

fun parseToolPart(o: JSONObject): ContentPart.Tool {
    val state = o.obj("state") ?: JSONObject()
    val status = state.strOr("status", "completed")
    val rawInput = if (state.has("input") && !state.isNull("input")) state.opt("input") else null
    var inputObj: JSONObject? = null
    var inputText = ""
    when (rawInput) {
        is JSONObject -> {
            inputObj = rawInput
            inputText = rawInput.toString()
        }
        is String -> {
            inputText = rawInput
            inputObj = runCatching { JSONObject(rawInput) }.getOrNull()
        }
    }
    val metadata = state.obj("metadata")
    val errObj = state.obj("error")
    val error = errObj?.str("message") ?: errObj?.str("type") ?: state.str("error")
    val time = o.obj("time")
    return ContentPart.Tool(
        callId = o.strOr("id"),
        name = o.strOr("name", "tool"),
        status = status,
        input = inputObj,
        inputText = inputText,
        output = toolContentText(state.arr("content")),
        error = error,
        metadata = metadata,
        files = FileDiff.listFromMetadata(metadata),
        images = toolContentImages(state.arr("content")),
        created = time?.longOr("created") ?: 0L,
        ran = time?.let { if (it.has("ran")) it.longOr("ran") else null },
        completed = time?.let { if (it.has("completed")) it.longOr("completed") else null },
    )
}

private fun parseAssistantPart(o: JSONObject): ContentPart? = when (o.str("type")) {
    "text" -> ContentPart.Text(o.strOr("text"))
    "reasoning" -> {
        val time = o.obj("time")
        val secs = if (time != null && time.has("completed")) {
            ((time.longOr("completed") - time.longOr("created")) / 1000L).coerceAtLeast(0L)
        } else null
        ContentPart.Reasoning(o.strOr("text"), seconds = secs)
    }
    "tool" -> parseToolPart(o)
    else -> null
}

fun parseMessage(o: JSONObject): UiMessage {
    val type = o.strOr("type", "system")
    val id = o.strOr("id")
    val time = o.obj("time")
    val created = time?.longOr("created") ?: 0L
    return when (type) {
        "user" -> UiMessage(
            id = id, type = type, created = created,
            text = o.strOr("text"),
            files = parseAttachments(o.arr("files")),
            childSessionID = parseMessageChildSessionId(o),
        )
        "assistant" -> {
            val content = o.arr("content")?.let { arr ->
                (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseAssistantPart) }
            } ?: emptyList()
            UiMessage(
                id = id, type = type, created = created,
                agent = o.str("agent"),
                model = ModelRef.parse(o.obj("model")),
                content = content,
                tokens = o.obj("tokens")?.let(TokenUsage::parse),
                cost = if (o.has("cost")) o.doubleOr("cost") else null,
                finish = o.str("finish"),
                error = o.obj("error")?.let { it.str("message") ?: it.str("type") },
                durationMs = time?.let { t -> if (t.has("completed")) t.longOr("completed") - t.longOr("created") else null },
                firstTokenAt = time?.let { t -> if (t.has("firstToken") && !t.isNull("firstToken")) t.longOr("firstToken") else null },
                streamedAt = time?.let { t -> if (t.has("streamed") && !t.isNull("streamed")) t.longOr("streamed") else null },
                completedAt = time?.let { t -> if (t.has("completed") && !t.isNull("completed")) t.longOr("completed") else null },
            )
        }
        "shell" -> UiMessage(
            id = id, type = type, created = created,
            text = o.strOr("command"),
            status = o.str("status"),
            exitCode = o.opt("exit")?.let { if (it is Number) it.toInt() else null },
            output = o.obj("output")?.strOr("output"),
            durationMs = time?.let { t -> if (t.has("completed")) t.longOr("completed") - t.longOr("created") else null },
            shellID = o.strOr("shellID"),
        )
        "compaction" -> UiMessage(
            id = id, type = type, created = created,
            text = o.strOr("summary"),
            status = o.str("status"),
            meta = o.str("reason"),
            model = ModelRef.parse(o.obj("model")),
            tokens = o.obj("tokens")?.let(TokenUsage::parse),
            cost = if (o.has("cost")) o.doubleOr("cost") else null,
            error = o.obj("error")?.let { it.str("message") ?: it.str("type") },
        )
        "skill" -> UiMessage(id = id, type = type, created = created, text = o.strOr("text"), meta = o.str("name"))
        "agent-switched" -> UiMessage(id = id, type = type, created = created, text = o.strOr("agent"))
        "model-switched" -> UiMessage(id = id, type = type, created = created, model = ModelRef.parse(o.obj("model")))
        "location-switched" -> UiMessage(id = id, type = type, created = created, text = o.obj("location")?.strOr("directory") ?: "")
        "idle" -> UiMessage(
            id = id, type = type, created = created,
            status = o.str("outcome"),
            error = o.obj("error")?.let { it.str("message") ?: it.str("type") },
        )
        "system", "synthetic" -> UiMessage(
            id = id, type = type, created = created,
            text = o.strOr("text"),
            meta = o.str("description"),
            childSessionID = parseMessageChildSessionId(o),
        )
        else -> UiMessage(id = id, type = type, created = created, text = o.toString())
    }
}

fun parseMessages(arr: JSONArray): List<UiMessage> =
    (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseMessage) }

/**
 * Keeps existing [old] message instances when a freshly parsed transcript [fresh] has the same
 * content, and returns [old] itself when nothing changed. Refreshes then leave Compose rows,
 * measured text and cached derived state untouched instead of rebuilding the visible chat.
 */
fun reuseUnchangedMessages(old: List<UiMessage>, fresh: List<UiMessage>): List<UiMessage> {
    if (old === fresh) return old
    if (old.isEmpty()) return fresh
    val byId = HashMap<String, UiMessage>(old.size)
    for (m in old) byId[m.id] = m
    val out = ArrayList<UiMessage>(fresh.size)
    var sameAsOld = old.size == fresh.size
    var i = 0
    for (m in fresh) {
        val prev = byId[m.id]
        val kept = if (prev != null && prev == m) prev else m
        out.add(kept)
        if (sameAsOld && old[i] !== kept) sameAsOld = false
        i++
    }
    return if (sameAsOld) old else out
}

/**
 * Finds the most recent todo list in the transcript.
 * OpenCode stores todos in the input of the `todowrite` tool call.
 */
fun extractTodos(messages: List<UiMessage>): List<TodoItem> {
    for (m in messages.asReversed()) {
        if (m.type != "assistant") continue
        for (p in m.content.asReversed()) {
            if (p !is ContentPart.Tool || !isTodoToolName(p.name)) continue
            val list = parseTodoItems(p.input, p.metadata)
            if (list.isNotEmpty()) return list
        }
    }
    return emptyList()
}

fun formatCost(cost: Double): String = when {
    cost <= 0.0 -> "—"
    cost < 0.01 -> String.format(Locale.US, "$%.4f", cost)
    else -> String.format(Locale.US, "$%.2f", cost)
}

/** Model price line for pickers: input/output USD per 1M tokens, or a note when the server reports none. */
fun formatModelPrice(model: ModelInfo): String {
    val hasIn = model.costIn > 0.0
    val hasOut = model.costOut > 0.0
    if (!hasIn && !hasOut) return "цена не указана"
    val input = if (hasIn) formatCost(model.costIn) else "—"
    val output = if (hasOut) formatCost(model.costOut) else "—"
    return "вход $input · выход $output за 1M"
}

/**
 * Estimated USD cost of [tokens] with the given model prices (USD per 1M tokens).
 * Used when the server reports cost = 0 (subscription / OpenCode Go providers), so the
 * app can still show how much the session would have cost.
 */
fun estimateCost(tokens: TokenUsage?, model: ModelInfo?): Double {
    if (tokens == null || model == null) return 0.0
    if (model.costIn <= 0.0 && model.costOut <= 0.0 && model.costCacheRead <= 0.0 && model.costCacheWrite <= 0.0) return 0.0
    val perM = 1_000_000.0
    val input = tokens.input / perM * model.costIn
    val output = (tokens.output + tokens.reasoning) / perM * model.costOut
    val cacheReadRate = if (model.costCacheRead > 0.0) model.costCacheRead else model.costIn
    val cacheWriteRate = if (model.costCacheWrite > 0.0) model.costCacheWrite else model.costIn
    val cacheRead = tokens.cacheRead / perM * cacheReadRate
    val cacheWrite = tokens.cacheWrite / perM * cacheWriteRate
    return input + output + cacheRead + cacheWrite
}
