package pro.opencode.mobile.data

import org.json.JSONArray
import org.json.JSONObject

/** One row of a plugin-defined list (e.g. kanban tasks, issues, search hits). */
data class PluginListItem(
    val title: String,
    val subtitle: String = "",
    val badge: String = "",
    val state: String = "", // raw state text; use PluginEngine.stateOf() for colours
)

data class PluginProgress(val value: Int, val total: Int, val label: String = "")

/** One list section inside a plugin card (a plugin may define several `lists`). */
data class PluginListDef(
    val path: String,
    val title: String = "{title|name|id}",
    val subtitle: String = "",
    val badge: String = "",
    val state: String = "",
    /** Optional section heading shown above the list when a plugin has more than one list. */
    val heading: String = "",
)

/**
 * Declarative display plugin for MCP / custom tools. Loaded from
 * `<project>/.ocv2/plugins/NAME.json`; no code is executed — a plugin only describes how to pull
 * a title, fields, a list and a progress bar out of a tool call's input/metadata/output.
 */
data class AppPlugin(
    val id: String,
    val name: String,
    val description: String = "",
    val tools: List<String> = emptyList(),
    val server: String = "",
    val accent: String = "violet",
    val icon: String = "tool",
    val title: String = "",
    val subtitle: String = "",
    val badge: String = "",
    val fields: List<Pair<String, String>> = emptyList(),
    val listPath: String = "",
    val listTitle: String = "{title|name|id}",
    val listSubtitle: String = "",
    val listBadge: String = "",
    val listState: String = "",
    val progressValue: String = "",
    val progressTotal: String = "",
    val progressLabel: String = "",
    /** Higher priority wins when several enabled plugins match the same tool. */
    val priority: Int = 0,
    /** Tool-name globs this plugin must NOT render (e.g. destructive kanban_delete_*). */
    val exclude: List<String> = emptyList(),
    /** Optional sample tool call for the "Проверить" preview: {"tool","input","metadata","output"}. */
    val sample: JSONObject? = null,
    /** All list sections (the legacy single `list` is stored as the first element). */
    val lists: List<PluginListDef> = emptyList(),
) {
    val hasList: Boolean get() = listPath.isNotBlank() || lists.isNotEmpty()

    private val toolGlobs: List<Regex> by lazy { tools.mapNotNull { compileGlobPattern(it) } }
    private val excludeGlobs: List<Regex> by lazy { exclude.mapNotNull { compileGlobPattern(it) } }
    private val serverKey: String by lazy { server.trim().lowercase() }
    private val serverPrefixes: List<String> by lazy {
        val s = serverKey
        if (s.isEmpty()) emptyList()
        else listOf("mcp__${s}__", "mcp_${s}_", "${s}__", "${s}_", "${s}-", "${s}.")
    }

    /** Whether this plugin should render a tool with the given name. */
    fun matches(toolName: String): Boolean {
        val n = toolName.trim().lowercase()
        if (n.isEmpty()) return false
        for (re in excludeGlobs) {
            if (re.matches(n)) return false
        }
        for (re in toolGlobs) {
            if (re.matches(n)) return true
        }
        val s = serverKey
        if (s.isNotEmpty()) {
            if (n == s) return true
            for (prefix in serverPrefixes) {
                if (n.startsWith(prefix) && n.length > prefix.length) return true
            }
        }
        return false
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        if (description.isNotBlank()) put("description", description)
        put("tools", JSONArray(tools))
        if (server.isNotBlank()) put("server", server)
        put("accent", accent)
        put("icon", icon)
        if (priority != 0) put("priority", priority)
        if (exclude.isNotEmpty()) put("exclude", JSONArray(exclude))
        if (title.isNotBlank()) put("title", title)
        if (subtitle.isNotBlank()) put("subtitle", subtitle)
        if (badge.isNotBlank()) put("badge", badge)
        put("fields", JSONArray().also { arr ->
            fields.forEach { (label, path) -> arr.put(JSONObject().put("label", label).put("path", path)) }
        })
        if (lists.size > 1) {
            put("lists", JSONArray().also { arr ->
                lists.forEach { l ->
                    arr.put(JSONObject().apply {
                        put("path", l.path)
                        put("title", l.title)
                        if (l.subtitle.isNotBlank()) put("subtitle", l.subtitle)
                        if (l.badge.isNotBlank()) put("badge", l.badge)
                        if (l.state.isNotBlank()) put("state", l.state)
                        if (l.heading.isNotBlank()) put("heading", l.heading)
                    })
                }
            })
        }
        if (listPath.isNotBlank()) {
            put("list", JSONObject().apply {
                put("path", listPath)
                put("title", listTitle)
                if (listSubtitle.isNotBlank()) put("subtitle", listSubtitle)
                if (listBadge.isNotBlank()) put("badge", listBadge)
                if (listState.isNotBlank()) put("state", listState)
            })
        }
        if (progressValue.isNotBlank() && progressTotal.isNotBlank()) {
            put("progress", JSONObject().apply {
                put("value", progressValue)
                put("total", progressTotal)
                if (progressLabel.isNotBlank()) put("label", progressLabel)
            })
        }
        if (sample != null) put("sample", sample)
    }

    companion object {
        fun parse(text: String): AppPlugin? = runCatching { parse(JSONObject(text)) }.getOrNull()

        fun parse(o: JSONObject): AppPlugin? {
            val id = o.optString("id").trim()
            if (id.isEmpty()) return null
            val tools = ArrayList<String>()
            o.optJSONArray("tools")?.let { arr ->
                for (i in 0 until arr.length()) arr.optString(i).trim().takeIf { it.isNotEmpty() }?.let { tools.add(it) }
            }
            val exclude = ArrayList<String>()
            o.optJSONArray("exclude")?.let { arr ->
                for (i in 0 until arr.length()) arr.optString(i).trim().takeIf { it.isNotEmpty() }?.let { exclude.add(it) }
            }
            val server = o.optString("server").trim()
            if (tools.isEmpty() && server.isEmpty()) return null
            val fields = ArrayList<Pair<String, String>>()
            o.optJSONArray("fields")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val f = arr.optJSONObject(i) ?: continue
                    val label = f.optString("label").trim()
                    val path = f.optString("path").trim()
                    if (label.isNotEmpty() && path.isNotEmpty()) fields.add(label to path)
                }
            }
            val list = o.optJSONObject("list")
            val progress = o.optJSONObject("progress")
            val lists = ArrayList<PluginListDef>()
            o.optJSONArray("lists")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val l = arr.optJSONObject(i) ?: continue
                    val path = l.optString("path").trim()
                    if (path.isNotEmpty()) {
                        lists.add(
                            PluginListDef(
                                path = path,
                                title = l.optString("title").trim().takeIf { it.isNotEmpty() } ?: "{title|name|id}",
                                subtitle = l.optString("subtitle").trim(),
                                badge = l.optString("badge").trim(),
                                state = l.optString("state").trim(),
                                heading = l.optString("heading").trim(),
                            ),
                        )
                    }
                }
            }
            if (lists.isEmpty() && list != null) {
                val path = list.optString("path").trim()
                if (path.isNotEmpty()) {
                    lists.add(
                        PluginListDef(
                            path = path,
                            title = list.optString("title").trim().takeIf { it.isNotEmpty() } ?: "{title|name|id}",
                            subtitle = list.optString("subtitle").trim(),
                            badge = list.optString("badge").trim(),
                            state = list.optString("state").trim(),
                        ),
                    )
                }
            }
            val primary = lists.firstOrNull()
            return AppPlugin(
                id = id,
                name = o.optString("name").trim().ifEmpty { id },
                description = o.optString("description").trim(),
                tools = tools,
                server = server,
                accent = o.optString("accent").trim().lowercase().ifEmpty { "violet" },
                icon = o.optString("icon").trim().lowercase().ifEmpty { "tool" },
                title = o.optString("title").trim(),
                subtitle = o.optString("subtitle").trim(),
                badge = o.optString("badge").trim(),
                fields = fields,
                listPath = primary?.path.orEmpty(),
                listTitle = primary?.title ?: "{title|name|id}",
                listSubtitle = primary?.subtitle.orEmpty(),
                listBadge = primary?.badge.orEmpty(),
                listState = primary?.state.orEmpty(),
                progressValue = progress?.optString("value")?.trim().orEmpty(),
                progressTotal = progress?.optString("total")?.trim().orEmpty(),
                progressLabel = progress?.optString("label")?.trim().orEmpty(),
                priority = o.optInt("priority", 0),
                exclude = exclude,
                sample = o.optJSONObject("sample"),
                lists = lists,
            )
        }
    }
}

