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
@androidx.compose.runtime.Immutable
sealed interface ChatRow {
    val key: String

    data class UserRow(override val key: String, val msg: UiMessage) : ChatRow
    class AssistantTurn(
        override val key: String,
        val messages: List<UiMessage>,
        /** Render-time derived data cached on this row instance and reused across streaming updates. */
        internal val runtime: AssistantTurnRuntime = AssistantTurnRuntime(),
    ) : ChatRow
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

private object BackgroundResultCache {
    private const val MAX = 64
    private val map = object : LinkedHashMap<String, BackgroundResult?>(MAX, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BackgroundResult?>?): Boolean = size > MAX
    }
    @Synchronized fun lookup(text: String): Pair<Boolean, BackgroundResult?> =
        if (map.containsKey(text)) true to map[text] else false to null
    @Synchronized fun store(text: String, value: BackgroundResult?) { map[text] = value }
}

fun parseBackgroundResult(text: String): BackgroundResult? {
    val (hit, cached) = BackgroundResultCache.lookup(text)
    if (hit) return cached
    val t = text.trim()
    if (!t.startsWith("<background-result")) {
        BackgroundResultCache.store(text, null)
        return null
    }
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
    val result = BackgroundResult(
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
    BackgroundResultCache.store(text, result)
    return result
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
private val bgPreviewCache = object : LinkedHashMap<String, String>(32, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 64
}

fun backgroundResultPreview(body: String): String {
    synchronized(bgPreviewCache) { bgPreviewCache[body]?.let { return it } }
    val lines = body.lines().map { it.trim() }.filter {
        it.isNotEmpty() && !it.startsWith("**Статус") && !it.startsWith("**Модель") && it != "</background-result>"
    }
    val first = lines.firstOrNull() ?: return ""
    val result = first.replace("**", "").replace("`", "").trim().take(160)
    synchronized(bgPreviewCache) { bgPreviewCache[body] = result }
    return result
}

/**
 * Incremental row builder for LazyColumn: reuses the same ChatRow instances for turns whose
 * messages did not change (historical rows are immutable once finished). Reusing instances
 * lets Compose skip their item composables while another turn streams or the list recomposes.
 */
class ChatRowsCache {
    private var lastMessages: List<UiMessage> = emptyList()
    private var lastRows: List<ChatRow> = emptyList()
    private val byKey = HashMap<String, ChatRow>()
    private var lastTodoSize = -1
    private var lastTodoMessage: UiMessage? = null
    private var lastTodos: List<pro.opencode.mobile.data.TodoItem> = emptyList()

    private fun messageHasTodoTool(m: UiMessage): Boolean =
        m.type == "assistant" && m.content.any { it is ContentPart.Tool && pro.opencode.mobile.data.isTodoToolName(it.name) }

    fun todos(messages: List<UiMessage>): List<pro.opencode.mobile.data.TodoItem> {
        val last = messages.lastOrNull()
        if (messages.size == lastTodoSize && last === lastTodoMessage) return lastTodos
        val prevLast = lastTodoMessage
        val onlyStreamingLast = messages.size == lastTodoSize && last != null && prevLast != null &&
            last.type == "assistant" && prevLast.type == "assistant" &&
            !messageHasTodoTool(last) && !messageHasTodoTool(prevLast)
        if (!onlyStreamingLast) lastTodos = pro.opencode.mobile.data.extractTodos(messages)
        lastTodoSize = messages.size
        lastTodoMessage = last
        return lastTodos
    }

    fun build(messages: List<UiMessage>): List<ChatRow> {
        if (messages === lastMessages) return lastRows
        if (messages.isEmpty()) {
            lastMessages = messages
            lastRows = emptyList()
            byKey.clear()
            return lastRows
        }
        // Fast path 1: only the last message changed (streaming delta).
        if (lastMessages.isNotEmpty() && messages.size == lastMessages.size &&
            sameRefs(messages, 0, lastMessages, 0, messages.size - 1)
        ) {
            val lastNew = messages.last()
            val lastOld = lastMessages.last()
            val oldLastRow = lastRows.lastOrNull()
            if (lastNew !== lastOld && lastNew.type == lastOld.type && oldLastRow != null) {
                val newRow = when {
                    lastNew.type == "assistant" && oldLastRow is ChatRow.AssistantTurn -> {
                        val turn = ArrayList<UiMessage>(oldLastRow.messages.size + 1)
                        turn.addAll(oldLastRow.messages.dropLast(1))
                        turn.add(lastNew)
                        ChatRow.AssistantTurn(oldLastRow.key, turn, oldLastRow.runtime)
                    }
                    lastNew.type != "assistant" -> buildChatRows(listOf(lastNew)).firstOrNull()
                    else -> buildChatRows(listOf(lastNew)).firstOrNull()
                }
                if (newRow != null) {
                    val out = ArrayList<ChatRow>(lastRows.size)
                    out.addAll(lastRows.subList(0, lastRows.size - 1))
                    out.add(newRow)
                    byKey.remove(oldLastRow.key)
                    byKey[newRow.key] = newRow
                    return commit(messages, out, rebuildIndex = false)
                }
            }
        }
        // Fast path 2: one message appended (new step / sent message).
        if (lastMessages.isNotEmpty() && messages.size == lastMessages.size + 1 &&
            sameRefs(messages, 0, lastMessages, 0, lastMessages.size)
        ) {
            val lastNew = messages.last()
            val oldLastRow = lastRows.lastOrNull()
            val extendTurn = lastNew.type == "assistant" && oldLastRow is ChatRow.AssistantTurn
            val newRow = if (extendTurn) {
                val oldTurn = oldLastRow as ChatRow.AssistantTurn
                val turn = ArrayList<UiMessage>(oldTurn.messages.size + 1)
                turn.addAll(oldTurn.messages)
                turn.add(lastNew)
                ChatRow.AssistantTurn(oldTurn.key, turn, oldTurn.runtime)
            } else {
                buildChatRows(listOf(lastNew)).firstOrNull()
            }
            if (newRow != null) {
                val out = ArrayList<ChatRow>(lastRows.size + 1)
                if (extendTurn) {
                    out.addAll(lastRows.subList(0, lastRows.size - 1))
                    out.add(newRow)
                } else {
                    out.addAll(lastRows)
                    out.add(newRow)
                }
                byKey[newRow.key] = newRow
                return commit(messages, out, rebuildIndex = false)
            }
        }
        // Fast path 3: older history prepended.
        if (lastMessages.isNotEmpty() && messages.size > lastMessages.size) {
            val offset = messages.size - lastMessages.size
            if (sameRefs(messages, offset, lastMessages, 0, lastMessages.size)) {
                val olderRows = buildChatRows(messages.subList(0, offset))
                val out = ArrayList<ChatRow>(olderRows.size + lastRows.size)
                val olderLast = olderRows.lastOrNull()
                val oldFirst = lastRows.firstOrNull()
                if (olderLast is ChatRow.AssistantTurn && oldFirst is ChatRow.AssistantTurn) {
                    out.addAll(olderRows.subList(0, olderRows.size - 1))
                    val merged = ArrayList<UiMessage>(olderLast.messages.size + oldFirst.messages.size)
                    merged.addAll(olderLast.messages)
                    merged.addAll(oldFirst.messages)
                    out.add(ChatRow.AssistantTurn(olderLast.key, merged, oldFirst.runtime))
                    out.addAll(lastRows.subList(1, lastRows.size))
                } else {
                    out.addAll(olderRows)
                    out.addAll(lastRows)
                }
                return commit(messages, out)
            }
        }
        // Fallback: rebuild rows and reuse unchanged row instances by key.
        val fresh = buildChatRows(messages)
        val out = ArrayList<ChatRow>(fresh.size)
        for (row in fresh) {
            val old = byKey[row.key]
            val reused = when {
                row is ChatRow.AssistantTurn && old is ChatRow.AssistantTurn ->
                    if (sameMessageRefs(row.messages, old.messages)) old
                    else ChatRow.AssistantTurn(row.key, row.messages, old.runtime)
                row is ChatRow.UserRow && old is ChatRow.UserRow ->
                    if (row.msg === old.msg) old else row
                row is ChatRow.SubagentResultRow && old is ChatRow.SubagentResultRow ->
                    if (row.msg === old.msg) old else row
                row is ChatRow.ShellResultRow && old is ChatRow.ShellResultRow ->
                    if (row.msg === old.msg) old else row
                row is ChatRow.OtherRow && old is ChatRow.OtherRow ->
                    if (row.msg === old.msg) old else row
                else -> row
            }
            out.add(reused)
        }
        if (out.size == lastRows.size) {
            var sameRows = true
            for (i in out.indices) {
                if (out[i] !== lastRows[i]) {
                    sameRows = false
                    break
                }
            }
            if (sameRows) {
                lastMessages = messages
                return lastRows
            }
        }
        return commit(messages, out)
    }

    private fun commit(messages: List<UiMessage>, rows: List<ChatRow>, rebuildIndex: Boolean = true): List<ChatRow> {
        lastMessages = messages
        lastRows = rows
        if (rebuildIndex) {
            byKey.clear()
            rows.forEach { byKey[it.key] = it }
        }
        return rows
    }

    private fun sameRefs(a: List<UiMessage>, ai: Int, b: List<UiMessage>, bi: Int, count: Int): Boolean {
        for (k in 0 until count) if (a[ai + k] !== b[bi + k]) return false
        return true
    }

    private fun sameMessageRefs(a: List<UiMessage>, b: List<UiMessage>): Boolean {
        if (a.size != b.size) return false
        for (i in a.indices) if (a[i] !== b[i]) return false
        return true
    }
}

fun uniqueChatRowKeys(rows: List<ChatRow>): List<String> {
    if (rows.isEmpty()) return emptyList()
    val seen = HashMap<String, Int>(rows.size)
    return rows.map { row ->
        val count = (seen[row.key] ?: 0) + 1
        seen[row.key] = count
        if (count == 1) row.key else "${row.key}#$count"
    }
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

private val FILE_EDIT_TOOL_NAMES = setOf("edit", "write", "apply_patch", "patch")

/** File-edit tools: consecutive calls on the same file are folded into one card. */
fun isFileEditTool(part: ContentPart): Boolean {
    val tool = part as? ContentPart.Tool ?: return false
    return tool.name.lowercase() in FILE_EDIT_TOOL_NAMES
}

/** Target file of an edit/write tool; null when the call has no single path (or several files). */
fun editToolPath(tool: ContentPart.Tool): String? {
    val input = tool.input ?: return null
    val path = input.optString("path").ifBlank { input.optString("filePath") }.trim()
    if (path.isEmpty()) return null
    return path.replace('\\', '/')
}

/** One entry inside a group step: a single part or a run of same-file edits. */
sealed interface StepEntry {
    val index: Int
    data class Single(override val index: Int, val part: ContentPart) : StepEntry
    data class EditRun(override val index: Int, val tools: List<ContentPart.Tool>) : StepEntry
}

/**
 * Folds consecutive edit/write calls on the same file (within one step) into [StepEntry.EditRun].
 * A lone edit stays a [StepEntry.Single] so it renders exactly as before.
 */
fun groupStepEntries(parts: List<ContentPart>): List<StepEntry> {
    val out = ArrayList<StepEntry>()
    var runPath: String? = null
    var runStart = 0
    val run = ArrayList<ContentPart.Tool>()
    fun flush() {
        if (run.isEmpty()) return
        if (run.size == 1) out.add(StepEntry.Single(runStart, run[0]))
        else out.add(StepEntry.EditRun(runStart, run.toList()))
        run.clear()
        runPath = null
    }
    parts.forEachIndexed { i, p ->
        val tool = p as? ContentPart.Tool
        val path = if (tool != null && isFileEditTool(tool)) editToolPath(tool) else null
        if (path != null && path == runPath) {
            run.add(tool!!)
        } else {
            flush()
            if (path != null) {
                runPath = path
                runStart = i
                run.add(tool!!)
            } else {
                out.add(StepEntry.Single(i, p))
            }
        }
    }
    flush()
    return out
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
