package pro.opencode.mobile.ui

import pro.opencode.mobile.data.ContentPart
import pro.opencode.mobile.data.ModelRef
import pro.opencode.mobile.data.SessionInfo
import pro.opencode.mobile.data.UiMessage

/**
 * Rows of the chat transcript.
 *
 * Everything the assistant did between two user messages is one [AssistantTurn]: the UI
 * collapses all tool calls, reasoning blocks and intermediate narration of that turn into
 * a single "Tools N · Thoughts M" line (like the official app), leaving only the
 * final answer text visible. Tapping the line expands the whole activity log of the turn.
 */
sealed interface ChatRow {
    val key: String

    data class UserRow(override val key: String, val msg: UiMessage) : ChatRow
    data class AssistantTurn(override val key: String, val messages: List<UiMessage>) : ChatRow
    data class SubagentResultRow(override val key: String, val msg: UiMessage) : ChatRow
    data class ShellResultRow(override val key: String, val msg: UiMessage) : ChatRow
    data class OtherRow(override val key: String, val msg: UiMessage) : ChatRow
}

/**
 * Parsed `<background-result kind="subagent" sessionID="…" state="…" description="…">` message.
 * OpenCode delivers a finished subagent's report to the parent as a user-role message with
 * this markup; the UI renders it as a subagent card, never as raw text.
 */
data class BackgroundResult(
    val kind: String,
    val sessionID: String?,
    val agent: String?,
    val state: String?,
    val description: String?,
    val body: String,
    /** Shell background results: job id, command and exit code (if reported). */
    val id: String? = null,
    val command: String? = null,
    val exit: Int? = null,
)

private val bgAttrRegex = Regex("([A-Za-z_][A-Za-z0-9_-]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')")
private val bgSessionIdRegex = Regex("ses_[A-Za-z0-9]+")

private fun decodeEntities(s: String): String = s
    .replace("&quot;", "\"")
    .replace("&apos;", "'")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&amp;", "&")

fun isBackgroundResult(text: String): Boolean = text.trimStart().startsWith("<background-result")

fun parseBackgroundResult(text: String): BackgroundResult? {
    val t = text.trim()
    if (!t.startsWith("<background-result")) return null
    val tagEnd = t.indexOf('>')
    val openTag = if (tagEnd >= 0) t.substring(0, tagEnd + 1) else t
    val attrs = bgAttrRegex.findAll(openTag).associate {
        val raw = it.groupValues[2].ifEmpty { it.groupValues[3] }
        it.groupValues[1].lowercase() to decodeEntities(raw)
    }
    var body = if (tagEnd >= 0) t.substring(tagEnd + 1) else ""
    val close = body.lastIndexOf("</background-result>")
    if (close >= 0) body = body.substring(0, close)
    // The tag normally has sessionID="ses_…", but tolerate older/newer spellings and
    // just an id mentioned in the opening tag; metadata childID is used as a fallback in UI.
    val sessionId = listOf("sessionid", "session_id", "childid", "child_id", "session")
        .firstNotNullOfOrNull { k -> attrs[k]?.trim()?.takeIf { it.isNotEmpty() } }
        ?: bgSessionIdRegex.find(openTag)?.value
    return BackgroundResult(
        kind = attrs["kind"] ?: "",
        sessionID = sessionId,
        agent = attrs["agent"],
        state = attrs["state"],
        description = attrs["description"],
        body = body.trim(),
        id = attrs["id"] ?: attrs["shellid"] ?: attrs["jobid"],
        command = attrs["command"],
        exit = attrs["exit"]?.trim()?.toIntOrNull(),
    )
}

/** A subagent child session that is running right now (shown in the session info sheet). */
data class ActiveSubagentInfo(val id: String, val agent: String, val title: String, val model: ModelRef?)

/**
 * Subagents of [parent] that are active right now: child sessions from the API whose id is in
 * [activeIds], plus a fallback for just-launched subagents found in loaded tool calls.
 */