/** Pre-builds a case-insensitive regex for a `*` / `?` glob, or null for a blank pattern. */
private fun compileGlobPattern(pattern: String): Regex? {
    val p = pattern.trim().lowercase()
    if (p.isEmpty()) return null
    val sb = StringBuilder("^")
    for (c in p) {
        when (c) {
            '*' -> sb.append(".*")
            '?' -> sb.append('.')
            else -> sb.append(Regex.escape(c.toString()))
        }
    }
    sb.append("$")
    return Regex(sb.toString(), RegexOption.IGNORE_CASE)
}

private val globRegexCache = java.util.concurrent.ConcurrentHashMap<String, Regex>()

/** Simple glob: `*` matches any run of characters, `?` one character, case-insensitive. */
fun globMatches(pattern: String, value: String): Boolean {
    if (pattern.isEmpty()) return false
    val regex = globRegexCache.getOrPut(pattern) {
        val sb = StringBuilder("^")
        for (c in pattern) {
            when (c) {
                '*' -> sb.append(".*")
                '?' -> sb.append('.')
                else -> sb.append(Regex.escape(c.toString()))
            }
        }
        sb.append("$")
        Regex(sb.toString(), RegexOption.IGNORE_CASE)
    }
    return regex.matches(value)
}

fun parsePlugins(text: String): List<AppPlugin> = runCatching {
    val arr = JSONArray(text)
    (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { AppPlugin.parse(it) } }
}.getOrDefault(emptyList())

