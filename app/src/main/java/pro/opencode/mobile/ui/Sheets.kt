@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package pro.opencode.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pro.opencode.mobile.AppViewModel
import pro.opencode.mobile.data.AgentInfo
import pro.opencode.mobile.data.ContentPart
import pro.opencode.mobile.data.ModelInfo
import pro.opencode.mobile.data.ModelRef
import pro.opencode.mobile.data.SessionInfo
import pro.opencode.mobile.data.aggregateSpeeds
import pro.opencode.mobile.data.formatCost
import pro.opencode.mobile.data.formatRate
import pro.opencode.mobile.data.sessionTokensWithSubagents

// ---------------------------------------------------------------------------
// Model picker
// ---------------------------------------------------------------------------

@Composable
fun ModelPickerSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var expandedKey by remember { mutableStateOf<String?>(null) }
    val current = vm.currentSession?.model
    val session = vm.currentSession
    val available = remember(vm.models, current) {
        vm.models.filter { it.enabled || (it.modelID == current?.id && it.providerID == current?.providerID) }
    }
    val enabled = remember(available, vm.hiddenModels) { available.filter { !vm.isModelHidden(it) } }
    val filtered = remember(enabled, query) {
        enabled.filter {
            query.isBlank() || it.name.contains(query, true) || it.modelID.contains(query, true) || it.providerName.contains(query, true)
        }
    }
    val favorites = vm.favorites
    val favs = remember(filtered, favorites) { filtered.filter { favorites.contains("${it.providerID}/${it.modelID}") } }
    val others = remember(filtered, favorites) { filtered.filter { !favorites.contains("${it.providerID}/${it.modelID}") } }
    val grouped = remember(others) { others.groupBy { it.providerName } }

    fun select(ref: ModelRef) {
        vm.setModelForCurrent(ref)
        onDismiss()
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Модель", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = "СЕССИЯ В «${(session?.let { vm.projectNameFor(it) } ?: "проект").uppercase()}» · ${compactPath(session?.locationDir ?: vm.modelsDir ?: "", 42)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(12.dp))

            // Current selection banner — makes it obvious which model is active right now
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("СЕЙЧАС ИСПОЛЬЗУЕТСЯ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = if (current == null) "Модель не выбрана" else "${vm.modelProvider(current)} · ${vm.modelName(current)}" + (current.variant?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            SearchField(value = query, onValueChange = { query = it }, placeholder = "Поиск моделей и провайдеров")
            Spacer(Modifier.height(8.dp))

            if (available.isEmpty()) {
                Text(
                    "Модели ещё загружаются или не настроены на сервере.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else if (enabled.isEmpty()) {
                Text(
                    "Все модели скрыты. Включите нужные в «Настройки → Модели».",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
                    if (favs.isNotEmpty()) {
                        item(key = "hdr_fav") { SectionLabel("Избранное") }
                        items(favs, key = { "fav_${it.providerID}/${it.modelID}" }) { m ->
                            ModelRow(vm, m, current, expandedKey == "${m.providerID}/${m.modelID}", onToggleExpand = {
                                val k = "${m.providerID}/${m.modelID}"
                                expandedKey = if (expandedKey == k) null else k
                            }, onSelect = ::select)
                        }
                    }
                    grouped.forEach { (provider, list) ->
                        item(key = "hdr_$provider") { SectionLabel(provider) }
                        items(list, key = { "${it.providerID}/${it.modelID}" }) { m ->
                            ModelRow(vm, m, current, expandedKey == "${m.providerID}/${m.modelID}", onToggleExpand = {
                                val k = "${m.providerID}/${m.modelID}"
                                expandedKey = if (expandedKey == k) null else k
                            }, onSelect = ::select)
                        }
                    }
                    if (favs.isEmpty() && grouped.isEmpty()) {
                        item { Text("Ничего не найдено", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp)) }
                    }
                }
            }
        }
    }
}