fun collectActiveSubagents(
    children: List<SessionInfo>,
    activeIds: Set<String>,
    messages: List<UiMessage>,
): List<ActiveSubagentInfo> {
    val out = ArrayList<ActiveSubagentInfo>()
    val seen = HashSet<String>()
    children.forEach { c ->
        if (c.id in activeIds && seen.add(c.id)) {
            out.add(ActiveSubagentInfo(c.id, c.agent ?: "subagent", c.displayTitle, c.model))
        }
    }
    messages.forEach { m ->
        if (m.type == "assistant") {
            m.content.forEach { p ->
                if (isSubagentTool(p)) {
                    val info = subagentInfo(p as ContentPart.Tool)
                    val cid = info.childSessionId
                    if (cid != null && cid in activeIds && seen.add(cid)) {
                        out.add(ActiveSubagentInfo(cid, info.agent, info.description.ifBlank { "Субагент" }, null))
                    }
                }
            }
        }
    }
    return out
}

/** Activity summary of a subagent's own child session. */
data class SubagentStats(val tools: Int, val thoughts: Int)

fun countSubagentStats(messages: List<UiMessage>): SubagentStats {
    var tools = 0
    var thoughts = 0
    for (m in messages) {
        if (m.type != "assistant") continue
        for (p in m.content) {
            when (p) {
                is ContentPart.Tool -> tools++
                is ContentPart.Reasoning -> if (p.text.isNotBlank()) thoughts++
                else -> Unit
            }
        }
    }
    return SubagentStats(tools, thoughts)
}

/** First meaningful line of a subagent report, skipping the "Статус"/"Модель" meta lines. */
fun backgroundResultPreview(body: String): String {
    val lines = body.lines().map { it.trim() }.filter {
        it.isNotEmpty() && !it.startsWith("**Статус") && !it.startsWith("**Модель") && it != "</background-result>"
    }
    val first = lines.firstOrNull() ?: return ""
    return first.replace("**", "").replace("`", "").trim().take(160)
}

fun buildChatRows(messages: List<UiMessage>): List<ChatRow> {
    val rows = ArrayList<ChatRow>()
    val turn = ArrayList<UiMessage>()

    fun flush() {
        if (turn.isNotEmpty()) {
            rows.add(ChatRow.AssistantTurn("turn_" + turn.first().id, turn.toList()))
            turn.clear()
        }
    }

    for (m in messages) {
        when (m.type) {
            "assistant" -> turn.add(m)
            // OpenCode V2 delivers a subagent's report as a synthetic message with this markup;
            // older builds used a user message. Both become the blue subagent result card.
            "user", "synthetic" -> {
                flush()
                val bg = if (isBackgroundResult(m.text)) parseBackgroundResult(m.text) else null
                if (bg != null) {
                    when (bg.kind.lowercase()) {
                        "subagent" -> rows.add(ChatRow.SubagentResultRow("bg_" + m.id, m))
                        "shell" -> rows.add(ChatRow.ShellResultRow("bg_" + m.id, m))
                        // Other background results (e.g. image generation): no raw XML in the feed.
                        else -> rows.add(ChatRow.OtherRow("o_" + m.id, m.copy(text = bg.body.ifBlank { bg.description.orEmpty() })))
                    }
                } else if (m.type == "user") {
                    rows.add(ChatRow.UserRow("u_" + m.id, m))
                } else {
                    rows.add(ChatRow.OtherRow("o_" + m.id, m))
                }
            }
            // Idle markers are invisible unless they carry an error; they never split a turn.
            "idle" -> if (!m.error.isNullOrBlank()) {
                flush()
                rows.add(ChatRow.OtherRow("o_" + m.id, m))
            }
            else -> {
                flush()
                rows.add(ChatRow.OtherRow("o_" + m.id, m))
            }
        }
    }
    flush()
    return rows
}