fun List<AppPlugin>.pluginsToJson(): String = JSONArray().also { arr -> forEach { arr.put(it.toJson()) } }.toString()

enum class PluginState { DONE, ACTIVE, ERROR, NEUTRAL }

/** Resolved tool view for one plugin: original tool, plugin and template scope. */
class PluginToolScope internal constructor(
    val tool: ContentPart.Tool,
    val plugin: AppPlugin?,
    internal val values: Map<String, Any?>,
)

/** Resolves plugin templates against a tool call: `{input.board}`, `{metadata.status|неизвестно}`. */
object PluginEngine {

    /**
     * Pick the plugin that renders [toolName] out of the enabled [plugins]: plugins that match
     * (and do not exclude the tool) compete by [AppPlugin.priority] (higher first), then by name.
     */
    fun pick(plugins: List<AppPlugin>, toolName: String): AppPlugin? {
        var best: AppPlugin? = null
        for (p in plugins) {
            if (!p.matches(toolName)) continue
            val cur = best
            if (cur == null || p.priority > cur.priority ||
                (p.priority == cur.priority && p.id.lowercase() < cur.id.lowercase())
            ) best = p
        }
        return best
    }

    /**
     * Tool names carried by a tool part. OpenCode V2 wraps MCP calls in a generic `execute`
     * tool and records the real calls in `metadata.toolCalls` as `{ "tool": "server.tool", ... }`.
     * Plugins are matched against those nested names so an MCP call never stays a bare "execute".
     */
    fun effectiveToolNames(tool: ContentPart.Tool): List<String> {
        val out = ArrayList<String>()
        val calls = tool.metadata?.optJSONArray("toolCalls")
        if (calls != null) {
            for (i in 0 until calls.length()) {
                calls.optJSONObject(i)?.optString("tool")?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
            }
        }
        if (out.isEmpty() && tool.name.isNotBlank()) out.add(tool.name)
        return out
    }

    /** Pick a plugin for a full tool part (including MCP calls nested inside `execute`). */
    fun pick(plugins: List<AppPlugin>, tool: ContentPart.Tool): AppPlugin? {
        var best: AppPlugin? = null
        for (name in effectiveToolNames(tool)) {
            val p = pick(plugins, name) ?: continue
            val cur = best
            if (cur == null || p.priority > cur.priority ||
                (p.priority == cur.priority && p.id.lowercase() < cur.id.lowercase())
            ) best = p
        }
        return best
    }

