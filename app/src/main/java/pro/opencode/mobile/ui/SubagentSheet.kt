@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package pro.opencode.mobile.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import pro.opencode.mobile.AppViewModel
import pro.opencode.mobile.data.ContentPart
import pro.opencode.mobile.data.MessageMedia
import pro.opencode.mobile.data.UiMessage
import pro.opencode.mobile.data.parseMessage

/**
 * Distinct blue row for a launched subagent: "SUBAGENT coder · Release-сборка и проверка exe".
 * Tapping opens the child chat (or [SubagentSheet] while it has no session yet); long-pressing
 * always opens [SubagentSheet] on the task tab, even after the subagent has been created.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SubagentRow(
    info: SubagentInfo,
    tool: ContentPart.Tool,
    stats: SubagentStats? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit = onClick,
) {
    val agentAccent = agentColor(info.agent)
    val accent = when {
        info.failed -> AccentRed
        info.running -> AccentAmber
        else -> agentAccent
    }
    val duration = if (tool.completed != null && tool.created > 0) tool.completed - tool.created else null
    val shape = RoundedCornerShape(6.dp)
    val statsLine = when {
        stats != null -> "Tools ${stats.tools} · Thoughts ${stats.thoughts}"
        info.childSessionId != null -> "Tools … · Thoughts …"
        else -> ""
    }
    Surface(
        shape = shape,
        color = agentAccent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, agentAccent.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.SmartToy, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(8.dp))
            Text("SUBAGENT", style = MaterialTheme.typography.labelSmall, color = agentAccent, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text(
                text = info.agent,
                style = MaterialTheme.typography.bodyMedium,
                color = agentAccent,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            if (info.description.isNotBlank()) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "· ${info.description}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            when {
                info.running -> CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.6.dp, color = accent)
                info.failed -> Icon(Icons.Rounded.ErrorOutline, contentDescription = "Ошибка", tint = AccentRed, modifier = Modifier.size(14.dp))
                duration != null && duration > 0 -> Text(formatDuration(duration), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Rounded.ChevronRight, contentDescription = "Открыть субагента", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        }
            if (statsLine.isNotEmpty()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = statsLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 23.dp),
                )
            }
        }
    }
}

/**
 * Blue card for a finished subagent's report that OpenCode delivers to the parent session as
 * `<background-result kind="subagent" …>`. Tap opens the subagent's full chat (child session).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SubagentResultCard(
    result: BackgroundResult,
    stats: SubagentStats?,
    childActive: Boolean? = null,
    hasSessionId: Boolean = result.sessionID != null,
    onClick: () -> Unit,
    onLongClick: () -> Unit = onClick,
) {
    val st = result.state?.lowercase()
    val rawRunning = st == "running" || st == "pending"
    // A running report is stale once the child session is no longer active on the server.
    val running = when {
        childActive == false -> false
        childActive == true -> rawRunning || st == null || st.isBlank()
        else -> rawRunning
    }
    val failed = st == "failed" || st == "error"
    val completed = st == "completed" || st == "done" || st == "succeeded" || (rawRunning && childActive == false)
    val title = result.description?.takeIf { it.isNotBlank() } ?: "Результат субагента"
    val accent = result.agent?.takeIf { it.isNotBlank() }?.let { agentColor(it) } ?: AccentBlue
    val shape = RoundedCornerShape(6.dp)
    Surface(
        shape = shape,
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.SmartToy, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(8.dp))
                Text("SUBAGENT", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                if (!result.agent.isNullOrBlank()) {
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = result.agent,
                        style = MaterialTheme.typography.bodyMedium,
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(9.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                // Status is an icon, not a word: spinner while working, check when done, error on failure.
                when {
                    running -> CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.8.dp, color = AccentAmber)
                    failed -> Icon(Icons.Rounded.ErrorOutline, contentDescription = "Ошибка", tint = AccentRed, modifier = Modifier.size(16.dp))
                    completed -> Icon(Icons.Rounded.CheckCircle, contentDescription = "Завершён", tint = AccentGreen, modifier = Modifier.size(16.dp))
                    else -> Icon(Icons.Rounded.RadioButtonUnchecked, contentDescription = result.state ?: "Результат", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Rounded.ChevronRight, contentDescription = "Открыть чат субагента", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
            // Second line: how much the subagent did in its own session instead of an answer preview.
            val statsLine = when {
                stats != null -> "Tools ${stats.tools} · Thoughts ${stats.thoughts}"
                hasSessionId -> "Tools … · Thoughts …"
                else -> ""
            }
            if (statsLine.isNotEmpty()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = statsLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 23.dp),
                )
            }
        }
    }
}

/**
 * Card for a finished background shell job delivered as `<background-result kind="shell">`:
 * shows the command first line and status; tap expands the full command and output.
 */
