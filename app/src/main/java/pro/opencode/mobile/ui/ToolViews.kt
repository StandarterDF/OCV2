@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package pro.opencode.mobile.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import pro.opencode.mobile.data.ContentPart
import pro.opencode.mobile.data.FileDiff
import pro.opencode.mobile.data.TodoItem
import pro.opencode.mobile.data.isTodoToolName
import pro.opencode.mobile.data.parseTodoItems

// ---------------------------------------------------------------------------
// Tool metadata helpers
// ---------------------------------------------------------------------------

fun toolTitle(name: String): String = when (name.lowercase()) {
    "shell", "bash" -> "Терминал"
    "read" -> "Чтение"
    "write" -> "Запись"
    "edit", "apply_patch", "patch" -> "Правка"
    "grep" -> "Поиск по коду"
    "glob" -> "Поиск файлов"
    "webfetch", "fetch" -> "Загрузка страницы"
    "websearch" -> "Веб-поиск"
    "todowrite", "todo_write", "todos", "todo", "todoupdate", "todo_update", "todoread", "todo_read" -> "Список задач"
    "task", "agent", "subagent" -> "Субагент"
    "skill" -> "Навык"
    "question" -> "Вопрос"
    else -> name.replaceFirstChar { it.uppercase() }
}

fun toolIcon(name: String): ImageVector = when (name.lowercase()) {
    "shell", "bash" -> Icons.Rounded.Terminal
    "read" -> Icons.Rounded.Description
    "write", "edit", "apply_patch", "patch" -> Icons.Rounded.Edit
    "grep" -> Icons.Rounded.Search
    "glob" -> Icons.Rounded.Folder
    "webfetch", "fetch", "websearch" -> Icons.Rounded.Language
    "todowrite", "todo_write", "todos", "todo", "todoupdate", "todo_update", "todoread", "todo_read" -> Icons.Rounded.TaskAlt
    "skill" -> Icons.Rounded.Build
    "task", "agent", "subagent" -> Icons.Rounded.SmartToy
    "question" -> Icons.Rounded.HelpOutline
    else -> Icons.Rounded.Code
}

@Composable
fun toolStatusColor(status: String): Color = when (status) {
    "completed" -> AccentGreen
    "error" -> AccentRed
    "running", "streaming" -> AccentAmber
    else -> AccentBlue
}

fun toolStatusLabel(status: String): String = when (status) {
    "completed" -> "готово"
    "error" -> "ошибка"
    "running" -> "выполняется"
    "streaming" -> "подготовка"
    else -> status
}

fun toolInputText(tool: ContentPart.Tool, key: String): String? =
    tool.input?.optString(key)?.takeIf { it.isNotBlank() && it != "null" }

private val TOOL_IMAGE_EXTS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif")

/** True when the path/URI points to a raster image the app can preview. */
fun isImagePath(path: String?): Boolean {
    val p = path?.trim().orEmpty()
    if (p.isEmpty()) return false
    if (p.startsWith("data:image", ignoreCase = true)) return true
    return p.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase() in TOOL_IMAGE_EXTS
}

/**
 * Images to show for a tool call: embedded `file` attachments from the result (the read tool
 * returns the picture as `data:image/...`), or the picture path for image-read style tools.
 */
fun toolImageSources(tool: ContentPart.Tool): List<String> {
    if (tool.images.isNotEmpty()) return tool.images
    val name = tool.name.lowercase()
    if (name == "read" || name == "read_image" || name == "view_image" || name == "image" || name == "view") {
        val path = toolInputText(tool, "path")
            ?: toolInputText(tool, "filePath")
            ?: toolInputText(tool, "file")
            ?: toolInputText(tool, "url")
        if (isImagePath(path)) return listOf(path!!)
    }
    return emptyList()
}

/** True for a tool call that returns a picture (read/image/view of a raster file or data URL). */
fun isImageReadTool(tool: ContentPart.Tool): Boolean = toolImageSources(tool).isNotEmpty()

