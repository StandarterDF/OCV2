@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package pro.opencode.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import pro.opencode.mobile.AppViewModel
import pro.opencode.mobile.data.McpServer

private fun mcpStatusColor(status: String): Color = when (status) {
    "connected" -> AccentGreen
    "failed" -> AccentRed
    "needs_auth" -> AccentAmber
    "pending" -> AccentBlue
    else -> Color(0xFF8B95A7)
}

private fun mcpStatusText(status: String): String = when (status) {
    "connected" -> "подключён"
    "failed" -> "ошибка"
    "needs_auth" -> "нужна авторизация"
    "pending" -> "подключение…"
    else -> "отключён"
}

@Composable
fun McpScreen(vm: AppViewModel) {
    var showDirPicker by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var removeTarget by remember { mutableStateOf<McpServer?>(null) }

    LaunchedEffect(Unit) {
        if (vm.mcpDir.isBlank()) vm.openMcp() else vm.refreshMcp()
    }

    val connected = vm.mcpServers.count { it.status == "connected" }
    val failed = vm.mcpServers.count { it.status == "failed" || it.status == "needs_auth" }
    val disabled = vm.mcpServers.count { it.status == "disabled" }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item(key = "hdr") {
            Column {
                ScreenTitle(
                    title = "MCP-серверы",
                    subtitle = "подключение и отключение без перезапуска",
                    actions = {
                        if (vm.mcpLoading) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                        IconButton(onClick = { vm.refreshMcp() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Обновить", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                )
                // Location selector: MCP config is per-folder
                Surface(
                    onClick = { showDirPicker = true },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(11.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ПАПКА ПРОЕКТА", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = vm.mcpDir.ifBlank { "по умолчанию (папка сервера)" },
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Сменить папку", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ВКЛЮЧЕНО $connected  /  ВЫКЛЮЧЕНО $disabled" + if (failed > 0) "  /  ПРОБЛЕМЫ $failed" else "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Surface(
                        onClick = { showAdd = true },
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ДОБАВИТЬ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        if (vm.mcpError != null) {
            item(key = "error") {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AccentRed.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, AccentRed.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Row(modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AccentRed, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(vm.mcpError ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed, modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = { vm.refreshMcp() }) { Text("Повторить") }
                    }
                }
            }
        }

        if (vm.mcpServers.isEmpty() && vm.mcpLoading) {
            item(key = "loading") {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(10.dp))
                    Text("Загружаем MCP-серверы…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else if (vm.mcpServers.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = Icons.Rounded.Extension,
                    title = "MCP-серверы не настроены",
                    text = "Для этой папки нет MCP-серверов. Добавьте удалённый сервер по URL или локальный по команде — он появится в списке, и его можно будет включать одним касанием.",
                    actionLabel = "Добавить сервер",
                    onAction = { showAdd = true },
                )
            }
        }

        val sorted = vm.mcpServers.sortedBy {
            when (it.status) {
                "connected" -> 0
                "pending" -> 1
                "failed" -> 2
                "needs_auth" -> 3
                else -> 4
            }
        }
        items(sorted, key = { it.name }) { server ->
            McpCard(
                server = server,
                busy = vm.mcpBusy.contains(server.name),
                onToggle = { enable -> vm.toggleMcp(server, enable) },
                onRemove = { removeTarget = server },
            )
        }

        item(key = "footer") {
            Text(
                text = "Переключатель подключает или отключает сервер в текущем запуске OpenCode — перезапуск не нужен. Изменения не записываются в opencode.json: чтобы закрепить настройку, отредактируйте конфигурацию на компьютере. Удаление из списка убирает сервер из конфигурации.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            )
        }
    }

    if (showDirPicker) {
        DirectoryPickerSheet(
            title = "Папка для MCP",
            subtitle = "Список серверов и их состояние зависят от папки проекта",
            vm = vm,
            currentDir = vm.mcpDir,
            onPick = { vm.changeMcpDir(it) },
            onDismiss = { showDirPicker = false },
        )
    }
    if (showAdd) {
        AddMcpSheet(vm, onDismiss = { showAdd = false })
    }
    removeTarget?.let { server ->
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Удалить MCP-сервер?") },
            text = { Text("«${server.name}» будет удалён из конфигурации OpenCode для папки ${compactPath(vm.mcpDir.ifBlank { "по умолчанию" }, 40)}.") },
            confirmButton = { TextButton(onClick = { vm.removeMcpServer(server); removeTarget = null }) { Text("Удалить", color = AccentRed) } },
            dismissButton = { TextButton(onClick = { removeTarget = null }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun McpCard(server: McpServer, busy: Boolean, onToggle: (Boolean) -> Unit, onRemove: () -> Unit) {
    val color = mcpStatusColor(server.status)
    val connected = server.status == "connected"
    var menu by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (connected || server.status == "failed") color.copy(alpha = 0.3f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Row(modifier = Modifier.padding(start = 12.dp, end = 2.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            InitialBadge(server.title ?: server.name, seed = server.name, size = 40.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = server.title ?: server.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (server.title != null && server.title != server.name) {
                        Spacer(Modifier.width(6.dp))
                        Text(server.name, style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(color = color, size = 6.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(mcpStatusText(server.status).uppercase(), style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.Bold)
                }
                if (!server.error.isNullOrBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(server.error ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (busy) {
                Box(modifier = Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = color)
                }
            } else {
                Switch(
                    checked = connected,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        uncheckedBorderColor = MaterialTheme.colorScheme.outline,
                    ),
                )
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Действия", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (server.status == "needs_auth") {
                        DropdownMenuItem(
                            text = { Text("Нужна авторизация на компьютере") },
                            leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                            onClick = { menu = false },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Удалить из конфигурации", color = AccentRed) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = AccentRed) },
                        onClick = { menu = false; onRemove() },
                    )
                }
            }
        }
    }
}

@Composable
private fun AddMcpSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var type by remember { mutableStateOf("remote") }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var command by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Extension, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Новый MCP-сервер", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text("БУДЕТ ДОБАВЛЕН В КОНФИГУРАЦИЮ И ПОДКЛЮЧЁН СРАЗУ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            SegmentedControl(
                options = listOf("remote" to "Удалённый (URL)", "local" to "Локальный (команда)"),
                selected = type,
                onSelect = { type = it; error = null },
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = null },
                label = { Text("Имя сервера") },
                placeholder = { Text("например, playwright") },
                singleLine = true,
                shape = RoundedCornerShape(6.dp),
                colors = fieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            if (type == "remote") {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; error = null },
                    label = { Text("URL сервера") },
                    placeholder = { Text("https://example.com/mcp") },
                    singleLine = true,
                    shape = RoundedCornerShape(6.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                OutlinedTextField(
                    value = command,
                    onValueChange = { command = it; error = null },
                    label = { Text("Команда запуска") },
                    placeholder = { Text("npx -y @modelcontextprotocol/server-filesystem C:\\Projects") },
                    shape = RoundedCornerShape(6.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (error != null) {
                Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed)
            }
            Button(
                onClick = {
                    val n = name.trim()
                    if (n.isBlank() || n.contains('/') || n.contains(' ')) {
                        error = "Имя не должно быть пустым и не может содержать пробелы или слэши"
                        return@Button
                    }
                    val config = if (type == "remote") {
                        val u = url.trim()
                        if (!u.startsWith("http://") && !u.startsWith("https://")) {
                            error = "URL должен начинаться с http:// или https://"
                            return@Button
                        }
                        JSONObject().put("type", "remote").put("url", u)
                    } else {
                        val parts = splitCommand(command.trim())
                        if (parts.isEmpty()) {
                            error = "Укажите команду запуска"
                            return@Button
                        }
                        JSONObject().put("type", "local").put("command", JSONArray(parts))
                    }
                    vm.addMcpServer(n, config)
                    onDismiss()
                },
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Добавить и подключить", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun splitCommand(command: String): List<String> {
    if (command.isBlank()) return emptyList()
    val result = ArrayList<String>()
    val cur = StringBuilder()
    var quote: Char? = null
    for (c in command) {
        when {
            quote != null -> if (c == quote) quote = null else cur.append(c)
            c == '"' || c == '\'' -> quote = c
            c.isWhitespace() -> if (cur.isNotEmpty()) { result.add(cur.toString()); cur.clear() }
            else -> cur.append(c)
        }
    }
    if (cur.isNotEmpty()) result.add(cur.toString())
    return result
}
