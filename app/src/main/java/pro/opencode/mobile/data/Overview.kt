package pro.opencode.mobile.data

import org.json.JSONObject

/**
 * Root, non-archived sessions with a finished reply newer than the last viewed idle
 * transition (server fields `time.idle` / `time.viewed`), newest reply first.
 */
fun unreadOverviewSessions(
    sessions: List<SessionInfo>,
    activeIds: Set<String> = emptySet(),
): List<SessionInfo> = sessions
    .filter { it.hasUnreadReply }
    .sortedWith(
        compareByDescending<SessionInfo> { it.idle ?: 0L }
            .thenByDescending { it.updated }
            .thenByDescending { it.id in activeIds }
            .thenByDescending { it.id }
    )

/**
 * Maps active session ids to root sessions: an active subagent child keeps its parent
 * (and the parent's parent, if any) marked as running.
 */
fun activeRootSessions(
    activeIds: Set<String>,
    parents: Map<String, String>,
): Set<String> {
    if (activeIds.isEmpty()) return emptySet()
    val out = HashSet<String>()
    for (id in activeIds) {
        var cur: String? = id
        val seen = HashSet<String>()
        while (cur != null && seen.add(cur)) {
            val parent = parents[cur]?.takeIf { it.isNotBlank() }
            if (parent == null) {
                out.add(cur)
                break
            }
            cur = parent
        }
    }
    return out
}

/** Walks `parents` up to the root session id (or returns `id` when it has no known parent). */
fun sessionTreeRoot(id: String, parents: Map<String, String>): String {
    var cur = id
    val seen = HashSet<String>()
    while (seen.add(cur)) {
        val parent = parents[cur]?.takeIf { it.isNotBlank() } ?: return cur
        cur = parent
    }
    return cur
}

/** True when any session of [rootId]'s tree (root itself or a descendant) is running right now. */
fun sessionTreeHasActive(
    rootId: String,
    activeIds: Set<String>,
    parents: Map<String, String>,
): Boolean = activeIds.any { sessionTreeRoot(it, parents) == rootId }

/**
 * Root sessions that should be auto-archived: untouched longer than [days] days,
 * not archived already, not pinned, not running and not the open chat.
 */
fun sessionsToAutoArchive(
    sessions: List<SessionInfo>,
    pinnedIds: Set<String> = emptySet(),
    activeIds: Set<String> = emptySet(),
    now: Long = System.currentTimeMillis(),
    days: Int,
    keepSessionId: String? = null,
): List<SessionInfo> {
    if (days <= 0) return emptyList()
    val cutoff = now - days * 24L * 60L * 60L * 1000L
    return sessions.filter { s ->
        s.parentID == null &&
            !s.isArchived &&
            s.updated > 0L &&
            s.updated < cutoff &&
            s.id !in pinnedIds &&
            s.id !in activeIds &&
            s.id != keepSessionId
    }
}

/**
 * Latest readable line from a newest-first message page: the newest assistant text part
 * (or user text when the agent has not answered yet). Tool calls, reasoning and system
 * notices are skipped, markdown is flattened to one line.
 */
fun overviewPreviewFromRaw(messages: List<JSONObject>, maxChars: Int = 240): String {
    for (raw in messages) {
        val msg = runCatching { parseMessage(raw) }.getOrNull() ?: continue
        val text = when (msg.type) {
            "assistant" -> msg.content
                .filterIsInstance<ContentPart.Text>()
                .map { it.text }
                .lastOrNull { it.isNotBlank() }
            "user" -> msg.text
            else -> null
        } ?: continue
        val cleaned = cleanOverviewPreview(text, maxChars)
        if (cleaned.isNotEmpty()) return cleaned
    }
    return ""
}

/** Flatten markdown and collapse whitespace for one compact two-line preview. */
fun cleanOverviewPreview(raw: String, maxChars: Int = 240): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed.startsWith("<background-result")) return ""
    val noCode = Regex("```[\\s\\S]*?```").replace(trimmed, " ")
    val noImages = Regex("!\\[[^\\]]*]\\([^)]*\\)").replace(noCode, " ")
    val links = Regex("\\[([^\\]]+)]\\([^)]*\\)").replace(noImages, "$1")
    val plain = links
        .replace(Regex("<[^>]+>"), " ")
        .replace(Regex("[#>*_`~]+"), " ")
        .replace(Regex("\\s+"), " ")
        .replace(Regex("\\s+([:;,.!?])"), "$1")
        .trim()
    if (plain.isEmpty()) return ""
    return if (plain.length <= maxChars) plain else plain.take(maxChars - 1).trimEnd() + "…"
}