fun toolSummary(tool: ContentPart.Tool): String {
    val input = tool.input
    val name = tool.name.lowercase()
    if (input == null) {
        val raw = tool.inputText.trim()
        return if (raw.isEmpty()) "…" else raw.replace('\n', ' ').take(120)
    }
    return when (name) {
        "shell", "bash" -> input.optString("command").lineSequence().firstOrNull()?.trim().orEmpty().ifEmpty { "команда" }
        "read" -> {
            val p = input.optString("path").ifEmpty { input.optString("filePath") }
            shortPath(p, 3) + if (isImagePath(p)) " · изображение" else ""
        }
        "write", "edit", "apply_patch", "patch" -> shortPath(input.optString("path").ifEmpty { input.optString("filePath") }, 3)
        "grep" -> "«${input.optString("pattern")}»" + input.optString("path").takeIf { it.isNotBlank() }?.let { " в ${shortPath(it, 2)}" }.orEmpty()
        "glob" -> input.optString("pattern") + input.optString("path").takeIf { it.isNotBlank() }?.let { " в ${shortPath(it, 2)}" }.orEmpty()
        "webfetch", "fetch" -> input.optString("url").ifEmpty { input.optString("query") }
        "websearch" -> input.optString("query")
        "todowrite", "todo_write", "todos", "todo", "todoupdate", "todo_update", "todoread", "todo_read" -> {
            val todos = parseTodoItems(input, tool.metadata)
            if (todos.isEmpty()) "список задач"
            else "Выполнено ${todos.count { it.isDone }} из ${todos.size}"
        }
        "task", "agent" -> input.optString("description").ifEmpty { input.optString("subagent_type") }
        "skill" -> input.optString("id").ifEmpty { input.optString("name") }
        "question" -> {
            val q = parseQuestionTool(input).firstOrNull()
            when {
                q == null -> "вопрос к пользователю"
                q.header.isNotEmpty() && q.question.isNotEmpty() && !q.question.contains(q.header, ignoreCase = true) -> "${q.header} · ${q.question}"
                q.question.isNotEmpty() -> q.question
                q.header.isNotEmpty() -> q.header
                else -> "вопрос к пользователю"
            }
        }
        else -> input.keys().asSequence().firstOrNull { k ->
            val v = input.optString(k)
            v.isNotBlank() && v.length < 120
        }?.let { k -> input.optString(k) } ?: ""
    }
}

fun prettyJson(text: String): String = runCatching { JSONObject(text).toString(2) }.getOrDefault(text)

fun parseTodosFromTool(tool: ContentPart.Tool): List<TodoItem> = parseTodoItems(tool.input, tool.metadata)

/** True for todo tools: they are always rendered as a checklist, never as raw JSON. */
private fun isTodoName(name: String): Boolean = isTodoToolName(name)

// ---------------------------------------------------------------------------
// Tool card (inline in chat) — reads like a terminal log entry
// ---------------------------------------------------------------------------

