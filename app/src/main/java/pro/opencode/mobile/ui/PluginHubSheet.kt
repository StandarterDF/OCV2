package pro.opencode.mobile.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pro.opencode.mobile.AppViewModel
import pro.opencode.mobile.data.AppPlugin
import pro.opencode.mobile.data.CatalogPlugin
import pro.opencode.mobile.data.ContentPart
import pro.opencode.mobile.data.OFFICIAL_SOURCE_URL
import pro.opencode.mobile.data.PluginSource
import pro.opencode.mobile.data.filterCatalogPlugins
import org.json.JSONObject

/**
 * Full plugin manager: pull catalogs from any number of repositories/URLs, search across them,
 * assign display names, install/update and manage installed plugins. Opened from Settings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginHubSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var sourceFilter by remember { mutableStateOf<String?>(null) }
    var addOpen by remember { mutableStateOf(false) }
    var customOpen by remember { mutableStateOf(false) }
    var editSource by remember { mutableStateOf<PluginSource?>(null) }
    var deleteSource by remember { mutableStateOf<PluginSource?>(null) }
    var aliasTarget by remember { mutableStateOf<AppPlugin?>(null) }
    var deletePluginTarget by remember { mutableStateOf<AppPlugin?>(null) }
    var previewPlugin by remember { mutableStateOf<AppPlugin?>(null) }
    var detailPair by remember { mutableStateOf<Pair<AppPlugin, ContentPart.Tool>?>(null) }

    LaunchedEffect(Unit) {
        if (vm.catalogPlugins.isEmpty() && !vm.catalogLoading && vm.catalogErrors.isEmpty()) {
            vm.refreshPluginCatalog()
        }
    }
    LaunchedEffect(vm.pluginSources) {
        if (sourceFilter != null && vm.pluginSources.none { it.id == sourceFilter }) sourceFilter = null
    }

    val sources = vm.pluginSources
    val aliases = vm.pluginAliases
    val installed = vm.installedPlugins
    val installedById = remember(installed) { installed.associateBy { it.id } }
    val filtered = remember(vm.catalogPlugins, query, sourceFilter, aliases) {
        filterCatalogPlugins(vm.catalogPlugins, query, sourceFilter, aliases)
    }
    // Deep JSON comparison + plugin file reads are expensive; compute once, not per card/recompose.
    val needsUpdateById = remember(vm.catalogPlugins, installed, aliases) {
        vm.catalogPlugins.associate {
            val id = it.plugin.id
            id to (installedById[id] != null && vm.catalogNeedsUpdate(it))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Extension, contentDescription = null, tint = AccentViolet, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Плагины", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "КАТАЛОГ ИЗ РЕПОЗИТОРИЕВ · ПОИСК · УСТАНОВКА",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Sources
            Row(verticalAlignment = Alignment.CenterVertically) {
                MonoEyebrow("ИСТОЧНИКИ · ${sources.size}", modifier = Modifier.weight(1f))
                TextButton(onClick = { addOpen = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Добавить", maxLines = 1)
                }
            }
            if (sources.isEmpty()) {
                Text(
                    "Источников пока нет. Добавьте ссылку на GitHub-репозиторий с папкой plugins или прямой JSON-файл.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            sources.forEach { s ->
                SourceCard(
                    source = s,
                    count = vm.catalogPlugins.count { it.sourceId == s.id },
                    loading = vm.catalogLoading,
                    error = vm.catalogErrors[s.id],
                    onEdit = { editSource = s },
                    onDelete = { deleteSource = s },
                )
            }
            if (sources.none { it.url.trimEnd('/').equals(OFFICIAL_SOURCE_URL, ignoreCase = true) }) {
                TextButton(onClick = { val err = vm.addPluginSource(OFFICIAL_SOURCE_URL, "OC V2"); if (err != null) vm.notice = err }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Вернуть источник OC V2", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }

            // Custom plugin JSON from a file or clipboard (not tied to a repository).
            Surface(
                onClick = { customOpen = true },
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Загрузить свой JSON-плагин",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // Search + source filter + refresh
            SearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Поиск: имя, описание, id, сервер, инструмент…",
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip("Все", selected = sourceFilter == null, accent = MaterialTheme.colorScheme.primary) { sourceFilter = null }
                sources.forEach { s ->
                    FilterChip(
                        label = s.name,
                        selected = sourceFilter == s.id,
                        accent = MaterialTheme.colorScheme.primary,
                    ) { sourceFilter = if (sourceFilter == s.id) null else s.id }
                }
                Surface(
                    onClick = { if (!vm.catalogLoading) vm.refreshPluginCatalog() },
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (vm.catalogLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                        }
                        Spacer(Modifier.width(5.dp))
                        Text(
                            if (vm.catalogLoading) "Загрузка…" else "Обновить каталог",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            // Catalog
            MonoEyebrow("КАТАЛОГ · ${filtered.size}")
            when {
                vm.catalogLoading && vm.catalogPlugins.isEmpty() -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 1.8.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Загружаем плагины из источников…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                filtered.isEmpty() -> {
                    Text(
                        if (vm.catalogPlugins.isEmpty()) "В каталоге пока нет плагинов. Добавьте источник или нажмите «Обновить каталог»."
                        else "Ничего не найдено по запросу «${query.trim()}».",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> {
                    filtered.forEach { item ->
                        val alias = aliases[item.plugin.id]
                        CatalogCard(
                            item = item,
                            displayName = alias ?: item.plugin.name,
                            sourceName = sources.firstOrNull { it.id == item.sourceId }?.name ?: item.sourceName,
                            installed = installedById[item.plugin.id],
                            needsUpdate = needsUpdateById[item.plugin.id] == true,
                            onInstall = {
                                val err = vm.installCatalogPlugin(item)
                                vm.notice = if (err == null) {
                                    val name = alias ?: item.plugin.name
                                    if (installedById[item.plugin.id] != null) "Плагин «$name» обновлён" else "Плагин «$name» установлен"
                                } else err
                            },
                            onPreview = { previewPlugin = item.plugin },
                            onAlias = { aliasTarget = item.plugin },
                        )
                    }
                }
            }

            // Installed
            Row(verticalAlignment = Alignment.CenterVertically) {
                MonoEyebrow("УСТАНОВЛЕННЫЕ · ${installed.size}", modifier = Modifier.weight(1f))
            }
            if (installed.isEmpty()) {
                Text(
                    "В приложении пока нет установленных плагинов.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                installed.forEach { p ->
                    InstalledRow(
                        plugin = p,
                        displayName = aliases[p.id] ?: p.name,
                        onPreview = { previewPlugin = p },
                        onAlias = { aliasTarget = p },
                        onDelete = { deletePluginTarget = p },
                    )
                }
            }
            Text(
                "Плагин устанавливается в приложение один раз и доступен во всех проектах. Включается для конкретного проекта: «Проекты» → значок пазла у проекта. Формат — docs/PLUGINS.md.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (addOpen) {
        SourceEditorDialog(
            vm = vm,
            initial = null,
            onDismiss = { addOpen = false },
            onSaved = { vm.notice = "Источник добавлен — загружаем каталог" },
        )
    }
    if (customOpen) {
        CustomPluginDialog(
            vm = vm,
            onDismiss = { customOpen = false },
            onInstalled = { name -> vm.notice = "Плагин «$name» установлен" },
        )
    }
    editSource?.let { src ->
        SourceEditorDialog(
            vm = vm,
            initial = src,
            onDismiss = { editSource = null },
            onSaved = { vm.notice = "Источник сохранён" },
        )
    }
    aliasTarget?.let { p ->
        AliasDialog(
            initial = vm.pluginAliases[p.id].orEmpty(),
            fallback = p.name,
            onDismiss = { aliasTarget = null },
            onSave = { alias ->
                vm.setPluginAlias(p.id, alias)
                vm.notice = if (alias.isBlank()) "Имя сброшено" else "Имя «${alias.trim()}» сохранено"
                aliasTarget = null
            },
        )
    }
    deleteSource?.let { s ->
        AlertDialog(
            onDismissRequest = { deleteSource = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Удалить источник?") },
            text = { Text("«${s.name}» исчезнет из каталога. Установленные плагины останутся в приложении.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.removePluginSource(s.id)
                    deleteSource = null
                }) { Text("Удалить", color = AccentRed) }
            },
            dismissButton = { TextButton(onClick = { deleteSource = null }) { Text("Отмена") } },
        )
    }
    deletePluginTarget?.let { p ->
        AlertDialog(
            onDismissRequest = { deletePluginTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Удалить плагин?") },
            text = { Text("«${p.name}» (${p.id}) будет удалён из приложения и отключён во всех проектах.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.removePlugin(p.id)
                    deletePluginTarget = null
                    vm.notice = "Плагин «${p.name}» удалён"
                }) { Text("Удалить", color = AccentRed) }
            },
            dismissButton = { TextButton(onClick = { deletePluginTarget = null }) { Text("Отмена") } },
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
}

@Composable
private fun SourceCard(
    source: PluginSource,
    count: Int,
    loading: Boolean,
    error: String?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (error != null) AccentRed.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Link,
                    contentDescription = null,
                    tint = if (error != null) AccentRed else AccentAmber,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        source.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        source.url,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Изменить источник", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Удалить источник", tint = AccentRed.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
                }
            }
            when {
                error != null -> Text(
                    error,
                    style = MaterialTheme.typography.labelSmall,
                    color = AccentRed,
                    modifier = Modifier.padding(start = 24.dp, top = 4.dp, end = 8.dp),
                )
                loading && count == 0 -> Row(
                    modifier = Modifier.padding(start = 24.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.4.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Загружаем…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> Text(
                    "ПЛАГИНОВ: $count",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun CatalogCard(
    item: CatalogPlugin,
    displayName: String,
    sourceName: String,
    installed: AppPlugin?,
    needsUpdate: Boolean,
    onInstall: () -> Unit,
    onPreview: () -> Unit,
    onAlias: () -> Unit,
) {
    val plugin = item.plugin
    val accent = pluginAccent(plugin.accent)
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (installed != null) accent.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(pluginIcon(plugin.icon), contentDescription = null, tint = accent, modifier = Modifier.padding(top = 2.dp).size(18.dp))
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (installed != null) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (needsUpdate) "ОБНОВЛЕНИЕ" else "УСТАНОВЛЕН",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (needsUpdate) AccentAmber else AccentGreen,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                    if (plugin.description.isNotBlank()) {
                        Text(
                            plugin.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val meta = buildString {
                        append(plugin.id)
                        if (plugin.server.isNotBlank()) append(" · server: ").append(plugin.server)
                        append(" · ").append(sourceName)
                    }
                    Text(
                        meta,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (plugin.tools.isNotEmpty()) {
                        val shown = plugin.tools.take(4).joinToString(", ")
                        val suffix = if (plugin.tools.size > 4) " +${plugin.tools.size - 4}" else ""
                        Text(
                            shown + suffix,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.padding(top = 7.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HubChip(
                    label = when {
                        installed == null -> "Установить"
                        needsUpdate -> "Обновить"
                        else -> "Переустановить"
                    },
                    icon = if (installed != null && needsUpdate) Icons.Rounded.Refresh else Icons.Rounded.Download,
                    accent = accent,
                    onClick = onInstall,
                )
                if (plugin.sample != null) {
                    HubChip("Проверить", Icons.Rounded.Visibility, accent, onPreview)
                }
                HubChip("Имя", Icons.Rounded.Edit, MaterialTheme.colorScheme.onSurfaceVariant, onAlias)
            }
        }
    }
}

@Composable
private fun InstalledRow(
    plugin: AppPlugin,
    displayName: String,
    onPreview: () -> Unit,
    onAlias: () -> Unit,
    onDelete: () -> Unit,
) {
    val accent = pluginAccent(plugin.accent)
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(pluginIcon(plugin.icon), contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Установлен", tint = AccentGreen, modifier = Modifier.size(14.dp))
                    }
                    if (plugin.description.isNotBlank()) {
                        Text(
                            plugin.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        "id: ${plugin.id}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Удалить плагин", tint = AccentRed.copy(alpha = 0.85f), modifier = Modifier.size(17.dp))
                }
            }
            Row(
                modifier = Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (plugin.sample != null) HubChip("Проверить", Icons.Rounded.Visibility, accent, onPreview)
                HubChip("Имя", Icons.Rounded.Edit, MaterialTheme.colorScheme.onSurfaceVariant, onAlias)
            }
        }
    }
}

@Composable
private fun HubChip(label: String, icon: ImageVector, accent: Color, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(4.dp),
        color = accent.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    ) {
        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(4.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun SourceEditorDialog(
    vm: AppViewModel,
    initial: PluginSource?,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var url by remember(initial) { mutableStateOf(initial?.url.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    val editing = initial != null
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(if (editing) "Изменить источник" else "Новый источник плагинов") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Ссылка на GitHub-репозиторий (приложение само посмотрит папку plugins), на папку /tree/… или на прямой JSON-плагин. Название показывается в списке источников — можно любое.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Название источника") },
                    placeholder = { Text("Например, MCP-плагины Gita") },
                    singleLine = true,
                    shape = RoundedCornerShape(6.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; error = null },
                    label = { Text("URL") },
                    placeholder = { Text("https://github.com/user/repo") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    shape = RoundedCornerShape(6.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val err = if (editing) vm.updatePluginSource(initial!!.id, name, url)
                    else vm.addPluginSource(url, name)
                    if (err == null) {
                        onSaved()
                        onDismiss()
                    } else {
                        error = err
                    }
                },
                enabled = url.isNotBlank(),
            ) { Text(if (editing) "Сохранить" else "Добавить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun CustomPluginDialog(
    vm: AppViewModel,
    onDismiss: () -> Unit,
    onInstalled: (String) -> Unit,
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var fileName by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val loaded = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val sb = StringBuilder()
                    val reader = input.bufferedReader(Charsets.UTF_8)
                    val buf = CharArray(4096)
                    while (sb.length < 200_000) {
                        val n = reader.read(buf)
                        if (n < 0) break
                        sb.append(buf, 0, minOf(n, 200_000 - sb.length))
                    }
                    sb.toString()
                }.orEmpty()
            }.getOrNull()
            if (loaded.isNullOrBlank()) {
                error = "Не удалось прочитать JSON из файла"
            } else {
                text = loaded.trim()
                fileName = uri.lastPathSegment?.substringAfterLast('/')
                error = null
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Свой JSON-плагин") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Выберите JSON-файл плагина или вставьте JSON вручную. Плагин установится в приложение; включить его для конкретного проекта можно в «Проекты» → пазл у проекта.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!fileName.isNullOrBlank()) {
                    Text(
                        "Файл: $fileName",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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
                    modifier = Modifier.fillMaxWidth().heightIn(min = 130.dp, max = 220.dp),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(onClick = {
                        picker.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }) { Text("Выбрать файл", style = MaterialTheme.typography.labelSmall) }
                    TextButton(onClick = {
                        val clip = runCatching {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                        }.getOrNull()
                        if (!clip.isNullOrBlank()) {
                            text = clip.trim()
                            fileName = null
                            error = null
                        } else {
                            error = "Буфер обмена пуст"
                        }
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
                    val err = vm.installPluginFor(null, text)
                    if (err == null) {
                        val name = runCatching {
                            val o = JSONObject(text.trim())
                            o.optString("name").ifBlank { o.optString("id") }
                        }.getOrDefault("")
                        onInstalled(name.ifBlank { "без имени" })
                        onDismiss()
                    } else {
                        error = err
                    }
                },
                enabled = text.isNotBlank(),
            ) { Text("Установить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun AliasDialog(
    initial: String,
    fallback: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Имя плагина") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Показывается в каталоге и записывается в поле name при установке. Пустое значение — имя из JSON («$fallback»).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(60) },
                    label = { Text("Отображаемое имя") },
                    placeholder = { Text(fallback) },
                    singleLine = true,
                    shape = RoundedCornerShape(6.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
