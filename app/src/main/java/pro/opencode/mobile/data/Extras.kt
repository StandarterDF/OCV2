package pro.opencode.mobile.data

import org.json.JSONArray
import org.json.JSONObject

// ---- forms (agent asks the user questions) --------------------------------------------

data class FormOption(val value: String, val label: String, val description: String = "")

data class FormField(
    val key: String,
    val type: String, // string | number | integer | boolean | multiselect | external
    val title: String,
    val description: String = "",
    val required: Boolean = false,
    val hidden: Boolean = false,
    val placeholder: String? = null,
    val options: List<FormOption> = emptyList(),
    val custom: Boolean = false,
    val defaultText: String = "",
    val defaultBool: Boolean = false,
    val defaultList: List<String> = emptyList(),
)

data class FormInfo(
    val id: String,
    val sessionID: String,
    val title: String,
    val fields: List<FormField>,
)

fun parseFormInfo(o: JSONObject): FormInfo {
    val fields = ArrayList<FormField>()
    o.optJSONArray("fields")?.let { arr ->
        for (i in 0 until arr.length()) {
            val f = arr.optJSONObject(i) ?: continue
            val key = f.optString("key")
            if (key.isBlank()) continue
            val opts = ArrayList<FormOption>()
            f.optJSONArray("options")?.let { oa ->
                for (j in 0 until oa.length()) {
                    val op = oa.optJSONObject(j) ?: continue
                    opts.add(FormOption(op.optString("value"), op.optString("label").ifBlank { op.optString("value") }, op.optString("description")))
                }
            }
            val def = f.opt("default")
            val type = f.optString("type", "string")
            val defList = ArrayList<String>()
            if (def is JSONArray) for (j in 0 until def.length()) defList.add(def.optString(j))
            fields.add(
                FormField(
                    key = key,
                    type = type,
                    title = f.optString("title").ifBlank { key },
                    description = f.optString("description"),
                    required = f.optBoolean("required", false),
                    hidden = f.optBoolean("hidden", false),
                    placeholder = f.optString("placeholder").takeIf { it.isNotBlank() },
                    options = opts,
                    custom = f.optBoolean("custom", false),
                    defaultText = when (def) {
                        is String, is Number, is Boolean -> def.toString()
                        else -> ""
                    },
                    defaultBool = def as? Boolean ?: false,
                    defaultList = defList,
                ),
            )
        }
    }
    return FormInfo(
        id = o.optString("id"),
        sessionID = o.optString("sessionID"),
        title = o.optString("title").ifBlank { "Вопрос агента" },
        fields = fields,
    )
}

/**
 * Automatic answer for an agent question when "decide automatically" is on.
 * Fields use their defaults; choices without a default pick the first option, booleans
 * default to true, free text falls back to the placeholder or a neutral reply.
 * Returns null if the form has an external field that cannot be answered automatically.
 */
fun autoFormAnswer(form: FormInfo): JSONObject? {
    if (form.fields.any { !it.hidden && it.type == "external" }) return null
    val answer = JSONObject()
    var hasValue = false
    form.fields.filterNot { it.hidden }.forEach { f ->
        when (f.type) {
            "boolean" -> {
                val value = if (f.defaultText.isNotBlank()) f.defaultBool else true
                answer.put(f.key, value)
                hasValue = true
            }
            "multiselect" -> {
                val values: List<String> = when {
                    f.defaultList.isNotEmpty() -> f.defaultList
                    f.options.isNotEmpty() && f.required -> listOf(f.options.first().value)
                    else -> emptyList()
                }
                if (values.isNotEmpty()) {
                    answer.put(f.key, JSONArray(values))
                    hasValue = true
                }
            }
            "number", "integer" -> {
                val raw = f.defaultText.ifBlank { f.options.firstOrNull()?.value.orEmpty() }
                val num: Number? = if (f.type == "integer") raw.toLongOrNull() else raw.toDoubleOrNull()
                if (num != null) {
                    answer.put(f.key, num)
                    hasValue = true
                }
            }
            else -> {
                val value = if (f.type == "string" && f.options.isNotEmpty()) {
                    val def = f.defaultText
                    if (def.isNotBlank() && f.options.any { it.value == def }) def else f.options.first().value
                } else {
                    f.defaultText.ifBlank {
                        f.placeholder ?: if (f.required) "На усмотрение агента" else ""
                    }
                }
                if (value.isNotBlank()) {
                    answer.put(f.key, value)
                    hasValue = true
                }
            }
        }
    }
    return if (hasValue) answer else null
}

fun parseForms(o: JSONObject): List<FormInfo> {
    val arr = o.optJSONArray("data") ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseFormInfo) }
}

// ---- inbox (messages waiting in the session queue) -------------------------------------

data class InboxItem(
    val id: String,
    val type: String,
    val delivery: String, // steer | queue
    val text: String,
    val created: Long,
)