@Composable
fun BackgroundShellCard(result: BackgroundResult) {
    var expanded by remember(result.command, result.body) { mutableStateOf(false) }
    val st = result.state?.lowercase()
    val running = st == "running" || st == "pending" || st == "in_progress"
    val failed = st == "error" || st == "failed" || (result.exit != null && result.exit != 0)
    val accent = when {
        failed -> AccentRed
        running -> AccentAmber
        else -> AccentGreen
    }
    val command = result.command?.trim().orEmpty()
    val summary = command.lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { "shell" }
    val exitText = result.exit?.let { " · код $it" }.orEmpty()
    Surface(
        onClick = { expanded = !expanded },
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (failed) AccentRed.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Terminal, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "ТЕРМИНАЛ",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            "shell" + (result.state?.takeIf { it.isNotBlank() }?.let { " · ${it.lowercase()}" } ?: "") + exitText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
                when {
                    running -> CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = AccentAmber)
                    failed -> Icon(Icons.Rounded.ErrorOutline, contentDescription = "Ошибка", tint = AccentRed, modifier = Modifier.size(15.dp))
                    else -> Icon(Icons.Rounded.CheckCircle, contentDescription = "Завершено", tint = AccentGreen, modifier = Modifier.size(15.dp))
                }
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                    contentDescription = if (expanded) "Свернуть" else "Развернуть",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (command.isNotBlank()) {
                            MonoBlock(command, label = "Команда", prefix = "$ ")
                        }
                        if (result.body.isNotBlank()) {
                            MonoBlock(
                                result.body,
                                label = if (failed) "Вывод · ошибка" else "Вывод",
                                color = if (failed) AccentRed else null,
                                maxLines = Int.MAX_VALUE,
                            )
                        } else {
                            Text("Нет вывода", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full-height sheet with everything about a subagent: who it is, its prompt, its live
 * child-session transcript (polled while open) and the final result.
 */
@Composable
fun SubagentSheet(vm: AppViewModel, tool: ContentPart.Tool, initialTab: String = "log", onDismiss: () -> Unit) {
    val info = remember(tool, vm.activeSessions) {
        val base = subagentInfo(tool)
        if (base.childSessionId != null) base.copy(running = base.childSessionId in vm.activeSessions) else base
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    var tab by remember(tool, initialTab) { mutableStateOf(initialTab) }
    var childMessages by remember(info.childSessionId) { mutableStateOf<List<UiMessage>>(emptyList()) }
    var childLoading by remember(info.childSessionId) { mutableStateOf(info.childSessionId != null) }
    var childError by remember(info.childSessionId) { mutableStateOf<String?>(null) }
    var liveNow by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(info.running) {
        while (info.running) {
            liveNow = System.currentTimeMillis()
            delay(500)
        }
    }
    LaunchedEffect(info.childSessionId) {
        val cid = info.childSessionId ?: return@LaunchedEffect
        while (true) {
            try {
                val page = vm.api.getMessages(cid, limit = 40, order = "desc")
                childMessages = withContext(Dispatchers.IO) {
                    page.data.reversed().map {
                        MessageMedia.sanitizeMessage(it)
                        parseMessage(it)
                    }
                }
                childLoading = false
                childError = null
            } catch (e: Exception) {
                childLoading = false
                if (childMessages.isEmpty()) childError = e.message ?: "Не удалось загрузить журнал субагента"
            }
            if (!info.running) break
            delay(1500L)
        }
    }

    val duration = if (tool.completed != null && tool.created > 0) tool.completed - tool.created else null
    val liveDuration = if (info.running && tool.created > 0) (liveNow - tool.created).coerceAtLeast(0) else duration

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.SmartToy, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("СУБАГЕНТ · ${info.agent.uppercase()}", style = MaterialTheme.typography.labelSmall, color = AccentBlue, fontWeight = FontWeight.Bold)
                    Text(
                        text = info.description.ifBlank { info.agent },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    info.running -> {
                        CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.6.dp, color = AccentAmber)
                        Spacer(Modifier.width(7.dp))
                        Text("РАБОТАЕТ · ${formatDuration(liveDuration)}", style = MaterialTheme.typography.labelSmall, color = AccentAmber, fontWeight = FontWeight.Bold)
                    }
                    info.failed -> Text("ОШИБКА" + (liveDuration?.let { " · ${formatDuration(it)}" } ?: ""), style = MaterialTheme.typography.labelSmall, color = AccentRed, fontWeight = FontWeight.Bold)
                    else -> Text("ЗАВЕРШЁН" + (liveDuration?.let { " · ${formatDuration(it)}" } ?: ""), style = MaterialTheme.typography.labelSmall, color = AccentGreen, fontWeight = FontWeight.Bold)
                }
                info.model?.let {
                    Spacer(Modifier.width(10.dp))
                    Text("· ${it.uppercase()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.weight(1f))
                info.childSessionId?.let { sid ->
                    Text(
                        text = sid,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { copyText(context, sid, "ID сессии скопирован") }.padding(start = 8.dp),
                    )
                }
            }

            SegmentedControl(
                options = listOf("log" to "Журнал", "task" to "Задание"),
                selected = tab,
                onSelect = { tab = it },
            )

            if (tab == "task") {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val taskPrompt = info.prompt.ifBlank {
                        childMessages.firstOrNull { it.type == "user" && !isBackgroundResult(it.text) }?.text.orEmpty()
                    }
                    MonoEyebrow("Задание")
                    if (taskPrompt.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
                            SelectionContainer {
                                Text(taskPrompt, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(12.dp))
                            }
                        }
                    } else if (childLoading) {
                        Text("Загружаем задание…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("Промпт не передан", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val ack = info.output.startsWith("The subagent is working in the background")
                    if (info.output.isNotBlank() && !ack) {
                        MonoEyebrow("Результат")
                        Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
                            SelectionContainer {
                                Text(info.output, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(12.dp))
                            }
                        }
                    }
                }
            } else {
                when {
                    info.childSessionId == null -> {
                        Text(
                            if (info.output.isNotBlank()) info.output else "Журнал недоступен: сервер не вернул sessionID субагента.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    childMessages.isEmpty() && childLoading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = AccentBlue)
                            Spacer(Modifier.width(8.dp))
                            Text("ЗАГРУЖАЕМ ЖУРНАЛ…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    childMessages.isEmpty() && childError != null -> {
                        Text("Не удалось загрузить журнал: $childError", style = MaterialTheme.typography.bodySmall, color = AccentRed)
                    }
                    childMessages.isEmpty() -> {
                        Text("Субагент пока ничего не записал.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    else -> {
                        val listState = rememberLazyListState()
                        LaunchedEffect(childMessages.size) {
                            if (childMessages.isNotEmpty()) listState.scrollToItem(childMessages.lastIndex)
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            itemsIndexed(childMessages, key = { i, m -> m.id.ifBlank { "cm_$i" } }) { _, m ->
                                SubagentMessageRow(m, info.agent, onLink = { url -> vm.browserUrl = url })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubagentMessageRow(m: UiMessage, agent: String, onLink: (String) -> Unit) {
    when (m.type) {
        "user" -> Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Box(modifier = Modifier.width(2.dp).fillMaxHeight().background(AccentBlue))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (m.text.startsWith("<background-result")) "РЕЗУЛЬТАТ СУБАГЕНТА" else "ЗАДАНИЕ",
                    style = MaterialTheme.typography.labelSmall,
                    color = AccentBlue,
                    fontWeight = FontWeight.Bold,
                )
                SelectionContainer {
                    Text(m.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        "assistant" -> Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = agent.uppercase() + (m.model?.let { " / ${it.providerID}/${it.id}".uppercase() + (it.variant?.let { v -> " · ${v.uppercase()}" } ?: "") } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                m.durationMs?.takeIf { it > 0 && !m.streaming }?.let {
                    Text(formatDuration(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            m.content.forEach { p ->
                when (p) {
                    is ContentPart.Text -> if (p.text.isNotBlank()) MarkdownText(
                        text = p.text,
                        onLink = onLink,
                        streaming = p.streaming,
                        cacheScope = "subagent",
                    )
                    is ContentPart.Tool -> ToolLogRow(p)
                    is ContentPart.Reasoning -> Unit
                }
            }
        }
        else -> Unit
    }
}

/** Compact tool entry inside the subagent transcript. */
@Composable
private fun ToolLogRow(tool: ContentPart.Tool) {
    val accent = toolStatusColor(tool.status)
    val running = tool.status == "running" || tool.status == "streaming"
    val duration = if (tool.completed != null && tool.created > 0) tool.completed - tool.created else null
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(toolIcon(tool.name), contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(toolTitle(tool.name).uppercase(), style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Text(tool.name.lowercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val summary = toolSummary(tool)
                if (summary.isNotBlank()) {
                    Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                }
            }
            when {
                running -> CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.6.dp, color = accent)
                tool.status == "error" -> Icon(Icons.Rounded.ErrorOutline, contentDescription = "Ошибка", tint = AccentRed, modifier = Modifier.size(14.dp))
                duration != null && duration > 0 -> Text(formatDuration(duration), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}
