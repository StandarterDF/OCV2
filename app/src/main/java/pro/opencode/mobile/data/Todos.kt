package pro.opencode.mobile.data

import org.json.JSONArray
import org.json.JSONObject

/** Tool names that carry a todo list (OpenCode V2 uses `todowrite`; older builds used `todos`/`todo`). */
val TODO_TOOL_NAMES = setOf(
    "todowrite", "todo_write", "todos", "todo", "todoupdate", "todo_update", "todoread", "todo_read",
)

fun isTodoToolName(name: String): Boolean = TODO_TOOL_NAMES.any { it.equals(name, ignoreCase = true) }

private fun normalizeTodoStatus(raw: String): String = when (raw.lowercase()) {
    "completed", "complete", "done", "finished" -> "completed"
    "in_progress", "in-progress", "active", "doing", "started" -> "in_progress"
    else -> "pending"
}

/**
 * Extracts todo items from a tool call. Checks `input.todos` first, then `metadata.todos`
 * (OpenCode V2 mirrors the list there), and tolerates a JSON-string input.
 */
fun parseTodoItems(input: JSONObject?, metadata: JSONObject? = null): List<TodoItem> {
    for (source in listOf(input, metadata)) {
        if (source == null) continue
        val arr = source.optJSONArray("todos") ?: source.optJSONArray("items") ?: runCatching {
            val s = source.optString("todos")
            if (s.startsWith("[")) JSONArray(s) else null
        }.getOrNull() ?: continue
        val list = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val content = o.str("content") ?: o.str("title") ?: o.str("text") ?: o.str("task") ?: return@mapNotNull null
            TodoItem(content, normalizeTodoStatus(o.strOr("status", "pending")), o.str("priority"))
        }
        if (list.isNotEmpty()) return list
    }
    return emptyList()
}
