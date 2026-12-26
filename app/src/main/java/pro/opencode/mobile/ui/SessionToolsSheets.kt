package pro.opencode.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pro.opencode.mobile.AppViewModel
import pro.opencode.mobile.data.AutomationInfo
import pro.opencode.mobile.data.FileDiff
import pro.opencode.mobile.data.formatCost
import pro.opencode.mobile.ui.formatTokens

@Composable
private fun SheetHeader(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onClose) {
            Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** "Изменения сессии": files touched by the agent's tool calls with their patches. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionDiffSheet(vm: AppViewModel, sessionId: String, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var diffs by remember(sessionId) { mutableStateOf<List<FileDiff>?>(null) }
    var error by remember(sessionId) { mutableStateOf<String?>(null) }
    var tick by remember(sessionId) { mutableIntStateOf(0) }
    LaunchedEffect(sessionId, tick) {
        error = null
        runCatching { withContext(Dispatchers.IO) { vm.api.sessionDiff(sessionId) } }
            .onSuccess { diffs = it }
            .onFailure { error = it.message ?: "Не удалось загрузить изменения"; diffs = emptyList() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SheetHeader(Icons.Rounded.CallSplit, "Изменения сессии", "ФАЙЛЫ, КОТОРЫЕ МЕНЯЛ АГЕНТ", onClose = onDismiss)
            val list = diffs
            when {
                list == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AccentAmber)
                    Spacer(Modifier.width(8.dp))
                    Text("Загружаем изменения…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                error != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed, modifier = Modifier.weight(1f))
                    TextButton(onClick = { tick++ }) { Text("Повторить") }
                }
                list.isEmpty() -> Text("В этой сессии пока нет изменений файлов.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> {
                    val plus = list.sumOf { it.additions }
                    val minus = list.sumOf { it.deletions }
                    Text(
                        "Файлов: ${list.size} · +$plus −$minus",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    list.forEach { d -> DiffBlock(d) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { tick++ }) { Text("Обновить") }
            }
        }
    }
}

/** "Сохранённые разрешения": rules that auto-approve tools (usually saved with "Всегда"). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedPermissionsSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { vm.loadSavedPermissions() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SheetHeader(Icons.Rounded.Check, "Сохранённые разрешения", "ПРАВИЛА «ВСЕГДА РАЗРЕШАТЬ» НА СЕРВЕРЕ", tint = AccentGreen, onClose = onDismiss)
            val list = vm.savedPermissions
            if (vm.savedPermissionsLoading && list.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AccentAmber)
                    Spacer(Modifier.width(8.dp))
                    Text("Загружаем…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else if (list.isEmpty()) {
                Text("Сохранённых разрешений нет.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("Нажмите на правило, чтобы скопировать ресурс. Корзина отзывает разрешение.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                list.forEach { p ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(
                                modifier = Modifier.weight(1f).clickable { copyText(context, p.resource, "Ресурс скопирован") },
                            ) {
                                Text(
                                    text = "${p.action} · ${vm.projects.firstOrNull { it.id == p.projectID }?.name ?: "проект"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AccentGreen,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = p.resource,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { vm.deleteSavedPermission(p.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Отозвать разрешение", tint = AccentRed, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** "Автоматизации": timers/cron jobs on the server — pause, resume, run now, delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutomationsSheet(vm: AppViewModel, directory: String, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<AutomationInfo>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) {
        error = null
        runCatching { withContext(Dispatchers.IO) { vm.api.listAutomations(directory.ifBlank { null }) } }
            .onSuccess { items = it }
            .onFailure { error = it.message ?: "Не удалось загрузить автоматизации"; items = emptyList() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SheetHeader(Icons.Rounded.PlayArrow, "Автоматизации", "ТАЙМЕРЫ И CRON НА СЕРВЕРЕ", tint = AccentAmber, onClose = onDismiss)
            val list = items
            when {
                list == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AccentAmber)
                    Spacer(Modifier.width(8.dp))
                    Text("Загружаем…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                error != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed, modifier = Modifier.weight(1f))
                    TextButton(onClick = { tick++ }) { Text("Повторить") }
                }
                list.isEmpty() -> Text("Автоматизаций нет.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> list.forEach { a ->
                    val accent = when (a.status) {
                        "active" -> AccentGreen
                        "paused" -> AccentAmber
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, if (a.status == "active") AccentGreen.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(a.name.ifBlank { a.id }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${a.status.uppercase()} · ${a.triggerText} · запусков: ${a.runCount}" + (a.lastOutcome?.let { " · $it" } ?: ""),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                                        color = accent,
                                        maxLines = 2,
                                    )
                                    if (a.directory.isNotBlank()) {
                                        Text(compactPath(a.directory, 46), style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (a.running) CircularProgressIndicator(modifier = Modifier.padding(end = 6.dp).size(14.dp), strokeWidth = 1.8.dp, color = AccentAmber)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (a.status == "active") {
                                    TextButton(enabled = busy != a.id, onClick = {
                                        busy = a.id
                                        scope.launch {
                                            runCatching { withContext(Dispatchers.IO) { vm.api.pauseAutomation(a.id) } }
                                                .onSuccess { vm.notice = "Автоматизация на паузе" }
                                                .onFailure { vm.notice = it.message ?: "Не удалось поставить на паузу" }
                                            busy = null
                                            tick++
                                        }
                                    }) { Text("Пауза", style = MaterialTheme.typography.labelSmall) }
                                } else if (a.status == "paused") {
                                    TextButton(enabled = busy != a.id, onClick = {
                                        busy = a.id
                                        scope.launch {
                                            runCatching { withContext(Dispatchers.IO) { vm.api.resumeAutomation(a.id) } }
                                                .onSuccess { vm.notice = "Автоматизация возобновлена" }
                                                .onFailure { vm.notice = it.message ?: "Не удалось возобновить" }
                                            busy = null
                                            tick++
                                        }
                                    }) { Text("Продолжить", style = MaterialTheme.typography.labelSmall) }
                                }
                                TextButton(enabled = busy != a.id, onClick = {
                                    busy = a.id
                                    scope.launch {
                                        runCatching { withContext(Dispatchers.IO) { vm.api.runAutomation(a.id) } }
                                            .onSuccess { vm.notice = "Запущено сейчас" }
                                            .onFailure { vm.notice = it.message ?: "Не удалось запустить" }
                                        busy = null
                                        tick++
                                    }
                                }) { Text("Запустить", style = MaterialTheme.typography.labelSmall, color = AccentAmber) }
                                Spacer(Modifier.weight(1f))
                                IconButton(enabled = busy != a.id, onClick = {
                                    busy = a.id
                                    scope.launch {
                                        runCatching { withContext(Dispatchers.IO) { vm.api.deleteAutomation(a.id) } }
                                            .onSuccess { vm.notice = "Автоматизация удалена" }
                                            .onFailure { vm.notice = it.message ?: "Не удалось удалить" }
                                        busy = null
                                        tick++
                                    }
                                }) { Icon(Icons.Rounded.Delete, contentDescription = "Удалить", tint = AccentRed, modifier = Modifier.size(17.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Usage summary computed from the loaded sessions: cost, tokens, top models/projects. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sessions = vm.sessions
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SheetHeader(Icons.Rounded.PlayArrow, "Статистика", "ПО ЗАГРУЖЕННЫМ СЕССИЯМ (${sessions.size})", onClose = onDismiss)
            if (sessions.isEmpty()) {
                Text("Сессии ещё не загружены.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@ModalBottomSheet
            }
            val totalCost = sessions.sumOf { vm.sessionCost(it) }
            val inTok = sessions.sumOf { it.tokens.input }
            val outTok = sessions.sumOf { it.tokens.output }
            val reasoning = sessions.sumOf { it.tokens.reasoning }
            val cacheRead = sessions.sumOf { it.tokens.cacheRead }
            val active = sessions.count { vm.activeRootSessions.contains(it.id) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatTile("СТОИМОСТЬ", formatCost(totalCost), Modifier.weight(1f))
                StatTile("СЕССИЙ", sessions.size.toString(), Modifier.weight(1f))
                StatTile("РАБОТАЕТ", active.toString(), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatTile("ВХОД", formatTokens(inTok), Modifier.weight(1f))
                StatTile("ВЫХОД", formatTokens(outTok), Modifier.weight(1f))
                StatTile("МЫСЛЬ", formatTokens(reasoning), Modifier.weight(1f))
                StatTile("КЭШ", formatTokens(cacheRead), Modifier.weight(1f))
            }
            val byModel = sessions.groupBy { vm.modelName(it.model) }
                .map { (name, list) -> Triple(name, list.size, list.sumOf { vm.sessionCost(it) }) }
                .sortedByDescending { it.second }
                .take(8)
            MonoEyebrow("По моделям")
            byModel.forEach { (name, count, cost) ->
                BarRow(name, "$count сессий · ${formatCost(cost)}", count.toFloat() / sessions.size.coerceAtLeast(1))
            }
            val byProject = sessions.groupBy { vm.projectFor(it)?.name ?: "Без проекта" }
                .map { (name, list) -> Triple(name, list.size, list.sumOf { vm.sessionCost(it) }) }
                .sortedByDescending { it.second }
                .take(8)
            MonoEyebrow("По проектам")
            byProject.forEach { (name, count, cost) ->
                BarRow(name, "$count сессий · ${formatCost(cost)}", count.toFloat() / sessions.size.coerceAtLeast(1))
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun BarRow(label: String, value: String, fraction: Float) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(modifier = Modifier.fillMaxWidth().height(4.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(2.dp))) {
            Box(modifier = Modifier.fillMaxWidth(fraction.coerceIn(0.02f, 1f)).height(4.dp).background(AccentAmber, RoundedCornerShape(2.dp)))
        }
    }
}

/** "Терминал": run one non-interactive shell command on the computer and read its output. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommandsSheet(vm: AppViewModel, directory: String, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var command by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var shellId by remember { mutableStateOf<String?>(null) }
    var runJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun cancelRunning() {
        val id = shellId
        runJob?.cancel()
        runJob = null
        shellId = null
        running = false
        if (id != null) scope.launch { withContext(Dispatchers.IO) { vm.api.deleteShell(id) } }
        output = (if (output.isBlank()) "" else output + "\n") + "— Отменено —"
    }
    ModalBottomSheet(onDismissRequest = { if (running) cancelRunning(); onDismiss() }, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SheetHeader(Icons.Rounded.Terminal, "Терминал", "КОМАНДА НА ПК · " + compactPath(directory.ifBlank { "рабочая папка сервера" }, 44), tint = AccentBlue, onClose = onDismiss)
            OutlinedTextField(
                value = command,
                onValueChange = { command = it },
                singleLine = true,
                placeholder = { Text("git status", style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono)) },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                shape = RoundedCornerShape(6.dp),
                colors = fieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = {
                        if (running || command.isBlank()) return@Surface
                        running = true
                        output = ""
                        shellId = null
                        val dirQuoted = directory.replace("'", "''")
                        val cmd = if (directory.isNotBlank()) "Set-Location -LiteralPath '$dirQuoted'; $command" else command
                        runJob = scope.launch {
                            var id: String? = null
                            try {
                                id = withContext(Dispatchers.IO) { vm.api.createShell(cmd, timeoutMs = 60000) }
                                shellId = id
                                val deadline = System.currentTimeMillis() + 65000
                                var job = withContext(Dispatchers.IO) { vm.api.getShell(id) }
                                while (job.status == "running" && System.currentTimeMillis() < deadline) {
                                    kotlinx.coroutines.delay(60)
                                    job = withContext(Dispatchers.IO) { vm.api.getShell(id) }
                                }
                                if (job.status == "running") throw IllegalStateException("Команда не завершилась вовремя")
                                val sb = StringBuilder()
                                var cursor = 0L
                                var guard = 0
                                while (guard++ < 60) {
                                    val page = withContext(Dispatchers.IO) { vm.api.getShellOutput(id, cursor) }
                                    if (page.output.isNotEmpty()) sb.append(page.output)
                                    if (page.cursor <= cursor || page.cursor >= page.size) break
                                    cursor = page.cursor
                                }
                                output = sb.toString().ifBlank { "(пустой вывод)" }
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                output = e.message ?: "Ошибка выполнения"
                            } finally {
                                val doneId = id
                                shellId = null
                                running = false
                                runJob = null
                                if (doneId != null) {
                                    scope.launch { withContext(Dispatchers.IO) { vm.api.deleteShell(doneId) } }
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(6.dp),
                    color = if (running || command.isBlank()) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.primary,
                ) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (running) CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(if (running) "Выполняется…" else "Выполнить", style = MaterialTheme.typography.labelMedium, color = if (running) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (running) {
                    Surface(
                        onClick = { cancelRunning() },
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, AccentRed.copy(alpha = 0.5f)),
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = AccentRed, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Отменить", style = MaterialTheme.typography.labelMedium, color = AccentRed, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                TextButton(onClick = { output = "" }, enabled = output.isNotBlank() && !running) { Text("Очистить") }
            }
            if (output.isNotBlank()) {
                Text("ВЫВОД", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        output,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp).heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    )
                }
            }
        }
    }
}

/** "Изменения Git": current branch and uncommitted changes (status + diffs) of the project folder. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VcsSheet(vm: AppViewModel, directory: String, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var files by remember { mutableStateOf<List<pro.opencode.mobile.data.VcsStatusFile>?>(null) }
    var diffs by remember { mutableStateOf<List<FileDiff>>(emptyList()) }
    var branch by remember { mutableStateOf<pro.opencode.mobile.data.VcsBranchInfo?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val projectId = remember(directory, vm.projects) {
        val norm = directory.trimEnd('\\', '/')
        vm.projects.firstOrNull { it.canonical.trimEnd('\\', '/').equals(norm, ignoreCase = true) }?.id
    }
    var worktrees by remember { mutableStateOf<List<pro.opencode.mobile.data.WorktreeInfo>?>(null) }
    var wtError by remember { mutableStateOf<String?>(null) }
    var wtName by remember { mutableStateOf("") }
    var wtBranch by remember { mutableStateOf("") }
    var wtBusy by remember { mutableStateOf(false) }
    var wtTick by remember { mutableIntStateOf(0) }
    var wtRemove by remember { mutableStateOf<pro.opencode.mobile.data.WorktreeInfo?>(null) }
    LaunchedEffect(projectId, wtTick) {
        val pid = projectId
        if (pid == null) {
            worktrees = emptyList()
            return@LaunchedEffect
        }
        wtError = null
        runCatching { withContext(Dispatchers.IO) { vm.api.listWorktrees(pid) } }
            .onSuccess { worktrees = it }
            .onFailure {
                wtError = it.message ?: "Не удалось получить worktrees"
                worktrees = emptyList()
            }
    }
    LaunchedEffect(tick) {
        error = null
        runCatching {
            withContext(Dispatchers.IO) {
                val st = vm.api.vcsStatus(directory.ifBlank { null })
                val br = runCatching { vm.api.vcsBranch(directory.ifBlank { null }) }.getOrNull()
                val df = runCatching { vm.api.vcsDiff(directory.ifBlank { null }) }.getOrNull().orEmpty()
                Triple(st, br, df)
            }
        }.onSuccess { (st, br, df) ->
            files = st
            branch = br
            diffs = df
        }.onFailure {
            error = it.message ?: "Не удалось получить состояние Git"
            files = emptyList()
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val br = branch
            SheetHeader(
                Icons.Rounded.CallSplit,
                "Изменения Git",
                "ВЕТКА " + (br?.current?.ifBlank { br.default } ?: "—") + " · " + compactPath(directory.ifBlank { "корень" }, 40),
                tint = AccentAmber,
                onClose = onDismiss,
            )
            val list = files
            when {
                list == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AccentAmber)
                    Spacer(Modifier.width(8.dp))
                    Text("Загружаем…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                error != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed, modifier = Modifier.weight(1f))
                    TextButton(onClick = { tick++ }) { Text("Повторить") }
                }
                list.isEmpty() -> Text("Незакоммиченных изменений нет.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> {
                    Text(
                        "Файлов: ${list.size} · +${list.sumOf { it.additions }} −${list.sumOf { it.deletions }}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    list.forEach { f ->
                        val open = expanded == f.file
                        val accent = when (f.status) {
                            "added" -> AccentGreen
                            "deleted" -> AccentRed
                            else -> AccentAmber
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, if (open) accent.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { expanded = if (open) null else f.file }.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(f.status.uppercase(), style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.width(8.dp))
                                    Text(f.file, style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text("+${f.additions} −${f.deletions}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (open) {
                                    val d = diffs.firstOrNull { it.file == f.file }
                                    if (d != null) {
                                        Box(modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) { DiffBlock(d) }
                                    } else {
                                        Text("Изменения не загружены", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 10.dp, bottom = 8.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            TextButton(onClick = { tick++ }) { Text("Обновить") }
            val pid = projectId
            if (pid != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val wts = worktrees
                MonoEyebrow("Worktrees · ${wts?.size ?: "…"}")
                if (wts == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = AccentAmber)
                        Spacer(Modifier.width(8.dp))
                        Text("Загружаем worktrees…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    if (wts.isEmpty()) {
                        Text("Worktree пока нет.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    wts.forEach { w ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(w.directory, style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (w.strategy.isNotBlank()) {
                                        Text(w.strategy, style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                IconButton(onClick = { wtRemove = w }, enabled = !wtBusy) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Удалить worktree", tint = AccentRed, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = wtName,
                        onValueChange = { wtName = it },
                        singleLine = true,
                        placeholder = { Text("имя", style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono)) },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                        shape = RoundedCornerShape(6.dp),
                        colors = fieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = wtBranch,
                        onValueChange = { wtBranch = it },
                        singleLine = true,
                        placeholder = { Text("ветка", style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono)) },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                        shape = RoundedCornerShape(6.dp),
                        colors = fieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = {
                            if (wtBusy) return@Surface
                            wtBusy = true
                            wtError = null
                            scope.launch {
                                runCatching { withContext(Dispatchers.IO) { vm.api.createWorktree(pid, wtName, wtBranch) } }
                                    .onSuccess { dir ->
                                        vm.notice = if (dir != null) "Worktree создан: $dir" else "Worktree создан"
                                        wtName = ""
                                        wtBranch = ""
                                        wtTick++
                                    }
                                    .onFailure { wtError = it.message ?: "Не удалось создать worktree" }
                                wtBusy = false
                            }
                        },
                        shape = RoundedCornerShape(6.dp),
                        color = if (wtBusy) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.primary,
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (wtBusy) CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            else Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (wtBusy) "Создаём…" else "Создать worktree", style = MaterialTheme.typography.labelMedium, color = if (wtBusy) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    TextButton(onClick = { wtTick++ }, enabled = !wtBusy) { Text("Обновить", style = MaterialTheme.typography.labelSmall) }
                }
                if (wtError != null) {
                    Text(wtError ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed)
                }
                wtRemove?.let { w ->
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { if (!wtBusy) wtRemove = null },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        title = { Text("Удалить worktree?") },
                        text = { Text("Каталог «${w.directory}» будет удалён вместе с незакоммиченными изменениями (force).") },
                        confirmButton = {
                            TextButton(enabled = !wtBusy, onClick = {
                                wtBusy = true
                                scope.launch {
                                    runCatching { withContext(Dispatchers.IO) { vm.api.removeWorktree(pid, w.directory, force = true) } }
                                        .onSuccess { vm.notice = "Worktree удалён"; wtTick++ }
                                        .onFailure { wtError = it.message ?: "Не удалось удалить worktree" }
                                    wtBusy = false
                                    wtRemove = null
                                }
                            }) { Text("Удалить", color = AccentRed) }
                        },
                        dismissButton = { TextButton(onClick = { wtRemove = null }, enabled = !wtBusy) { Text("Отмена") } },
                    )
                }
            }
        }
    }
}

/** "Провайдеры и интеграции": provider activations and integration connection status. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProvidersSheet(vm: AppViewModel, directory: String, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var providers by remember { mutableStateOf<List<pro.opencode.mobile.data.ProviderInfo>?>(null) }
    var integrations by remember { mutableStateOf<List<pro.opencode.mobile.data.IntegrationInfo>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var showAll by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) {
        error = null
        runCatching {
            withContext(Dispatchers.IO) {
                val dir = directory.ifBlank { null }
                vm.api.listProviders(dir) to vm.api.listIntegrations(dir)
            }
        }.onSuccess { (p, i) ->
            providers = p
            integrations = i
        }.onFailure {
            error = it.message ?: "Не удалось загрузить провайдеров"
            providers = emptyList()
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SheetHeader(Icons.Rounded.Extension, "Провайдеры и интеграции", "ПОДКЛЮЧЕНИЯ, КЛЮЧИ И ПРОВАЙДЕРЫ МОДЕЛЕЙ", tint = AccentAmber, onClose = onDismiss)
            val plist = providers
            when {
                plist == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AccentAmber)
                    Spacer(Modifier.width(8.dp))
                    Text("Загружаем…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                error != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed, modifier = Modifier.weight(1f))
                    TextButton(onClick = { tick++ }) { Text("Повторить") }
                }
                else -> {
                    MonoEyebrow("Провайдеры · ${plist.size}")
                    plist.forEach { p ->
                        val accent = when (p.activation) {
                            "enabled" -> AccentGreen
                            "disabled" -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> AccentAmber
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Dot(color = accent, size = 7.dp)
                                Spacer(Modifier.width(9.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(p.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${p.id} · ${p.activation}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    val connected = integrations.count { it.connected }
                    val needs = integrations.count { it.needsAuth }
                    val q = query.trim()
                    MonoEyebrow("Интеграции · подключено $connected из ${integrations.size}")
                    SearchField(value = query, onValueChange = { query = it }, placeholder = "Поиск интеграции")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { showAll = !showAll }) {
                            Text(if (showAll) "Только подключённые" else "Показать все (${integrations.size})", style = MaterialTheme.typography.labelSmall)
                        }
                        if (needs > 0) {
                            Text("Требуют входа: $needs", style = MaterialTheme.typography.labelSmall, color = AccentAmber)
                        }
                    }
                    val visible = integrations.filter { it ->
                        val matches = q.isEmpty() || it.name.contains(q, true) || it.id.contains(q, true)
                        val base = q.isNotEmpty() || showAll || it.connected || it.needsAuth
                        matches && base
                    }
                    if (visible.isEmpty()) {
                        Text(
                            if (q.isEmpty() && !showAll) "Нет подключённых интеграций и требующих входа." else "Ничего не найдено.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    visible.take(200).forEach { it ->
                        val accent = when {
                            it.connected -> AccentGreen
                            it.needsAuth -> AccentAmber
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val statusText = when {
                            it.connected -> "ПОДКЛЮЧЕНО · соединений ${it.connectionCount}"
                            it.needsAuth -> "ТРЕБУЕТСЯ ВХОД" + (it.statusMessage?.let { m -> " · $m" } ?: "")
                            else -> "НЕ ПОДКЛЮЧЕНО"
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, if (it.connected || it.needsAuth) accent.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(it.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(it.id, style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                                Text(
                                    statusText + if (it.methods.isNotEmpty()) " · ${it.methods.joinToString("/")}" else "",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                                    color = accent,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    TextButton(onClick = { tick++ }) { Text("Обновить") }
                }
            }
        }
    }
}

/** "Blob-файлы": media stored on the server (GET /api/experimental/blob) with inline preview and share. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlobsSheet(vm: AppViewModel, sessionId: String?, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var blobs by remember { mutableStateOf<List<pro.opencode.mobile.data.BlobInfo>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var openId by remember { mutableStateOf<String?>(null) }
    var content by remember { mutableStateOf<ByteArray?>(null) }
    var loadingContent by remember { mutableStateOf(false) }
    LaunchedEffect(tick) {
        error = null
        runCatching { withContext(Dispatchers.IO) { vm.api.listBlobs(if (sessionId.isNullOrBlank()) null else sessionId) } }
            .onSuccess { blobs = it }
            .onFailure {
                error = it.message ?: "Не удалось загрузить blob-файлы"
                blobs = emptyList()
            }
    }
    LaunchedEffect(openId) {
        val id = openId
        content = null
        if (id != null) {
            loadingContent = true
            content = withContext(Dispatchers.IO) { runCatching { vm.api.fetchBlobContent(id) }.getOrNull() }
            loadingContent = false
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SheetHeader(Icons.Rounded.Description, "Blob-файлы", "МЕДИА И ФАЙЛЫ СЕССИИ НА СЕРВЕРЕ", tint = AccentBlue, onClose = onDismiss)
            val list = blobs
            when {
                list == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AccentAmber)
                    Spacer(Modifier.width(8.dp))
                    Text("Загружаем…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                error != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed, modifier = Modifier.weight(1f))
                    TextButton(onClick = { tick++ }) { Text("Повторить") }
                }
                list.isEmpty() -> Text("Blob-файлов нет.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> list.forEach { b ->
                    val open = openId == b.id
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, if (open) AccentAmber.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { openId = if (open) null else b.id }.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(b.type.uppercase(), style = MaterialTheme.typography.labelSmall, color = AccentBlue, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(b.name ?: b.id, style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${b.mime} · ${formatBytes(b.bytes)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                                if (open) Icon(Icons.Rounded.ExpandMore, contentDescription = "Свернуть", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                            if (open) {
                                val bytes = content
                                if (loadingContent) {
                                    Row(modifier = Modifier.padding(start = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = AccentAmber)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Загружаем…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                } else if (bytes == null) {
                                    Text("Не удалось загрузить файл", style = MaterialTheme.typography.labelSmall, color = AccentRed, modifier = Modifier.padding(start = 10.dp, bottom = 8.dp))
                                } else {
                                    val bitmap = remember(bytes) {
                                        if (b.type == "image") runCatching { android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull() else null
                                    }
                                    Column(modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (bitmap != null) {
                                            Image(
                                                bitmap = bitmap.asImageBitmap(),
                                                contentDescription = b.name ?: "Изображение",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp).clip(RoundedCornerShape(6.dp)),
                                            )
                                        } else if (b.mime.startsWith("text/") || b.mime.contains("json")) {
                                            Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                                                Text(
                                                    String(bytes, Charsets.UTF_8).take(4000),
                                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(8.dp).heightIn(max = 260.dp).verticalScroll(rememberScrollState()),
                                                )
                                            }
                                        } else {
                                            Text("${b.type} · предпросмотр недоступен, можно отправить файл", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(onClick = {
                                                scope.launch {
                                                    val shareDir = java.io.File(context.cacheDir, "shared").apply { mkdirs() }
                                                  val f = java.io.File(shareDir, (b.name ?: ("blob_" + b.id.take(8))).replace(Regex("[^A-Za-z0-9._-]"), "_"))
                                                    withContext(Dispatchers.IO) { runCatching { f.writeBytes(bytes) } }
                                                    pro.opencode.mobile.util.shareCachedFile(context, f, b.mime, b.name ?: "Файл")
                                                }
                                            }) { Text("Поделиться", style = MaterialTheme.typography.labelSmall) }
                                            if (bitmap != null) {
                                                var fullScreen by remember(b.id) { mutableStateOf(false) }
                                                TextButton(onClick = { fullScreen = true }) { Text("Во весь экран", style = MaterialTheme.typography.labelSmall) }
                                                if (fullScreen) ImageViewerDialog(bmp = bitmap, title = b.name ?: "Изображение", onDismiss = { fullScreen = false })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            TextButton(onClick = { tick++ }) { Text("Обновить") }
        }
    }
}

/** "Артефакты": published artifacts for the project (needs experimental.artifacts on the server). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtifactsSheet(vm: AppViewModel, directory: String, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = androidx.compose.ui.platform.LocalContext.current
    var items by remember { mutableStateOf<List<pro.opencode.mobile.data.ArtifactInfo>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) {
        error = null
        runCatching { withContext(Dispatchers.IO) { vm.api.listArtifacts(directory.ifBlank { null }) } }
            .onSuccess { items = it }
            .onFailure { e ->
                val raw = e.message ?: ""
                error = if (raw.contains("Forbidden", true) || raw.contains("403")) {
                    "Артефакты не включены на сервере: нужен experimental.artifacts в конфиге проекта."
                } else raw.ifBlank { "Не удалось загрузить артефакты" }
                items = emptyList()
            }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SheetHeader(Icons.Rounded.Description, "Артефакты", "ОПУБЛИКОВАННЫЕ РЕЗУЛЬТАТЫ ПРОЕКТА", tint = AccentViolet, onClose = onDismiss)
            val list = items
            when {
                list == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AccentAmber)
                    Spacer(Modifier.width(8.dp))
                    Text("Загружаем…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                error != null -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = AccentAmber)
                    TextButton(onClick = { tick++ }) { Text("Повторить") }
                }
                list.isEmpty() -> Text("Опубликованных артефактов нет.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> {
                    Text(
                        "Артефактов: ${list.size}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    list.forEach { a ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(a.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    a.provider + (if (a.entry.isNotBlank()) " · " + a.entry else "") + (if (a.visibility.isNotBlank()) " · " + a.visibility else ""),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (a.url.isNotBlank()) {
                                    Text(
                                        a.url,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                                        color = AccentBlue,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(onClick = { copyText(context, a.url, "Ссылка скопирована") }) { Text("Скопировать", style = MaterialTheme.typography.labelSmall) }
                                        if (a.url.startsWith("http")) {
                                            TextButton(onClick = {
                                                vm.browserUrl = a.url
                                                onDismiss()
                                            }) { Text("Открыть", style = MaterialTheme.typography.labelSmall, color = AccentAmber) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            TextButton(onClick = { tick++ }) { Text("Обновить") }
        }
    }
}
