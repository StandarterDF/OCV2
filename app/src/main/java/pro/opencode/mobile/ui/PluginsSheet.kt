package pro.opencode.mobile.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import org.json.JSONObject
import pro.opencode.mobile.AppViewModel
import pro.opencode.mobile.data.AppPlugin
import pro.opencode.mobile.data.ContentPart
import pro.opencode.mobile.data.PluginEngine
/**
 * Phone-only display plugins: installed globally in the app (filesDir/plugins) and enabled for
 * one specific project (key = project id). Ships empty by default; includes a JSON editor
 * and a "Проверить" preview that renders the plugin against its `sample` tool call.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PluginsSheet(vm: AppViewModel, projectKey: String, projectLabel: String, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var addOpen by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<AppPlugin?>(null) }
    var previewPlugin by remember { mutableStateOf<AppPlugin?>(null) }
    var detailPair by remember { mutableStateOf<Pair<AppPlugin, ContentPart.Tool>?>(null) }
    var deleteTarget by remember { mutableStateOf<AppPlugin?>(null) }
    val installed = vm.installedPlugins
    var enabledIds by remember(projectKey, installed) { mutableStateOf(vm.enabledPluginsFor(projectKey)) }
    val context = LocalContext.current

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Extension, contentDescription = null, tint = AccentViolet, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Плагины проекта", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text("УСТАНАВЛИВАЮТСЯ В ПРИЛОЖЕНИИ · ВКЛЮЧАЮТСЯ ДЛЯ ПРОЕКТА", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ПРОЕКТ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = projectLabel,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (installed.isEmpty()) {
                Text(
                    text = "В приложении пока нет плагинов. Вставьте JSON своего плагина — готовые файлы для MCP лежат в папке plugins репозитория.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = "Включено для проекта: ${installed.count { it.id in enabledIds }} из ${installed.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                installed.forEach { p ->
                    PluginRow(
                        plugin = p,
                        enabled = p.id in enabledIds,
                        onToggle = { on ->
                            enabledIds = if (on) enabledIds + p.id else enabledIds - p.id
                            vm.setPluginEnabledFor(projectKey, p.id, on)
                        },
                        onPreview = { previewPlugin = p },
                        onEdit = { editTarget = p },
                        onCopy = {
                            val raw = vm.pluginStore.raw(p.id)
                            if (raw != null) copyText(context, raw, "JSON плагина скопирован")
                        },
                        onDelete = { deleteTarget = p },
                    )
                }
            }

            Surface(
                onClick = { addOpen = true },
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(modifier = Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Добавить плагин (JSON)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold)
                }
            }

            Text(
                text = "Плагин устанавливается в приложение один раз и доступен во всех проектах; переключатель включает его только для этого проекта (для всех его сессий). Формат — docs/PLUGINS.md.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (addOpen) {
        AddPluginDialog(
            vm = vm,
            projectKey = projectKey,
            onDismiss = { addOpen = false },
            onInstalled = { id ->
                enabledIds = vm.enabledPluginsFor(projectKey)
                vm.notice = if (id.isBlank()) "Плагин установлен и включён для проекта" else "Плагин «$id» установлен и включён для проекта"
            },
        )
    }
    editTarget?.let { p ->
        val raw = remember(p.id) { vm.pluginStore.raw(p.id).orEmpty() }
        AddPluginDialog(
            vm = vm,
            projectKey = projectKey,
            initialJson = raw,
            editing = true,
            onDismiss = { editTarget = null },
            onInstalled = { id ->
                enabledIds = vm.enabledPluginsFor(projectKey)
                vm.notice = "Плагин «$id» сохранён"
            },
        )
    }
    previewPlugin?.let { p ->
        PluginPreviewDialog(
            plugin = p,
            onDismiss = { previewPlugin = null },
            onOpenDetail = { tool ->
                previewPlugin = null
                detailPair = p to tool
            },
        )
    }
    detailPair?.let { (p, tool) ->
        CompositionLocalProvider(LocalPlugins provides listOf(p)) {
            ToolDetailSheet(tool = tool, onDismiss = { detailPair = null })
        }
    }
    deleteTarget?.let { p ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Удалить плагин?") },
            text = { Text("«${p.name}» (${p.id}) будет удалён из приложения и отключён во всех проектах.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.removePlugin(p.id)
                    enabledIds = vm.enabledPluginsFor(projectKey)
                    deleteTarget = null
                }) { Text("Удалить", color = AccentRed) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun PluginRow(
    plugin: AppPlugin,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onPreview: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
) {
    val accent = pluginAccent(plugin.accent)
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (enabled) accent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(pluginIcon(plugin.icon), contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = plugin.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "id: ${plugin.id}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (plugin.description.isNotBlank()) {
                        Text(
                            text = plugin.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val match = buildString {
                        if (plugin.tools.isNotEmpty()) append(plugin.tools.joinToString(", "))
                        if (plugin.server.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append("server: ${plugin.server}")
                        }
                    }
                    if (match.isNotBlank()) {
                        Text(
                            text = match,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        uncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                )
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Удалить плагин", tint = AccentRed.copy(alpha = 0.85f), modifier = Modifier.size(17.dp))
                }
            }
            Row(
                modifier = Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (plugin.sample != null) {
                    SmallChip("Проверить", Icons.Rounded.Visibility, accent, onPreview)
                }
                SmallChip("Изменить", Icons.Rounded.Edit, MaterialTheme.colorScheme.onSurfaceVariant, onEdit)
                SmallChip("Копировать", Icons.Rounded.ContentCopy, MaterialTheme.colorScheme.onSurfaceVariant, onCopy)
            }
        }
    }
}

@Composable
private fun SmallChip(label: String, icon: ImageVector, accent: Color, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(4.dp),
        color = accent.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    ) {
        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun AddPluginDialog(
    vm: AppViewModel,
    projectKey: String,
    initialJson: String = "",
    editing: Boolean = false,
    onDismiss: () -> Unit,
    onInstalled: (String) -> Unit,
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(initialJson) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(if (editing) "Изменить плагин" else "Новый плагин") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (editing) "Поправьте JSON и сохраните. Изменения применятся сразу; плагин останется включённым там, где был включён."
                    else "Вставьте JSON плагина. Он установится в приложение (глобально) и сразу включится для этого проекта.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; error = null },
                    placeholder = {
                        Text(
                            "{\"id\": \"my-mcp\", \"name\": \"My MCP\", \"tools\": [\"my_*\"], \"title\": \"{input.action|вызов}\"}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        )
                    },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                    shape = RoundedCornerShape(6.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp, max = 230.dp),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(onClick = {
                        val clip = runCatching {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                        }.getOrNull()
                        if (!clip.isNullOrBlank()) { text = clip; error = null } else error = "Буфер обмена пуст"
                    }) { Text("Вставить из буфера", style = MaterialTheme.typography.labelSmall) }
                }
                if (error != null) {
                    Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val err = vm.installPluginFor(projectKey, text)
                    if (err == null) {
                        val id = runCatching { JSONObject(text).optString("id") }.getOrDefault("")
                        onInstalled(id)
                        onDismiss()
                    } else {
                        error = err
                    }
                },
                enabled = text.isNotBlank(),
            ) { Text(if (editing) "Сохранить" else "Установить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

/**
 * Preview of how the plugin renders a tool call, built from the plugin's `sample` block.
 * Shows the real chat card (collapsible) and can open the real "Подробнее" sheet.
 */
@Composable
internal fun PluginPreviewDialog(
    plugin: AppPlugin,
    onDismiss: () -> Unit,
    onOpenDetail: (ContentPart.Tool) -> Unit,
) {
    val tool = remember(plugin) { PluginEngine.sampleTool(plugin) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Проверка · ${plugin.id}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (tool == null) {
                    Text(
                        text = "У плагина нет блока \"sample\" — добавьте пример вызова в JSON, чтобы проверить отображение без реального MCP.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "Так вызов ${tool.name} выглядит в чате. Нажмите на карточку, чтобы свернуть или раскрыть:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    CompositionLocalProvider(LocalPlugins provides listOf(plugin)) {
                        PluginToolCard(
                            tool = tool,
                            plugin = plugin,
                            defaultExpanded = true,
                            onOpenDetail = onOpenDetail,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SmallChip("Лист «Подробнее»", Icons.Rounded.OpenInFull, pluginAccent(plugin.accent)) { onOpenDetail(tool) }
                        Spacer(Modifier.width(8.dp))
                        Text("с сырым входом и результатом", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