/** Short mono summary for a collapsed turn: "Tools 12 · Thoughts 7" (fits on one line). */
fun turnGroupLabel(tools: Int, thoughts: Int): String = when {
    tools > 0 && thoughts > 0 -> "Tools $tools · Thoughts $thoughts"
    tools > 0 -> "Tools $tools"
    else -> "Thoughts $thoughts"
}

/** The `skill` tool loads a reusable procedure; it is shown separately, not inside the tools group. */
fun isSkillTool(part: ContentPart): Boolean =
    part is ContentPart.Tool && part.name.equals("skill", ignoreCase = true)

fun skillToolName(tool: ContentPart.Tool): String {
    val input = tool.input
    if (input != null) {
        for (key in listOf("id", "name", "skill", "skillID", "skill_id")) {
            val v = input.optString(key)
            if (v.isNotBlank() && v != "null") return v
        }
    }
    return toolSummary(tool).ifBlank { "skill" }
}

/** A compaction tool call (if the server ever reports compaction as an assistant tool). */
fun isCompactionTool(part: ContentPart): Boolean =
    part is ContentPart.Tool && part.name.lowercase() in setOf("compact", "compaction")

/**
 * One visual segment of an assistant turn, in chronological order.
 *
 * Tools and reasoning collapse into a [Chain]. Anything that the user must see in the flow
 * (an assistant message, an image read, a skill use, a compaction) closes the current chain
 * and starts a new one after itself.
 */
sealed interface TurnSegment {
    data class Chain(val parts: List<Pair<Int, ContentPart>>) : TurnSegment
    data class Message(val msgIdx: Int, val part: ContentPart.Text) : TurnSegment
    data class Skill(val msgIdx: Int, val tool: ContentPart.Tool) : TurnSegment
    data class Image(val msgIdx: Int, val tool: ContentPart.Tool) : TurnSegment
    data class Compaction(val msgIdx: Int, val tool: ContentPart.Tool) : TurnSegment
}

/**
 * Splits a turn into chains and visible breakers in original part order.
 * [pluginToolIds] are inline plugin cards: they stay visible like subagents and do not break
 * a chain (only messages, image reads, skills and compaction do).
 */
fun buildTurnSegments(
    turn: List<UiMessage>,
    showReasoning: Boolean,
    pluginToolIds: Set<String> = emptySet(),
): List<TurnSegment> {
    val out = ArrayList<TurnSegment>()
    val chain = ArrayList<Pair<Int, ContentPart>>()
    fun flush() {
        if (chain.isNotEmpty()) {
            out.add(TurnSegment.Chain(chain.toList()))
            chain.clear()
        }
    }
    turn.forEachIndexed { msgIdx, m ->
        if (m.type != "assistant") return@forEachIndexed
        m.content.forEach { p ->
            when (p) {
                is ContentPart.Text -> if (p.text.isNotBlank()) {
                    flush()
                    out.add(TurnSegment.Message(msgIdx, p))
                }
                is ContentPart.Reasoning -> if (showReasoning && p.text.isNotBlank()) chain.add(msgIdx to p)
                is ContentPart.Tool -> when {
                    isSkillTool(p) -> {
                        flush()
                        out.add(TurnSegment.Skill(msgIdx, p))
                    }
                    isImageReadTool(p) && !isSubagentTool(p) -> {
                        flush()
                        out.add(TurnSegment.Image(msgIdx, p))
                    }
                    isCompactionTool(p) -> {
                        flush()
                        out.add(TurnSegment.Compaction(msgIdx, p))
                    }
                    else -> chain.add(msgIdx to p)
                }
            }
        }
    }
    flush()
    return out
}

/** All skill usages of a turn in order (message index + tool part). */
fun turnSkills(turn: List<UiMessage>): List<Pair<Int, ContentPart.Tool>> {
    val out = ArrayList<Pair<Int, ContentPart.Tool>>()
    turn.forEachIndexed { msgIdx, m ->
        m.content.forEach { p -> if (isSkillTool(p)) out.add(msgIdx to (p as ContentPart.Tool)) }
    }
    return out
}