/** Model visibility manager: turn off models you never use so they disappear from pickers. */
@Composable
fun HiddenModelsSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val all = remember(vm.models) {
        vm.models.sortedWith(compareBy({ it.providerName.lowercase() }, { it.name.lowercase() }))
    }
    val filtered = remember(all, query) {
        all.filter {
            query.isBlank() || it.name.contains(query, true) || it.modelID.contains(query, true) || it.providerName.contains(query, true)
        }
    }
    val grouped = remember(filtered) { filtered.groupBy { it.providerName } }
    val hiddenCount = remember(all, vm.hiddenModels) { all.count { vm.isModelHidden(it) } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Модели", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "Выключите ненужные — они исчезнут из списка выбора модели",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(10.dp))
            SearchField(value = query, onValueChange = { query = it }, placeholder = "Поиск моделей и провайдеров")
            Spacer(Modifier.height(6.dp))
            Text(
                "Показываются ${all.size - hiddenCount} из ${all.size}" + if (hiddenCount > 0) " · скрыто $hiddenCount" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp),
            )
            if (all.isEmpty()) {
                Text(
                    "Модели ещё загружаются или не настроены на сервере.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else if (filtered.isEmpty()) {
                Text(
                    "Ничего не найдено",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
                    grouped.forEach { (provider, list) ->
                        item(key = "hide_hdr_$provider") { SectionLabel(provider) }
                        items(list, key = { "hide_${it.providerID}/${it.modelID}" }) { m ->
                            val hidden = vm.isModelHidden(m)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { vm.setModelHidden(m.providerID, m.modelID, !hidden) }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = m.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (hidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = buildString {
                                            append(m.modelID)
                                            if (!m.enabled) append(" · отключена на сервере")
                                            if (hidden) append(" · скрыта")
                                        },
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Switch(
                                    checked = !hidden,
                                    onCheckedChange = { vm.setModelHidden(m.providerID, m.modelID, !it) },
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 6.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun ModelRow(
    vm: AppViewModel,
    model: ModelInfo,
    current: ModelRef?,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onSelect: (ModelRef) -> Unit,
) {
    val key = "${model.providerID}/${model.modelID}"
    val selected = current?.id == model.modelID && current.providerID == model.providerID
    val fav = vm.favorites.contains(key)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else Color.Transparent)
                .clickable { onSelect(ModelRef(model.modelID, model.providerID, model.defaultVariant)) }
                .padding(start = 8.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InitialBadge(model.providerName, seed = model.providerID, size = 34.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = model.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append(model.providerName)
                        if (model.contextLimit > 0) append(" · ${formatTokens(model.contextLimit)} контекст")
                        if (model.costIn > 0.0 || model.costOut > 0.0) {
                            append(" · " + formatCost(model.costIn) + "/" + formatCost(model.costOut) + " за 1M")
                        }
                        if (model.variants.isNotEmpty()) append(" · ${model.variants.size} ур.")
                        if (!model.enabled) append(" · отключена")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) {
                Icon(Icons.Rounded.Check, contentDescription = "Выбрана", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            }
            if (model.variants.isNotEmpty()) {
                IconButton(onClick = onToggleExpand, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                        contentDescription = "Уровни мышления",
                        tint = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
            IconButton(onClick = { vm.toggleFavoriteModel(model.providerID, model.modelID) }, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = if (fav) "Убрать из избранного" else "В избранное",
                    tint = if (fav) AccentAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        // Thinking levels are shown only when the chevron explicitly expands this row.
        if (expanded && model.variants.isNotEmpty()) {
            // Compact single-line row: fits "Мышление: По умолчанию Low High Max" on a 360 dp phone.
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 10.dp, bottom = 8.dp, end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Мышление:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                val options = listOf<String?>(null) + model.variants
                options.forEach { v ->
                    val active = selected && current?.variant == v
                    Surface(
                        onClick = { onSelect(ModelRef(model.modelID, model.providerID, v)) },
                        shape = RoundedCornerShape(3.dp),
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Text(
                            text = v?.replaceFirstChar { it.uppercase() } ?: "По умолчанию",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Agent picker
// ---------------------------------------------------------------------------

@Composable
fun AgentPickerSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val current = vm.currentSession?.agent
    val primary = vm.agents.filter { it.isPrimary && !it.hidden }
    val subagents = vm.agents.filter { it.mode == "subagent" && !it.hidden }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.SmartToy, contentDescription = null, tint = agentColor(current), modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Агент", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text("КТО ОТВЕЧАЕТ В ЭТОЙ СЕССИИ · ЦВЕТ = РЕЖИМ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                if (primary.isEmpty()) item { Text("Агенты ещё не загружены", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp)) }
                items(primary, key = { it.id }) { a ->
                    val selected = a.id == current
                    val accent = agentColor(a.id)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) accent.copy(alpha = 0.10f) else Color.Transparent)
                            .clickable { vm.setAgentForCurrent(a.id); onDismiss() }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        InitialBadge(a.name, seed = a.id, size = 36.dp, color = accent)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(a.name, style = MaterialTheme.typography.titleSmall, color = accent, fontWeight = FontWeight.Bold)
                            if (a.description.isNotBlank()) {
                                Text(a.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Text("id: ${a.id}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (selected) Icon(Icons.Rounded.Check, contentDescription = "Выбран", tint = accent, modifier = Modifier.size(19.dp))
                    }
                }
                if (subagents.isNotEmpty()) {
                    item { SectionLabel("Субагенты · вызываются через @упоминание") }
                    items(subagents, key = { "sub_${it.id}" }) { a ->
                        val accent = agentColor(a.id)
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            InitialBadge(a.name, seed = a.id, size = 28.dp, color = accent)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(a.name, style = MaterialTheme.typography.bodyMedium, color = accent, fontWeight = FontWeight.Medium)
                                if (a.description.isNotBlank()) Text(a.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Picks the primary agent used by the "+" quick-create action and preselected in New chat. */
@Composable
fun DefaultAgentSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val current = vm.defaultAgentId()
    val primary = vm.agents.filter { it.isPrimary && !it.hidden }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.SmartToy, contentDescription = null, tint = agentColor(current), modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Агент по умолчанию", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text("ПРИМЕНЯЕТСЯ К НОВЫМ ЧАТАМ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                if (primary.isEmpty()) item { Text("Агенты ещё не загружены", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp)) }
                items(primary, key = { it.id }) { a ->
                    val selected = a.id == current
                    val accent = agentColor(a.id)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) accent.copy(alpha = 0.10f) else Color.Transparent)
                            .clickable { vm.changeDefaultAgent(a.id); onDismiss() }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        InitialBadge(a.name, seed = a.id, size = 34.dp, color = accent)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(a.name, style = MaterialTheme.typography.titleSmall, color = accent, fontWeight = FontWeight.Bold)
                            if (a.description.isNotBlank()) {
                                Text(a.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (selected) Icon(Icons.Rounded.Check, contentDescription = "Выбран", tint = accent, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Session info sheet
// ---------------------------------------------------------------------------

@Composable
fun SessionInfoSheet(
    vm: AppViewModel,
    session: SessionInfo,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onModel: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val usage = vm.usage
    val pinned = vm.pinned.contains(session.id)
    // Streaming deltas only touch the last message; derive stats/todos from the completed
    // history and keep a stable snapshot identity while nothing completed changed.
    val completedMessages by remember {
        var last: List<pro.opencode.mobile.data.UiMessage> = emptyList()
        derivedStateOf {
            val all = vm.messages
            var same = true
            var j = 0
            for (i in all.indices) {
                val m = all[i]
                if (m.streaming) continue
                if (j >= last.size || last[j] !== m) { same = false; break }
                j++
            }
            if (same && j == last.size) {
                last
            } else {
                all.filter { !it.streaming }.also { last = it }
            }
        }
    }
    val speedStats = remember(completedMessages) { aggregateSpeeds(completedMessages) }
    val todos = remember(completedMessages) {
        pro.opencode.mobile.data.extractTodos(completedMessages)
    }

    // Child sessions of this session; those present in vm.activeSessions are running right now.
    var children by remember(session.id) { mutableStateOf<List<SessionInfo>>(emptyList()) }
    LaunchedEffect(session.id, vm.activeSessions) {
        val page = runCatching { vm.api.listSessions(limit = 50, parentID = session.id, order = "desc") }.getOrNull()
        if (page != null) children = page.data
    }
    // All descendant sessions (recursively) to count subagent tokens of a root chat.
    var descendants by remember(session.id) { mutableStateOf<List<SessionInfo>>(emptyList()) }
    LaunchedEffect(session.id) {
        if (session.parentID != null) return@LaunchedEffect
        val all = ArrayList<SessionInfo>()
        val seen = HashSet<String>()
        val queue = ArrayDeque<String>()
        queue.add(session.id)
        var guard = 0
        while (queue.isNotEmpty() && guard < 200) {
            val parentId = queue.removeFirst()
            var cursor: String? = null
            var pages = 0
            do {
                val page = runCatching { vm.api.listSessions(limit = 100, parentID = parentId, order = "asc") }.getOrNull() ?: break
                page.data.forEach { child ->
                    if (seen.add(child.id)) {
                        all.add(child)
                        queue.add(child.id)
                        guard++
                    }
                }
                cursor = page.nextCursor
                pages++
            } while (cursor != null && pages < 10)
        }
        descendants = all
    }
    val tokenUsage = remember(session, descendants) { sessionTokensWithSubagents(session, descendants) }
    val activeSubagents: List<ActiveSubagentInfo> = remember(children, vm.activeSessions, vm.messages) {
        collectActiveSubagents(children, vm.activeSessions, vm.messages)
    }
    // Terminals (session shell jobs) running longer than 3 seconds, including subagent ones.
    var nowTick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            nowTick = System.currentTimeMillis()
        }
    }
    val activeTerminals = remember(vm.runningShells, vm.sessionParents, session.id, nowTick) {
        vm.runningShellsForSession(session.id)
            .filter { nowTick - it.started >= 3000L }
            .sortedBy { it.started }
    }
    // Keep the sheet below the status bar instead of stretching to the very top on tall screens.
    val maxSheetHeight = (LocalConfiguration.current.screenHeightDp * 0.82f).dp
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 40.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InitialBadge(vm.projectNameFor(session), seed = session.projectID, size = 42.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(session.displayTitle, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(vm.projectNameFor(session), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Text(
                text = session.locationDir,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Quick actions
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoAction(Icons.Rounded.PushPin, if (pinned) "Открепить" else "Закрепить", if (pinned) AccentAmber else MaterialTheme.colorScheme.onSurface, Modifier.weight(1f)) { vm.togglePin(session.id) }
                InfoAction(Icons.Rounded.Edit, "Имя", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f)) { onDismiss(); onRename() }
                InfoAction(Icons.Rounded.CallSplit, "Ответвить", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f)) { vm.forkSession(session.id); onDismiss() }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoAction(Icons.Rounded.Compress, "Сжать", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f)) { vm.compactSession(session.id) }
                InfoAction(Icons.Rounded.Archive, if (session.isArchived) "Из архива" else "В архив", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f)) { vm.setArchived(session.id, !session.isArchived) }
                InfoAction(Icons.Rounded.Delete, "Удалить", AccentRed, Modifier.weight(1f)) { onDismiss(); onDelete() }
            }

            // Session-only auto-approve of tool permission requests, with an optional
            // sub-option that also answers agent questions with defaults.
            SectionCard {
                Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.FlashOn,
                        contentDescription = null,
                        tint = if (session.autoApprove) AccentAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Инструменты разрешаются без подтверждения",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (session.autoApprove) AccentAmber else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (session.autoApprove) FontWeight.SemiBold else FontWeight.Normal,
                        )
                        Text(
                            text = "Только для этой сессии.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Switch(
                        checked = session.autoApprove,
                        onCheckedChange = { vm.setAutoApprove(session.id, it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            uncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                    )
                }
                if (session.autoApprove) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 12.dp))
                    val formsAuto = vm.sessionAutoAnswersForms(session.id)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.setAutoAnswerForms(session.id, !formsAuto) }
                            .padding(start = 8.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = formsAuto,
                            onCheckedChange = { vm.setAutoAnswerForms(session.id, it) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.primary,
                                uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Вопросы агента получают ответ по умолчанию",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                }
            }

            // Active subagents right now (only shown when there are any).
            if (activeSubagents.isNotEmpty()) {
                SectionCard {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.8.dp, color = AccentAmber)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "АКТИВНЫЕ СУБАГЕНТЫ · ${activeSubagents.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AccentAmber,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        activeSubagents.forEach { sub ->
                            val accent = agentColor(sub.agent)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        val hint = session.copy(
                                            id = sub.id,
                                            title = sub.title,
                                            agent = sub.agent,
                                            parentID = session.id,
                                            model = sub.model ?: session.model,
                                        )
                                        onDismiss()
                                        vm.openSubagentSession(sub.id, hint)
                                    }
                                    .padding(horizontal = 4.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                InitialBadge(vm.agentName(sub.agent), seed = sub.agent, size = 26.dp, color = accent)
                                Spacer(Modifier.width(9.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(sub.agent, style = MaterialTheme.typography.bodyMedium, color = accent, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        sub.model?.let { m ->
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = vm.modelName(m) + (m.variant?.let { " · $it" } ?: ""),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Text(sub.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = "Открыть чат субагента", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // Running terminals (session shell jobs) longer than 3 seconds (only shown when any).
            if (activeTerminals.isNotEmpty()) {
                SectionCard {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Terminal, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = "АКТИВНЫЕ ТЕРМИНАЛЫ · ${activeTerminals.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AccentBlue,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        activeTerminals.forEach { sh ->
                            val secs = ((nowTick - sh.started) / 1000L).coerceAtLeast(0L)
                            val subTitle = if (sh.sessionId == session.id) null else children.firstOrNull { it.id == sh.sessionId }?.displayTitle
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 0.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Terminal, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(9.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sh.command.ifBlank { "shell" },
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = (subTitle?.let { "субагент · $it · " } ?: "") + "$secs с",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Surface(
                                    onClick = { vm.stopRunningShell(sh) },
                                    shape = RoundedCornerShape(6.dp),
                                    color = AccentRed.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, AccentRed.copy(alpha = 0.45f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.Stop, contentDescription = null, tint = AccentRed, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Прервать", style = MaterialTheme.typography.labelSmall, color = AccentRed, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Full todo list of the session (the chat strip hides itself once everything is done).
            if (todos.isNotEmpty()) {
                SectionCard {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (todos.all { it.isDone }) AccentGreen else AccentAmber,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("ЗАДАЧИ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text(
                                "${todos.count { it.isDone }}/${todos.size}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                                color = if (todos.all { it.isDone }) AccentGreen else AccentAmber,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        TodoProgressBar(todos)
                        Spacer(Modifier.height(12.dp))
                        TodoChecklist(todos)
                    }
                }
            }

            SectionCard {
                Column {
                    InfoRow(
                        label = "Модель",
                        value = vm.modelName(session.model) + (session.model?.variant?.let { " · $it" } ?: ""),
                        onClick = { onDismiss(); onModel() },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                    InfoRow(label = "Провайдер", value = vm.modelProvider(session.model).ifBlank { "—" })
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                    InfoRow(label = "Агент", value = vm.agentName(session.agent), valueColor = agentColor(session.agent))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                    val sessionCost = vm.sessionCost(session)
                    val descendantCosts = descendants.map { it to vm.sessionCost(it) }
                    val shownCost = sessionCost + descendantCosts.sumOf { it.second }
                    val estimatedCost = (session.cost <= 0.0 && sessionCost > 0.0) ||
                        descendantCosts.any { (d, c) -> d.cost <= 0.0 && c > 0.0 }
                    InfoRow(
                        label = "Стоимость",
                        value = if (estimatedCost) "≈ " + formatCost(shownCost) else formatCost(shownCost),
                    )
                }
            }

            // Context usage
            SectionCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Контекст", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        Text(
                            text = if (usage != null && usage.limit > 0) "${usage.percent}% · ${formatTokens(usage.estimatedTotal)} / ${formatTokens(usage.limit)}" else "нет данных",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    val frac = usage?.fraction ?: 0f
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = when {
                            frac > 0.85f -> AccentRed
                            frac > 0.6f -> AccentAmber
                            else -> MaterialTheme.colorScheme.primary
                        },
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        drawStopIndicator = {},
                    )
                    if (usage != null && usage.compactionCount > 0) {
                        Spacer(Modifier.height(8.dp))
                        Text("Сжатий сессии: ${usage.compactionCount}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Tokens spent: the whole subagent tree for a root chat, only this child for a subagent.
            SectionCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    val isSubagent = session.parentID != null
                    MonoEyebrow(if (isSubagent) "Токены субагента" else "Потрачено токенов")
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = formatTokens(tokenUsage.total),
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = Mono),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isSubagent) "только этот субагент" else if (descendants.isNotEmpty()) "с учётом субагентов (${descendants.size})" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SpeedStat("ВХОД", formatTokens(tokenUsage.input), "новые токены", Modifier.weight(1f))
                        SpeedStat("ВЫХОД", formatTokens(tokenUsage.output), "ответ модели", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SpeedStat("МЫСЛЬ", formatTokens(tokenUsage.reasoning), "размышления", Modifier.weight(1f))
                        SpeedStat("КЭШ", formatTokens(tokenUsage.cacheRead + tokenUsage.cacheWrite), "чтение и запись", Modifier.weight(1f))
                    }
                }
            }

            // Speed: TPS (generation), PP (prompt processing estimate), TTFT and total request time
            SectionCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    MonoEyebrow("Скорость ответов")
                    Spacer(Modifier.height(10.dp))
                    if (!speedStats.hasData) {
                        Text(
                            "Нет данных: в загруженных сообщениях нет завершённых ответов модели.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SpeedStat("TPS", speedStats.tps?.let { formatRate(it) } ?: "—", "ток/с генерации", Modifier.weight(1f))
                            SpeedStat("PP", speedStats.pp?.let { formatRate(it) } ?: "—", "промпт/с, оценка", Modifier.weight(1f))
                            SpeedStat("TTFT", speedStats.avgTtftMs?.let { formatDuration(it) } ?: "—", "до 1-го токена", Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "ШАГОВ ${speedStats.steps} · СУММАРНО ${formatDuration(speedStats.totalMs).uppercase()} · СГЕНЕРИРОВАНО ${formatTokens(speedStats.generatedTokens)} ТОК.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            SectionCard {
                Column {
                    InfoRow(label = "Создана", value = formatClock(session.created))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                    InfoRow(label = "Обновлена", value = formatClock(session.updated))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                    InfoRow(label = "ID сессии", value = session.id, mono = true, onClick = { copyText(context, session.id, "ID скопирован") })
                }
            }
        }
    }
}

@Composable
private fun SpeedStat(label: String, value: String, hint: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(hint, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.2.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun InfoAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---------------------------------------------------------------------------
// New chat sheet
// ---------------------------------------------------------------------------

@Composable
fun NewChatSheet(vm: AppViewModel, preselectProjectId: String?, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val projects = remember(vm.projects, vm.hiddenProjects, vm.removedProjects) {
        vm.projects
            .filter { it.id !in vm.removedProjects && it.id !in vm.hiddenProjects }
            .sortedByDescending { maxOf(it.active, it.updated) }
    }
    val initialProject = projects.firstOrNull { it.id == preselectProjectId }
        ?: projects.firstOrNull { it.canonical == vm.settings.lastDirectory }
        ?: projects.firstOrNull()
    // Keep the preselected project derived until the user taps another row, so a project list
    // loaded after the sheet opens still preselects the requested project.
    var manualSelection by remember { mutableStateOf<String?>(null) }
    val selectedDir = manualSelection ?: initialProject?.canonical ?: vm.settings.lastDirectory
    var manualDir by remember { mutableStateOf("") }
    val primary = vm.agents.filter { it.isPrimary && !it.hidden }
    var agent by remember { mutableStateOf(vm.defaultAgentId()) }
    androidx.compose.runtime.LaunchedEffect(primary) {
        if (agent == null || primary.none { it.id == agent }) {
            agent = vm.defaultAgentId()
        }
    }
    var creating by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val filteredProjects = projects.filter {
        query.isBlank() || it.name.contains(query, true) || it.canonical.contains(query, true)
    }
    val effectiveDir = if (projects.isEmpty()) manualDir.trim() else selectedDir
    val rememberedModel = vm.lastModel
    val defaultModelName = rememberedModel?.let { vm.modelName(it) } ?: vm.defaultModel?.name ?: vm.models.firstOrNull { it.enabled }?.name

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Новый чат", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text("ВЫБЕРИТЕ ПРОЕКТ И АГЕНТА · МОДЕЛЬ МЕНЯЕТСЯ В ЧАТЕ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Spacer(Modifier.height(10.dp))

            if (projects.isNotEmpty()) {
                SearchField(value = query, onValueChange = { query = it }, placeholder = "Поиск проекта")
                Spacer(Modifier.height(6.dp))
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 250.dp)) {
                    items(filteredProjects, key = { it.id }) { p ->
                        val selected = p.canonical == selectedDir
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else Color.Transparent)
                                .clickable { manualSelection = p.canonical }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            InitialBadge(p.name, seed = p.id, size = 32.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(compactPath(p.canonical, 46), style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(
                                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = if (selected) "Выбран" else null,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            } else {
                Text("Проекты ещё не загружены. Можно указать путь к папке на компьютере вручную:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = manualDir,
                    onValueChange = { manualDir = it },
                    placeholder = { Text("E:\\Projects\\MyApp") },
                    singleLine = true,
                    shape = RoundedCornerShape(6.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(10.dp))
            Text("Агент", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            if (primary.isEmpty()) {
                Text("Агенты загружаются…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    primary.forEach { a ->
                        val active = a.id == agent
                        val accent = agentColor(a.id)
                        Surface(
                            onClick = { agent = a.id },
                            shape = RoundedCornerShape(3.dp),
                            color = if (active) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, if (active) accent.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.SmartToy, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = a.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) accent else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainer, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            rememberedModel != null -> "Модель: $defaultModelName"
                            defaultModelName != null -> "Модель по умолчанию: $defaultModelName"
                            else -> "Модель по умолчанию с сервера"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    if (creating || effectiveDir.isBlank()) return@Button
                    creating = true
                    vm.createSession(effectiveDir, agent, null) { ok ->
                        creating = false
                        if (ok) onDismiss()
                    }
                },
                enabled = !creating && effectiveDir.isNotBlank(),
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                if (creating) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("Создаём…", fontWeight = FontWeight.SemiBold)
                } else {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Создать чат", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Directory picker (MCP location)
// ---------------------------------------------------------------------------

@Composable
fun DirectoryPickerSheet(
    title: String,
    subtitle: String,
    vm: AppViewModel,
    currentDir: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val projects = remember(vm.projects, vm.hiddenProjects, vm.removedProjects) {
        vm.projects
            .filter { it.id !in vm.removedProjects && it.id !in vm.hiddenProjects }
            .sortedByDescending { maxOf(it.active, it.updated) }
    }
    val filtered = projects.filter { query.isBlank() || it.name.contains(query, true) || it.canonical.contains(query, true) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Folder, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Spacer(Modifier.height(10.dp))
            Text("Текущая папка: ${compactPath(currentDir.ifBlank { "по умолчанию" }, 52)}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            SearchField(value = query, onValueChange = { query = it }, placeholder = "Поиск проекта")
            Spacer(Modifier.height(6.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                items(filtered, key = { it.id }) { p ->
                    val selected = p.canonical == currentDir
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else Color.Transparent)
                            .clickable { onPick(p.canonical); onDismiss() }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        InitialBadge(p.name, seed = p.id, size = 32.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(compactPath(p.canonical, 50), style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (selected) Icon(Icons.Rounded.Check, contentDescription = "Текущая", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                    }
                }
                if (filtered.isEmpty()) item { Text("Проекты не найдены", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp)) }
            }
        }
    }
}

/**
 * Rename dialog shared by the sessions list and the chat: text field + "Придумать заголовок"
 * button that asks the server's default model for a short title based on the conversation.
 */
@Composable
fun RenameSessionDialog(vm: AppViewModel, sessionId: String, initialTitle: String, onDismiss: () -> Unit) {
    var title by remember(sessionId) { mutableStateOf(initialTitle) }
    var generating by remember(sessionId) { mutableStateOf(false) }
    var error by remember(sessionId) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!generating) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Переименовать сессию") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        singleLine = true,
                        shape = RoundedCornerShape(6.dp),
                        colors = fieldColors(),
                        modifier = Modifier.weight(1f),
                    )
                    // Compact icon button next to the field: ask the model for a title from the chat.
                    Surface(
                        onClick = {
                            if (generating) return@Surface
                            generating = true
                            error = null
                            scope.launch {
                                val result = runCatching { vm.suggestTitle(sessionId) }
                                generating = false
                                val t = result.getOrNull()
                                if (!t.isNullOrBlank()) {
                                    title = t
                                } else {
                                    error = result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                                        ?: "Не удалось придумать заголовок"
                                }
                            }
                        },
                        enabled = !generating,
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.size(52.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (generating) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 1.8.dp, color = AccentAmber)
                            } else {
                                Icon(
                                    Icons.Rounded.AutoAwesome,
                                    contentDescription = "Придумать заголовок",
                                    tint = AccentAmber,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
                if (error != null) {
                    Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { vm.renameSession(sessionId, title.trim()); onDismiss() },
                enabled = title.isNotBlank() && !generating,
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = { if (!generating) onDismiss() }) { Text("Отмена") } },
    )
}