    /**
     * For an `execute` wrapper returns a view of the nested MCP call matching [plugin]
     * (or the first nested call): its real tool name and input are what templates resolve.
     */
    private fun effectiveTool(plugin: AppPlugin?, tool: ContentPart.Tool): ContentPart.Tool {
        val calls = tool.metadata?.optJSONArray("toolCalls") ?: return tool
        if (calls.length() == 0) return tool
        var chosen: JSONObject? = null
        for (i in 0 until calls.length()) {
            val c = calls.optJSONObject(i) ?: continue
            val nm = c.optString("tool").trim()
            if (plugin != null && nm.isNotEmpty() && plugin.matches(nm)) {
                chosen = c
                break
            }
        }
        if (chosen == null) chosen = calls.optJSONObject(0) ?: return tool
        val nestedName = chosen.optString("tool").trim().ifBlank { tool.name }
        val nestedInput = chosen.optJSONObject("input")
        return tool.copy(
            name = nestedName,
            input = nestedInput ?: JSONObject(),
            inputText = nestedInput?.toString() ?: "",
        )
    }

    private val templateRegex = Regex("\\{([^\\{\\}]+)\\}")

    /**
     * Resolved view of a tool call for one plugin: the effective (possibly nested MCP) tool,
     * parsed input and the template scope. Build it once per card/detail composition.
     */
    fun scope(plugin: AppPlugin?, tool: ContentPart.Tool): PluginToolScope {
        val effective = effectiveTool(plugin, tool)
        val input = effective.input ?: runCatching { JSONObject(effective.inputText) }.getOrNull()
        val values = mapOf(
            "input" to input,
            "metadata" to tool.metadata,
            "output" to tool.output,
            "error" to tool.error,
            "name" to effective.name,
            "tool" to effective.name,
            "status" to tool.status,
        )
        return PluginToolScope(tool, plugin, values)
    }

    /** Resolve a dotted path ("input.board", "metadata.tasks.0.title") in [scope]. */
    fun resolvePath(scope: Map<String, Any?>, path: String): Any? {
        val parts = path.trim().split('.').filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        var cur: Any? = scope[parts[0]] ?: return null
        for (i in 1 until parts.size) {
            // Outputs of many MCP tools are JSON text: allow `output.criteria.done`, `output.agents.0.name`.
            if (cur is String) {
                val t = cur.trim()
                cur = if (t.startsWith("{")) runCatching { JSONObject(t) }.getOrNull()
                else if (t.startsWith("[")) runCatching { JSONArray(t) }.getOrNull()
                else null
            }
            cur = when (cur) {
                is JSONObject -> if (cur.has(parts[i]) && !cur.isNull(parts[i])) cur.opt(parts[i]) else null
                is JSONArray -> parts[i].toIntOrNull()?.let { idx -> if (idx in 0 until cur.length() && !cur.isNull(idx)) cur.opt(idx) else null }
                is Map<*, *> -> cur[parts[i]]
                else -> null
            } ?: return null
        }
        return cur
    }

    private fun stringify(v: Any?): String = when (v) {
        null, JSONObject.NULL -> ""
        is String -> v.trim()
        is Double -> if (v == Math.floor(v) && !v.isInfinite()) v.toLong().toString() else v.toString()
        is Float -> if (v == Math.floor(v.toDouble())) v.toLong().toString() else v.toString()
        is Number, is Boolean -> v.toString()
        is JSONObject -> v.toString()
        is JSONArray -> v.toString()
        else -> v.toString()
    }