fun parseInbox(o: JSONObject): List<InboxItem> {
    val arr = o.optJSONArray("data") ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        val it = arr.optJSONObject(i) ?: return@mapNotNull null
        val payload = it.optJSONObject("payload")
        val text = payload?.optString("text")?.takeIf { t -> t.isNotBlank() }
            ?: payload?.optString("summary").orEmpty().ifBlank { it.optString("type") }
        InboxItem(
            id = it.optString("id"),
            type = it.optString("type"),
            delivery = it.optString("delivery", "steer"),
            text = text,
            created = it.optJSONObject("time")?.optLong("created") ?: 0L,
        )
    }
}

// ---- saved permissions ("always allow" rules) -------------------------------------------

data class SavedPermission(
    val id: String,
    val projectID: String,
    val action: String,
    val resource: String,
    val created: Long,
)

fun parseSavedPermissions(o: JSONObject): List<SavedPermission> {
    val arr = o.optJSONArray("data") ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        val it = arr.optJSONObject(i) ?: return@mapNotNull null
        SavedPermission(
            id = it.optString("id"),
            projectID = it.optString("projectID"),
            action = it.optString("action"),
            resource = it.optString("resource"),
            created = it.optJSONObject("time")?.optLong("created") ?: 0L,
        )
    }
}

// ---- git / VCS ---------------------------------------------------------------------------

data class VcsStatusFile(val file: String, val status: String, val additions: Int, val deletions: Int)

fun parseVcsStatus(o: JSONObject): List<VcsStatusFile> {
    val arr = o.optJSONArray("data") ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        val it = arr.optJSONObject(i) ?: return@mapNotNull null
        VcsStatusFile(
            file = it.optString("file"),
            status = it.optString("status", "modified"),
            additions = it.optInt("additions", 0),
            deletions = it.optInt("deletions", 0),
        )
    }
}

fun parseFileDiffs(o: JSONObject): List<FileDiff> {
    val arr = o.optJSONArray("data") ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(FileDiff::parse) }
}

data class VcsBranchInfo(val current: String, val default: String)

fun parseVcsBranch(o: JSONObject): VcsBranchInfo {
    val d = o.optJSONObject("data")
    return VcsBranchInfo(current = d?.optString("current").orEmpty(), default = d?.optString("default").orEmpty())
}

// ---- automations ------------------------------------------------------------------------

data class AutomationInfo(
    val id: String,
    val name: String,
    val status: String, // active | paused | done
    val directory: String,
    val triggerText: String,
    val nextDueAt: Long?,
    val runCount: Int,
    val lastOutcome: String?,
    val running: Boolean,
)

fun parseAutomations(o: JSONObject): List<AutomationInfo> {
    val arr = o.optJSONArray("data") ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        val it = arr.optJSONObject(i) ?: return@mapNotNull null
        val trig = it.optJSONObject("trigger")
        val triggerText = when (trig?.optString("type")) {
            "every" -> "каждые ${trig.optString("every")}"
            "cron" -> "cron ${trig.optString("cron")}"
            "at" -> "в ${trig?.optString("at").orEmpty()}"
            "event" -> "событие ${trig?.optString("server").orEmpty()}/${trig?.optString("event").orEmpty()}"
            else -> "—"
        }
        AutomationInfo(
            id = it.optString("id"),
            name = it.optString("name"),
            status = it.optString("status", "active"),
            directory = it.optString("directory"),
            triggerText = triggerText,
            nextDueAt = if (it.has("nextDueAt") && !it.isNull("nextDueAt")) it.optLong("nextDueAt") else null,
            runCount = it.optInt("runCount", 0),
            lastOutcome = it.optJSONObject("lastOutcome")?.optString("type"),
            running = it.optBoolean("running", false),
        )
    }
}

// ---- search hit -------------------------------------------------------------------------

data class MessageSearchHit(
    val sessionId: String,
    val title: String,
    val messageId: String,
    val snippet: String,
    val created: Long,
)

// ---- providers / integrations ------------------------------------------------------------

data class ProviderInfo(val id: String, val name: String, val activation: String, val integrationID: String)

fun parseProviders(o: JSONObject): List<ProviderInfo> {
    val arr = o.optJSONArray("data") ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        val it = arr.optJSONObject(i) ?: return@mapNotNull null
        ProviderInfo(
            id = it.optString("id"),
            name = it.optString("name").ifBlank { it.optString("id") },
            activation = it.optString("activation", "auto"),
            integrationID = it.optString("integrationID").ifBlank { it.optString("id") },
        )
    }
}

data class IntegrationInfo(
    val id: String,
    val name: String,
    val connected: Boolean,
    val connectionCount: Int,
    val needsAuth: Boolean,
    val statusMessage: String?,
    val methods: List<String>,
)