val SUBAGENT_TOOL_NAMES = setOf("subagent", "task", "agent")

/** Subagent tools (OpenCode V2 calls them `subagent`; older builds used `task`/`agent`). */
fun isSubagentTool(part: ContentPart): Boolean =
    part is ContentPart.Tool && part.name.lowercase() in SUBAGENT_TOOL_NAMES

/** All subagent launches of a turn in order (message index + tool part). */
fun turnSubagents(turn: List<UiMessage>): List<Pair<Int, ContentPart.Tool>> {
    val out = ArrayList<Pair<Int, ContentPart.Tool>>()
    turn.forEachIndexed { msgIdx, m ->
        m.content.forEach { p -> if (isSubagentTool(p)) out.add(msgIdx to (p as ContentPart.Tool)) }
    }
    return out
}

private fun specialTool(p: ContentPart): Boolean = isSkillTool(p) || isSubagentTool(p)

/** Subagent launches inside one chain (shown as blue rows, kept in the chain count). */
fun chainSubagents(parts: List<Pair<Int, ContentPart>>): List<Pair<Int, ContentPart.Tool>> =
    parts.mapNotNull { (i, p) -> if (isSubagentTool(p)) i to (p as ContentPart.Tool) else null }

/** Inline plugin tools inside one chain (shown as plugin cards, kept in the chain). */
fun chainPluginTools(parts: List<Pair<Int, ContentPart>>, pluginToolIds: Set<String>): List<Pair<Int, ContentPart.Tool>> =
    parts.mapNotNull { (i, p) ->
        if (p is ContentPart.Tool && !specialTool(p) && p.callId in pluginToolIds) i to p else null
    }

/** Regular tools + reasoning of one chain that go into its collapsible group. */
fun chainGroupParts(
    parts: List<Pair<Int, ContentPart>>,
    showReasoning: Boolean,
    pluginToolIds: Set<String> = emptySet(),
): List<Pair<Int, ContentPart>> {
    val out = ArrayList<Pair<Int, ContentPart>>()
    for ((i, p) in parts) {
        val include = when (p) {
            is ContentPart.Tool -> !specialTool(p) && p.callId !in pluginToolIds && !isImageReadTool(p) && !isCompactionTool(p)
            is ContentPart.Reasoning -> showReasoning && p.text.isNotBlank()
            else -> false
        }
        if (include) out.add(i to p)
    }
    return out
}

/** Image-read tool calls: shown inline in the turn (outside the collapsed group) with the picture open. */
fun turnImageTools(turn: List<UiMessage>): List<Pair<Int, ContentPart.Tool>> {
    val out = ArrayList<Pair<Int, ContentPart.Tool>>()
    turn.forEachIndexed { msgIdx, m ->
        m.content.forEach { p ->
            if (p is ContentPart.Tool && !specialTool(p) && isImageReadTool(p)) out.add(msgIdx to p)
        }
    }
    return out
}

/**
 * Tool calls of a turn that a display plugin renders inline (like skills and subagents): they are
 * taken out of the collapsible tools group and shown as plugin cards in the chat flow.
 */
fun turnPluginTools(turn: List<UiMessage>, plugins: List<pro.opencode.mobile.data.AppPlugin>): List<Pair<Int, ContentPart.Tool>> {
    if (plugins.isEmpty()) return emptyList()
    val out = ArrayList<Pair<Int, ContentPart.Tool>>()
    turn.forEachIndexed { msgIdx, m ->
        m.content.forEach { p ->
            if (p is ContentPart.Tool && !specialTool(p) && !pro.opencode.mobile.data.isTodoToolName(p.name) &&
                pro.opencode.mobile.data.PluginEngine.pick(plugins, p) != null
            ) {
                out.add(msgIdx to p)
            }
        }
    }
    return out
}