@Composable
fun ToolCard(
    tool: ContentPart.Tool,
    defaultExpanded: Boolean = false,
    onOpenDetail: (ContentPart.Tool) -> Unit,
    onLink: (String) -> Unit = {},
    expanded: Boolean? = null,
    onToggleExpanded: (() -> Unit)? = null,
    onInterrupt: (() -> Unit)? = null,
) {
    val plugins = LocalPlugins.current
    val plugin = remember(plugins, tool) { pro.opencode.mobile.data.PluginEngine.pick(plugins, tool) }
    if (plugin != null) {
        PluginToolCard(
            tool = tool,
            plugin = plugin,
            defaultExpanded = defaultExpanded,
            onOpenDetail = onOpenDetail,
            onLink = onLink,
            expanded = expanded,
            onToggleExpanded = onToggleExpanded,
        )
        return
    }
    val context = LocalContext.current
    var localExpanded by remember(tool.callId) { mutableStateOf(defaultExpanded) }
    val isExpanded = expanded ?: localExpanded
    val toggle = {
        if (onToggleExpanded != null) onToggleExpanded() else localExpanded = !localExpanded
    }
    val accent = toolStatusColor(tool.status)
    val running = tool.status == "running" || tool.status == "streaming"
    val duration = toolDurationMs(tool)

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (tool.status == "error") AccentRed.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { toggle() }.padding(start = 10.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(toolIcon(tool.name), contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = toolTitle(tool.name).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        if (tool.name.lowercase() != "question") {
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = tool.name.lowercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        if (duration != null && duration > 0 && !running) {
                            Spacer(Modifier.width(7.dp))
                            Text(formatDuration(duration), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    val summary = toolSummary(tool)
                    if (summary.isNotBlank()) {
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = if (tool.name.lowercase() in setOf("shell", "bash")) Mono else Barlow,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                }
                if (running) {
                    CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = accent)
                    Spacer(Modifier.width(8.dp))
                } else if (tool.status == "error") {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = "Ошибка", tint = AccentRed, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                    contentDescription = if (isExpanded) "Свернуть" else "Развернуть",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            AnimatedVisibility(visible = isExpanded) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ToolInlineBody(tool, onLink)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { onOpenDetail(tool) }) {
                            Icon(Icons.Rounded.OpenInFull, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ПОДРОБНЕЕ", style = MaterialTheme.typography.labelSmall)
                        }
                        if (running && onInterrupt != null) {
                            TextButton(onClick = onInterrupt) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, tint = AccentRed, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ПРЕРВАТЬ", style = MaterialTheme.typography.labelSmall, color = AccentRed, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        val copyValue = tool.output.ifBlank { tool.inputText }
                        if (copyValue.isNotBlank()) {
                            IconButton(onClick = { copyText(context, copyValue) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Скопировать", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun toolDurationMs(tool: ContentPart.Tool): Long? = when {
    tool.completed != null && tool.created > 0 -> tool.completed - tool.created
    tool.completed != null && tool.ran != null -> tool.completed - tool.ran
    else -> null
}

/**
 * One card for a run of consecutive edits/writes of the same file (see `groupStepEntries`).
 * The header shows the file once, the summed time and a `×N` count; expanding lists every edit.
 */
@Composable
fun MergedToolCard(
    tools: List<ContentPart.Tool>,
    onLink: (String) -> Unit = {},
    expanded: Boolean? = null,
    onToggleExpanded: (() -> Unit)? = null,
    onInterrupt: (() -> Unit)? = null,
) {
    val first = tools.firstOrNull() ?: return
    var localExpanded by remember(first.callId, tools.size) { mutableStateOf(false) }
    val isExpanded = expanded ?: localExpanded
    val toggle = {
        if (onToggleExpanded != null) onToggleExpanded() else localExpanded = !localExpanded
    }
    var detailOpen by remember { mutableStateOf(false) }
    val hasError = tools.any { it.status == "error" }
    val running = tools.any { it.status == "running" || it.status == "streaming" }
    val accent = when {
        hasError -> AccentRed
        running -> AccentAmber
        tools.all { it.status == "completed" } -> AccentGreen
        else -> AccentBlue
    }
    val duration = tools.sumOf { toolDurationMs(it) ?: 0L }.takeIf { it > 0 }
    val names = tools.map { it.name.lowercase() }.distinct().joinToString("+")

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (hasError) AccentRed.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { toggle() }.padding(start = 10.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(toolIcon(first.name), contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = toolTitle(first.name).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = names,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "×${tools.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        if (duration != null && !running) {
                            Spacer(Modifier.width(7.dp))
                            Text(formatDuration(duration), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    val summary = toolSummary(first)
                    if (summary.isNotBlank()) {
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                }
                if (running) {
                    CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = accent)
                    Spacer(Modifier.width(8.dp))
                } else if (hasError) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = "Ошибка", tint = AccentRed, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                    contentDescription = if (isExpanded) "Свернуть" else "Развернуть",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            AnimatedVisibility(visible = isExpanded) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    tools.forEachIndexed { index, tool ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${index + 1}/${tools.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = toolStatusLabel(tool.status).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = toolStatusColor(tool.status),
                                fontWeight = FontWeight.SemiBold,
                            )
                            val d = toolDurationMs(tool)
                            if (d != null && d > 0) {
                                Spacer(Modifier.width(8.dp))
                                Text(formatDuration(d), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        ToolInlineBody(tool, onLink)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { detailOpen = true }) {
                            Icon(Icons.Rounded.OpenInFull, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ПОДРОБНЕЕ", style = MaterialTheme.typography.labelSmall)
                        }
                        if (running && onInterrupt != null) {
                            TextButton(onClick = onInterrupt) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, tint = AccentRed, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ПРЕРВАТЬ", style = MaterialTheme.typography.labelSmall, color = AccentRed, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
    if (detailOpen) {
        MergedToolDetailSheet(tools = tools, onDismiss = { detailOpen = false }, onInterrupt = onInterrupt, onLink = onLink)
    }
}

@Composable
private fun MergedToolDetailSheet(
    tools: List<ContentPart.Tool>,
    onDismiss: () -> Unit,
    onInterrupt: (() -> Unit)? = null,
    onLink: (String) -> Unit = {},
) {
    val first = tools.firstOrNull() ?: return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val running = tools.any { it.status == "running" || it.status == "streaming" }
    val hasError = tools.any { it.status == "error" }
    val accent = when {
        hasError -> AccentRed
        running -> AccentAmber
        else -> AccentGreen
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(toolIcon(first.name), contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = toolTitle(first.name) + " ×" + tools.size,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val total = tools.sumOf { toolDurationMs(it) ?: 0L }
                    Text(
                        text = toolSummary(first) + (if (total > 0) " · " + formatDuration(total) else ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            tools.forEachIndexed { index, tool ->
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, if (tool.status == "error") AccentRed.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${index + 1}/${tools.size} · " + toolStatusLabel(tool.status).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = toolStatusColor(tool.status),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            toolDurationMs(tool)?.takeIf { it > 0 }?.let {
                                Text(formatDuration(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ToolInlineBody(tool, onLink)
                    }
                }
            }
            if (running && onInterrupt != null) {
                Surface(
                    onClick = onInterrupt,
                    shape = RoundedCornerShape(6.dp),
                    color = AccentRed.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, AccentRed.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, tint = AccentRed, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("ПРЕРВАТЬ ВЫПОЛНЕНИЕ", style = MaterialTheme.typography.labelSmall, color = AccentRed, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** Returns the last [count] lines without allocating a list for the whole output. */
private fun tailLines(text: String, count: Int): String {
    val t = text.trimEnd()
    if (count <= 0 || t.isEmpty()) return ""
    var idx = t.length
    var lines = 0
    while (idx > 0 && lines < count) {
        val nl = t.lastIndexOf('\n', idx - 1)
        if (nl < 0) return t
        idx = nl
        lines++
    }
    if (idx <= 0) return t
    return t.substring(idx + 1)
}

@Composable
private fun ToolInlineBody(tool: ContentPart.Tool, onLink: (String) -> Unit) {
    val name = tool.name.lowercase()
    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            isTodoName(name) -> {
                val todos = remember(tool.input, tool.metadata) { parseTodoItems(tool.input, tool.metadata) }
                if (todos.isNotEmpty()) {
                    TodoProgressBar(todos)
                    Spacer(Modifier.height(10.dp))
                    TodoChecklist(todos)
                } else if (tool.output.isNotBlank()) {
                    MonoBlock(tool.output, maxLines = 6)
                } else {
                    Text("Список задач пуст", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            name == "edit" || name == "write" || name == "apply_patch" || name == "patch" -> {
                if (tool.files.isNotEmpty()) {
                    tool.files.forEach { DiffBlock(it, maxLines = 24) }
                } else {
                    val path = toolInputText(tool, "path") ?: toolInputText(tool, "filePath")
                    if (path != null) FilePathLine(path)
                    toolInputText(tool, "oldString")?.let { old -> MonoBlock(old, label = "Было", color = AccentRed, maxLines = 14) }
                    (toolInputText(tool, "newString") ?: toolInputText(tool, "content"))?.let { new -> MonoBlock(new, label = "Стало", color = AccentGreen, maxLines = 18) }
                }
                if (tool.output.isNotBlank() && tool.files.isEmpty()) MonoBlock(tool.output, maxLines = 8)
            }
            name == "shell" || name == "bash" -> {
                toolInputText(tool, "command")?.let { MonoBlock(it, label = "Команда", prefix = "$ ") }
                if (tool.output.isNotBlank()) {
                    val shellRunning = tool.status == "running" || tool.status == "streaming"
                    val shown = if (shellRunning) tailLines(tool.output, 16) else tool.output
                    val exit = tool.metadata?.optInt("exit", 0) ?: 0
                    MonoBlock(
                        shown,
                        label = if (shellRunning) "Вывод · поток" else if (exit != 0) "Вывод · код $exit" else "Вывод",
                        color = if (!shellRunning && exit != 0) AccentRed else null,
                        maxLines = 16,
                    )
                }
            }
            name == "read" -> {
                toolInputText(tool, "path")?.let { FilePathLine(it) }
                val images = toolImageSources(tool)
                if (images.isNotEmpty()) {
                    ToolImagesBlock(images)
                    if (tool.status == "completed") {
                        Text("ИЗОБРАЖЕНИЕ ПРОЧИТАНО", style = MaterialTheme.typography.labelSmall, color = AccentGreen, fontWeight = FontWeight.SemiBold)
                    }
                } else if (tool.output.isNotBlank()) {
                    MonoBlock(tool.output, maxLines = 18)
                }
            }
            name == "webfetch" || name == "fetch" -> {
                toolInputText(tool, "url")?.let { url ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).clickable { onLink(url) },
                        )
                    }
                }
                if (tool.output.isNotBlank()) MonoBlock(tool.output, maxLines = 14)
            }
            name == "grep" || name == "glob" -> {
                if (tool.output.isNotBlank()) MonoBlock(tool.output, maxLines = 16)
                else if (tool.inputText.isNotBlank()) MonoBlock(prettyJson(tool.inputText), maxLines = 8)
            }
            name == "question" -> {
                val items = remember(tool.input, tool.inputText) { questionToolItems(tool) }
                if (items.isNotEmpty()) {
                    QuestionToolBody(tool, items)
                } else {
                    if (tool.inputText.isNotBlank()) MonoBlock(prettyJson(tool.inputText), label = "Вход", maxLines = 12)
                    if (tool.output.isNotBlank()) MonoBlock(tool.output, label = "Результат", maxLines = 16)
                }
            }
            else -> {
                if (tool.images.isNotEmpty()) ToolImagesBlock(tool.images)
                if (tool.inputText.isNotBlank()) MonoBlock(prettyJson(tool.inputText), label = "Вход", maxLines = 12)
                if (tool.output.isNotBlank()) MonoBlock(tool.output, label = "Результат", maxLines = 16)
            }
        }
        if (tool.status == "error" && !tool.error.isNullOrBlank()) {
            Row(modifier = Modifier.fillMaxWidth().background(AccentRed.copy(alpha = 0.10f)), verticalAlignment = Alignment.Top) {
                Box(modifier = Modifier.width(2.dp).height(IntrinsicSize.Max).background(AccentRed))
                Text(
                    text = tool.error,
                    color = AccentRed,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                    modifier = Modifier.padding(9.dp),
                )
            }
        }
    }
}

/** Renders embedded/path images through the chat image loader (tap opens the viewer). */
@Composable
fun ToolImagesBlock(sources: List<String>) {
    if (sources.isEmpty()) return
    val renderer = LocalMarkdownImage.current
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        sources.take(4).forEachIndexed { i, src ->
            if (renderer != null) {
                renderer("Изображение ${i + 1}", src)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Description, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Изображение ${i + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun FilePathLine(path: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Description, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = compactPath(path, 56),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MonoBlock(
    text: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    color: Color? = null,
    prefix: String = "",
    maxLines: Int = Int.MAX_VALUE,
    selectable: Boolean = true,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (label != null) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = color ?: MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            val body: @Composable () -> Unit = {
                Text(
                    text = prefix + text,
                    style = TextStyle(fontFamily = Mono, fontSize = 12.sp, lineHeight = 18.sp, color = color ?: MaterialTheme.colorScheme.onSurface),
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .then(if (maxLines == Int.MAX_VALUE) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .horizontalScroll(rememberScrollState())
                    .padding(10.dp)
            ) {
                if (selectable) SelectionContainer { body() } else body()
            }
        }
    }
}

@Composable
fun DiffBlock(diff: FileDiff, maxLines: Int = Int.MAX_VALUE) {
    val allLines = remember(diff.patch) {
        diff.patch.split('\n').filter { l -> !l.startsWith("Index:") && !l.startsWith("===") && !l.startsWith("---") && !l.startsWith("+++") }
    }
    val inline = maxLines != Int.MAX_VALUE
    val lines = if (inline) allLines.take(maxLines) else allLines
    val hidden = allLines.size - lines.size
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = shortPath(diff.file, 3),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("+${diff.additions}", color = AccentGreen, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Text("-${diff.deletions}", color = AccentRed, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            val baseFg = MaterialTheme.colorScheme.onSurfaceVariant
            val dense = lines.size > 160
            val denseText = if (dense) remember(lines, baseFg) {
                buildAnnotatedString {
                    lines.forEachIndexed { idx, line ->
                        if (idx > 0) append('\n')
                        val (bg, fg) = when {
                            line.startsWith("+") -> AccentGreen.copy(alpha = 0.12f) to AccentGreen
                            line.startsWith("-") -> AccentRed.copy(alpha = 0.12f) to AccentRed
                            line.startsWith("@@") -> Color.Transparent to AccentBlue
                            else -> Color.Transparent to baseFg
                        }
                        withStyle(SpanStyle(color = fg, background = bg)) { append(line.ifEmpty { " " }) }
                    }
                }
            } else null
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (inline) Modifier else Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()))
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 6.dp)
            ) {
                if (denseText != null) {
                    // One text node instead of hundreds of composables: large diffs stay scrollable.
                    Text(
                        text = denseText,
                        style = TextStyle(fontFamily = Mono, fontSize = 11.5.sp, lineHeight = 17.sp),
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    )
                } else {
                    lines.forEach { line ->
                        val (bg, fg) = when {
                            line.startsWith("+") -> AccentGreen.copy(alpha = 0.12f) to AccentGreen
                            line.startsWith("-") -> AccentRed.copy(alpha = 0.12f) to AccentRed
                            line.startsWith("@@") -> Color.Transparent to AccentBlue
                            else -> Color.Transparent to baseFg
                        }
                        Text(
                            text = line.ifEmpty { " " },
                            style = TextStyle(fontFamily = Mono, fontSize = 11.5.sp, lineHeight = 17.sp, color = fg),
                            softWrap = false,
                            modifier = Modifier.fillMaxWidth().background(bg).padding(horizontal = 10.dp),
                        )
                    }
                }
                if (hidden > 0) {
                    Text(
                        text = "… ещё $hidden строк — откройте «Подробнее»",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Todos
// ---------------------------------------------------------------------------

@Composable
fun TodoChecklist(items: List<TodoItem>, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        items.forEach { item ->
            Row(verticalAlignment = Alignment.Top) {
                when {
                    item.isDone -> Icon(Icons.Rounded.CheckCircle, contentDescription = "Готово", tint = AccentGreen, modifier = Modifier.size(17.dp))
                    item.isActive -> CircularProgressIndicator(
                        modifier = Modifier.size(17.dp).padding(2.dp), strokeWidth = 2.dp,
                        color = AccentAmber, trackColor = AccentAmber.copy(alpha = 0.2f),
                    )
                    else -> Icon(Icons.Rounded.RadioButtonUnchecked, contentDescription = "Ожидает", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                }
                Spacer(Modifier.width(9.dp))
                Text(
                    text = item.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (item.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (item.isDone) TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun TodoProgressBar(items: List<TodoItem>, modifier: Modifier = Modifier) {
    val done = items.count { it.isDone }
    val fraction = if (items.isEmpty()) 0f else done.toFloat() / items.size
    LinearProgressIndicator(
        progress = { fraction },
        modifier = modifier.fillMaxWidth().height(3.dp),
        color = if (done == items.size) AccentGreen else AccentAmber,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        drawStopIndicator = {},
    )
}

/** Compact todo strip pinned above the composer: count, current task, progress. */
@Composable
fun TodoBar(items: List<TodoItem>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    val done = items.count { it.isDone }
    val active = items.firstOrNull { it.isActive }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick),
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (done == items.size) "ВСЕ ЗАДАЧИ ВЫПОЛНЕНЫ" else "ЗАДАЧИ $done/${items.size}",
                style = MaterialTheme.typography.labelSmall,
                color = if (done == items.size) AccentGreen else AccentAmber,
                fontWeight = FontWeight.Bold,
            )
            if (active != null) {
                Spacer(Modifier.width(10.dp))
                Text(
                    text = active.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.ChevronRight, contentDescription = "Открыть задачи", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        }
        TodoProgressBar(items)
    }
}

@Composable
fun TodosSheet(items: List<TodoItem>, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 28.dp)) {
            val done = items.count { it.isDone }
            Text("Задачи сессии", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text("ВЫПОЛНЕНО $done ИЗ ${items.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            TodoProgressBar(items)
            Spacer(Modifier.height(16.dp))
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                TodoChecklist(items)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Full-screen tool detail sheet
// ---------------------------------------------------------------------------

@Composable
fun ToolDetailSheet(tool: ContentPart.Tool, onDismiss: () -> Unit, onInterrupt: (() -> Unit)? = null) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = toolStatusColor(tool.status)
    val name = tool.name.lowercase()
    val plugins = LocalPlugins.current
    val plugin = remember(plugins, tool) { pro.opencode.mobile.data.PluginEngine.pick(plugins, tool) }
    val pluginTitle = remember(plugin, tool) { if (plugin != null) pro.opencode.mobile.data.PluginEngine.title(plugin, tool) else "" }
    val imageSources = remember(tool) { toolImageSources(tool) }
    val questionItems = remember(tool.input, tool.inputText) { if (name == "question") questionToolItems(tool) else emptyList() }
    val todoItems = remember(name, tool.input, tool.metadata) {
        if (isTodoName(name)) parseTodoItems(tool.input, tool.metadata) else emptyList()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(toolIcon(tool.name), contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    if (plugin != null) {
                        Text(plugin.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text = (pluginTitle.ifBlank { toolTitle(tool.name) }) + " · " + toolStatusLabel(tool.status).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(toolTitle(tool.name), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text = (if (name == "question") "" else "${tool.name} · ") + toolStatusLabel(tool.status).uppercase() + (tool.completed?.let { c -> if (tool.created > 0 && c > tool.created) " · ${formatDuration(c - tool.created)}" else "" } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (plugin != null) {
                PluginDetailBody(tool, plugin)
            }

            if (imageSources.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ИЗОБРАЖЕНИЕ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ToolImagesBlock(imageSources)
                }
            }

            if (isTodoName(name)) {
                if (todoItems.isNotEmpty()) {
                    Column {
                        TodoProgressBar(todoItems)
                        Spacer(Modifier.height(12.dp))
                        TodoChecklist(todoItems)
                    }
                } else if (tool.output.isNotBlank()) {
                    DetailSection(title = "Результат", text = tool.output) { copyText(context, tool.output) }
                }
            }

            if (questionItems.isNotEmpty()) {
                QuestionToolBody(tool, questionItems)
            }

            if (tool.files.isNotEmpty()) {
                tool.files.forEach { diff -> DiffBlock(diff) }
            }

            val inputToShow: String? = when {
                plugin != null && name == "execute" -> null // nested MCP call is shown via plugin body
                name == "shell" || name == "bash" -> toolInputText(tool, "command")?.let { "$ $it" }
                questionItems.isNotEmpty() -> null
                tool.input != null -> prettyJson(tool.input.toString())
                tool.inputText.isNotBlank() -> prettyJson(tool.inputText)
                else -> null
            }
            if (inputToShow != null && !(isTodoName(name) && todoItems.isNotEmpty())) {
                DetailSection(title = if (name == "shell" || name == "bash") "Команда" else "Входные данные", text = inputToShow) {
                    copyText(context, inputToShow)
                }
            }
            val todoAlreadyShown = isTodoName(name) && todoItems.isNotEmpty()
            // For an image read the picture above replaces the raw "Image read successfully..." text.
            val imageReadStatus = imageSources.isNotEmpty() && name == "read"
            if (tool.output.isNotBlank() && !todoAlreadyShown && !imageReadStatus && questionItems.isEmpty()) {
                DetailSection(title = "Результат", text = tool.output) { copyText(context, tool.output) }
            }
            if (!tool.error.isNullOrBlank()) {
                Row(modifier = Modifier.fillMaxWidth().background(AccentRed.copy(alpha = 0.10f))) {
                    Box(modifier = Modifier.width(3.dp).height(IntrinsicSize.Max).background(AccentRed))
                    Column(modifier = Modifier.padding(11.dp)) {
                        Text("ОШИБКА", style = MaterialTheme.typography.labelSmall, color = AccentRed, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        SelectionContainer {
                            Text(tool.error, style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = AccentRed)
                        }
                    }
                }
            }
            if (tool.status == "streaming" || tool.status == "running") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = AccentAmber)
                    Spacer(Modifier.width(8.dp))
                    Text("ИНСТРУМЕНТ ЕЩЁ ВЫПОЛНЯЕТСЯ…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                }
            }
            if (onInterrupt != null && (tool.status == "streaming" || tool.status == "running")) {
                Surface(
                    onClick = onInterrupt,
                    shape = RoundedCornerShape(6.dp),
                    color = AccentRed.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, AccentRed.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, tint = AccentRed, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("ПРЕРВАТЬ ВЫПОЛНЕНИЕ", style = MaterialTheme.typography.labelSmall, color = AccentRed, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSection(title: String, text: String, onCopy: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onCopy) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(5.dp))
                Text("КОПИРОВАТЬ", style = MaterialTheme.typography.labelSmall)
            }
        }
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(11.dp)) {
                SelectionContainer {
                    Text(
                        text = text,
                        style = TextStyle(fontFamily = Mono, fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurface),
                    )
                }
            }
        }
    }
}