fun parseIntegrations(o: JSONObject): List<IntegrationInfo> {
    val arr = o.optJSONArray("data") ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        val it = arr.optJSONObject(i) ?: return@mapNotNull null
        val conns = it.optJSONArray("connections")
        val status = it.optJSONObject("experimental")?.optJSONObject("status")
        val methods = it.optJSONArray("methods")?.let { a ->
            (0 until a.length()).mapNotNull { j -> a.optJSONObject(j)?.optString("type")?.takeIf { t -> t.isNotBlank() } }
        } ?: emptyList()
        IntegrationInfo(
            id = it.optString("id"),
            name = it.optString("name").ifBlank { it.optString("id") },
            connected = (conns?.length() ?: 0) > 0,
            connectionCount = conns?.length() ?: 0,
            needsAuth = status != null && status.optString("status") == "needs_auth",
            statusMessage = status?.optString("message")?.takeIf { m -> m.isNotBlank() } ?: status?.optString("url")?.takeIf { m -> m.isNotBlank() },
            methods = methods,
        )
    }
}

/** One stored blob (file/image/video/audio) from GET /api/experimental/blob. */
data class BlobInfo(
    val id: String,
    val type: String,
    val mime: String,
    val bytes: Long,
    val name: String?,
    val sessionID: String?,
    val created: Long,
)

fun parseBlobs(o: JSONObject): List<BlobInfo> {
    val arr = o.optJSONArray("data") ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        val it = arr.optJSONObject(i) ?: return@mapNotNull null
        BlobInfo(
            id = it.optString("id"),
            type = it.optString("type", "file"),
            mime = it.optString("mime", "application/octet-stream"),
            bytes = it.optLong("bytes", 0),
            name = it.optString("name").takeIf { n -> n.isNotBlank() },
            sessionID = it.optString("sessionID").takeIf { s -> s.isNotBlank() },
            created = it.optJSONObject("time")?.optLong("created") ?: 0,
        )
    }
}

/** PTY job returned by POST /api/pty. */
data class PtyInfo(val id: String, val title: String, val command: String, val status: String, val cwd: String = "")

fun parsePty(o: JSONObject): PtyInfo? {
    val d = o.optJSONObject("data") ?: return null
    val id = d.optString("id")
    if (id.isBlank()) return null
    return PtyInfo(
        id = id,
        title = d.optString("title"),
        command = d.optString("command"),
        status = d.optString("status", "running"),
        cwd = d.optString("cwd"),
    )
}

// ---- saved server connection profiles ----------------------------------------------------

data class ServerProfile(val id: String, val name: String, val url: String, val password: String)

fun parseProfiles(raw: String?): List<ServerProfile> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val url = o.optString("url")
            if (url.isBlank()) return@mapNotNull null
            ServerProfile(
                id = o.optString("id").ifBlank { "p_" + url.hashCode() },
                name = o.optString("name").ifBlank { url },
                url = url,
                password = o.optString("password"),
            )
        }
    }.getOrDefault(emptyList())
}

fun profilesToJson(list: List<ServerProfile>): String {
    val arr = JSONArray()
    list.forEach { p ->
        arr.put(JSONObject().put("id", p.id).put("name", p.name).put("url", p.url).put("password", p.password))
    }
    return arr.toString()
}

// ---- published artifacts (experimental) --------------------------------------------------

data class ArtifactInfo(
    val id: String,
    val title: String,
    val entry: String,
    val url: String,
    val provider: String,
    val visibility: String,
    val updated: Long,
)

fun parseArtifacts(o: JSONObject): List<ArtifactInfo> {
    val arr = o.optJSONArray("data") ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        val it = arr.optJSONObject(i) ?: return@mapNotNull null
        val time = it.optJSONObject("time")
        ArtifactInfo(
            id = it.optString("id"),
            title = it.optString("title").ifBlank { it.optString("entry").ifBlank { it.optString("id") } },
            entry = it.optString("entry"),
            url = it.optString("url"),
            provider = it.optString("provider"),
            visibility = it.optString("visibility"),
            updated = time?.optLong("updated") ?: time?.optLong("created") ?: 0L,
        )
    }
}

// ---- git worktrees -----------------------------------------------------------------------

data class WorktreeInfo(val directory: String, val strategy: String = "")

fun parseWorktrees(raw: String): List<WorktreeInfo> = runCatching {
    // The list endpoint returns a bare JSON array; tolerate a {data:[...]} wrapper too.
    val trimmed = raw.trimStart()
    val arr = if (trimmed.startsWith("[")) org.json.JSONArray(raw) else JSONObject(trimmed).optJSONArray("data") ?: return@runCatching emptyList()
    (0 until arr.length()).mapNotNull { i ->
        val it = arr.opt(i)
        when (it) {
            is JSONObject -> {
                val dir = it.optString("directory")
                if (dir.isBlank()) null else WorktreeInfo(dir, it.optString("strategy"))
            }
            is String -> it.takeIf { s -> s.isNotBlank() }?.let { WorktreeInfo(it) }
            else -> null
        }
    }
}.getOrDefault(emptyList())

fun parseWorktreeCreated(raw: String): String? = runCatching {
    val root = JSONObject(raw)
    val d = root.optJSONObject("data") ?: root
    d.optString("directory").takeIf { it.isNotBlank() }
}.getOrNull()