data class SubagentInfo(
    val agent: String,
    val description: String,
    val prompt: String,
    val model: String?,
    val childSessionId: String?,
    val running: Boolean,
    val failed: Boolean,
    val output: String,
)

private val sessionIdRegex = Regex("sessionID:\\s*(ses_[A-Za-z0-9]+)")

/** Human-readable view of a subagent tool call: who runs, what task, where is its child session. */
fun subagentInfo(tool: ContentPart.Tool, childActive: Boolean? = null): SubagentInfo {
    val input = tool.input
    fun field(vararg keys: String): String? {
        if (input == null) return null
        for (k in keys) {
            val v = input.optString(k)
            if (v.isNotBlank() && v != "null") return v
        }
        return null
    }
    val agent = field("agent", "subagent_type", "subagentType", "name") ?: "subagent"
    val description = field("description", "title", "task") ?: ""
    val prompt = field("prompt", "message", "instructions") ?: ""
    val meta = tool.metadata
    val metaStatus = meta?.optString("status")?.lowercase()
    val childId = meta?.optString("sessionID")?.takeIf { it.isNotBlank() && it != "null" }
        ?: sessionIdRegex.find(tool.output)?.groupValues?.getOrNull(1)
    val metaRunning = metaStatus == "running" || metaStatus == "pending"
    val metaDone = metaStatus in setOf("completed", "done", "succeeded", "error", "failed", "cancelled")
    // A historical subagent call can keep metadata.status=running forever; if its child session
    // is not active on the server, or the call already has a completion time, it is finished.
    val running = when {
        childActive == false -> false
        childActive == true -> tool.status != "error"
        tool.completed != null || metaDone -> false
        else -> tool.status == "running" || tool.status == "streaming" || metaRunning
    }
    val model = runCatching {
        val m = input?.optJSONObject("model") ?: return@runCatching null
        val id = m.optString("id").takeIf { it.isNotBlank() } ?: return@runCatching null
        val provider = m.optString("providerID").takeIf { it.isNotBlank() }
        val variant = m.optString("variant").takeIf { it.isNotBlank() }
        (if (provider != null) "$provider/$id" else id) + (variant?.let { "#$it" } ?: "")
    }.getOrNull()
    return SubagentInfo(
        agent = agent,
        description = description,
        prompt = prompt,
        model = model,
        childSessionId = childId,
        running = running,
        failed = tool.status == "error",
        output = tool.output,
    )
}

/**
 * Parts of a turn that go inside all collapsible activity groups (not visible message text,
 * skills, image reads or compaction). Tools whose callId is in [inlineToolIds]
 * (plugin-rendered MCP tools) stay outside the group.
 */
fun turnGroupParts(turn: List<UiMessage>, showReasoning: Boolean, inlineToolIds: Set<String> = emptySet()): List<Pair<Int, ContentPart>> {
    val out = ArrayList<Pair<Int, ContentPart>>()
    for (seg in buildTurnSegments(turn, showReasoning, inlineToolIds)) {
        if (seg !is TurnSegment.Chain) continue
        for ((msgIdx, p) in seg.parts) {
            when (p) {
                is ContentPart.Tool -> if (!specialTool(p) && p.callId !in inlineToolIds && !isImageReadTool(p)) out.add(msgIdx to p)
                is ContentPart.Reasoning -> if (showReasoning && p.text.isNotBlank()) out.add(msgIdx to p)
                else -> Unit
            }
        }
    }
    return out
}

/** All assistant message texts of a turn in chronological order (every message breaks the chain). */
fun turnVisibleTexts(turn: List<UiMessage>, showReasoning: Boolean, inlineToolIds: Set<String> = emptySet()): List<String> {
    val out = ArrayList<String>()
    for (seg in buildTurnSegments(turn, showReasoning, inlineToolIds)) {
        if (seg is TurnSegment.Message) out.add(seg.part.text)
    }
    return out
}