    /**
     * Render `{path|fallback|literal}` placeholders. Alternatives are tried in order: each is
     * resolved as a scope path; the first non-empty value wins, and the last alternative is used
     * as a literal fallback when nothing resolved.
     */
    fun template(tpl: String, scope: Map<String, Any?>): String {
        if (tpl.isEmpty()) return ""
        return templateRegex.replace(tpl) { m ->
            val alts = m.groupValues[1].split('|').map { it.trim() }
            var result: String? = null
            for ((idx, alt) in alts.withIndex()) {
                if (alt.isNotEmpty()) {
                    val value = stringify(resolvePath(scope, alt))
                    if (value.isNotEmpty()) {
                        result = value
                        break
                    }
                }
                if (idx == alts.lastIndex) {
                    // Last alternative is the literal fallback; an empty one (`{x|}`) hides the placeholder.
                    result = alt
                    break
                }
            }
            result ?: ""
        }.trim()
    }

    private fun itemScope(item: Any?, base: Map<String, Any?>): Map<String, Any?> {
        val out = HashMap<String, Any?>(base)
        when (item) {
            is JSONObject -> {
                val keys = item.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (!item.isNull(k)) out[k] = item.opt(k)
                }
            }
            is String -> out["title"] = item
            is Number, is Boolean -> out["title"] = item.toString()
        }
        return out
    }

    fun title(plugin: AppPlugin, tool: ContentPart.Tool): String = title(plugin, scope(plugin, tool))

    fun title(plugin: AppPlugin, s: PluginToolScope): String {
        val t = if (plugin.title.isNotBlank()) template(plugin.title, s.values) else ""
        return t.ifBlank { s.tool.name }
    }

    fun subtitle(plugin: AppPlugin, tool: ContentPart.Tool): String =
        subtitle(plugin, scope(plugin, tool))

    fun subtitle(plugin: AppPlugin, s: PluginToolScope): String =
        if (plugin.subtitle.isNotBlank()) template(plugin.subtitle, s.values) else ""

    fun badge(plugin: AppPlugin, tool: ContentPart.Tool): String = badge(plugin, scope(plugin, tool))

    fun badge(plugin: AppPlugin, s: PluginToolScope): String =
        if (plugin.badge.isNotBlank()) template(plugin.badge, s.values) else ""

    fun fields(plugin: AppPlugin, tool: ContentPart.Tool): List<Pair<String, String>> =
        fields(plugin, scope(plugin, tool))

    fun fields(plugin: AppPlugin, s: PluginToolScope): List<Pair<String, String>> =
        plugin.fields.mapNotNull { (label, path) ->
            val v = stringify(resolvePath(s.values, path))
            if (v.isBlank()) null else label to v
        }

    /** List definitions of [plugin]: `lists` when present, else the legacy single `list`. */
    fun listDefs(plugin: AppPlugin): List<PluginListDef> = when {
        plugin.lists.isNotEmpty() -> plugin.lists
        plugin.listPath.isNotBlank() -> listOf(
            PluginListDef(plugin.listPath, plugin.listTitle, plugin.listSubtitle, plugin.listBadge, plugin.listState),
        )
        else -> emptyList()
    }

    fun listItems(plugin: AppPlugin, tool: ContentPart.Tool): List<PluginListItem> {
        val def = listDefs(plugin).firstOrNull() ?: return emptyList()
        return listItems(plugin, scope(plugin, tool), def)
    }

    /** All non-empty list sections of the tool call, in plugin order, together with their heading. */
    fun allLists(plugin: AppPlugin, tool: ContentPart.Tool): List<Pair<String, List<PluginListItem>>> =
        allLists(plugin, scope(plugin, tool))

    fun allLists(plugin: AppPlugin, s: PluginToolScope): List<Pair<String, List<PluginListItem>>> {
        val defs = listDefs(plugin)
        val multi = defs.size > 1
        return defs.mapNotNull { def ->
            val items = listItems(plugin, s, def)
            if (items.isEmpty()) null else (def.heading.ifBlank { if (multi) def.title else "" }) to items
        }
    }

    fun listItems(plugin: AppPlugin, tool: ContentPart.Tool, def: PluginListDef): List<PluginListItem> =
        listItems(plugin, scope(plugin, tool), def)

    fun listItems(plugin: AppPlugin, s: PluginToolScope, def: PluginListDef): List<PluginListItem> {
        if (def.path.isBlank()) return emptyList()
        val scope = s.values
        val effectiveName = (scope["name"] as? String) ?: s.tool.name
        // `path` may list alternatives separated by "|" (first JSON array that exists wins).
        // A whole `output` may itself be a JSON array text (e.g. kie_list_models), so parse it too.
        val arr = def.path.split('|').map { it.trim() }.filter { it.isNotEmpty() }
            .firstNotNullOfOrNull { path ->
                when (val v = resolvePath(scope, path)) {
                    is JSONArray -> v
                    is String -> {
                        val t = v.trim()
                        if (t.startsWith("[")) runCatching { JSONArray(t) }.getOrNull() else null
                    }
                    else -> null
                }
            } ?: return emptyList()
        // Item fields win; only `tool` (the tool name) stays available as a fallback, and there is
        // no global `status`/`name` fallback: an item without its own title/state stays empty.
        val base = mapOf("tool" to effectiveName)
        val out = ArrayList<PluginListItem>()
        for (i in 0 until arr.length()) {
            val item = arr.opt(i) ?: continue
            val itemValues = itemScope(item, base)
            val title = template(def.title, itemValues)
            if (title.isBlank()) continue
            out.add(
                PluginListItem(
                    title = title,
                    subtitle = if (def.subtitle.isNotBlank()) template(def.subtitle, itemValues) else "",
                    badge = if (def.badge.isNotBlank()) template(def.badge, itemValues) else "",
                    state = if (def.state.isNotBlank()) template(def.state, itemValues) else "",
                ),
            )
        }
        return out
    }

    fun progress(plugin: AppPlugin, tool: ContentPart.Tool): PluginProgress? =
        progress(plugin, scope(plugin, tool))

    fun progress(plugin: AppPlugin, s: PluginToolScope): PluginProgress? {
        if (plugin.progressValue.isBlank() || plugin.progressTotal.isBlank()) return null
        val values = s.values
        val v = template("{${plugin.progressValue}}", values).toDoubleOrNull() ?: return null
        val t = template("{${plugin.progressTotal}}", values).toDoubleOrNull() ?: return null
        if (t <= 0.0) return null
        val label = if (plugin.progressLabel.isNotBlank()) template(plugin.progressLabel, values) else ""
        return PluginProgress(v.toInt().coerceAtLeast(0), t.toInt().coerceAtLeast(1), label)
    }

    /** Build a fake completed tool call from the plugin's `sample` block (for the preview button). */
    fun sampleTool(plugin: AppPlugin): ContentPart.Tool? {
        val s = plugin.sample ?: return null
        val toolName = s.optString("tool").trim().ifBlank {
            plugin.tools.firstOrNull()?.replace("*", "sample")
                ?: (plugin.server.ifBlank { "mcp" } + "_sample")
        }
        val input = s.optJSONObject("input")
        val metadata = s.optJSONObject("metadata")
        val output = s.optString("output")
        return ContentPart.Tool(
            callId = "plugin_sample_${plugin.id}",
            name = toolName,
            status = "completed",
            created = 1_000L,
            ran = 1_000L,
            completed = 1_420L,
            input = input,
            inputText = input?.toString() ?: "",
            output = output,
            metadata = metadata,
        )
    }

    private val doneWords = listOf("done", "completed", "complete", "closed", "finished", "success", "succeeded", "ok", "checked", "verified", "passed", "online", "true", "готово", "выполнено", "закрыто", "сделано")
    private val activeWords = listOf("running", "in_progress", "in-progress", "in progress", "doing", "active", "started", "pending", "todo", "open", "queued", "в работе", "в процессе", "открыто", "ожидает")
    private val errorWords = listOf("error", "failed", "fail", "blocked", "cancelled", "canceled", "rejected", "ошибка", "провалено", "заблокировано")

    /** Colour bucket for a state text: done/closed → DONE, doing/running → ACTIVE, failed/blocked → ERROR. */
    fun stateOf(text: String): PluginState {
        if (text.isBlank()) return PluginState.NEUTRAL
        if (errorWords.any { text.contains(it, ignoreCase = true) }) return PluginState.ERROR
        if (doneWords.any { text.contains(it, ignoreCase = true) }) return PluginState.DONE
        if (activeWords.any { text.contains(it, ignoreCase = true) }) return PluginState.ACTIVE
        return PluginState.NEUTRAL
    }
}
