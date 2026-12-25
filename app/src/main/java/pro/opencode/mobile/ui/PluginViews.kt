package pro.opencode.mobile.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.ViewKanban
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
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pro.opencode.mobile.data.AppPlugin
import pro.opencode.mobile.data.ContentPart
import pro.opencode.mobile.data.PluginEngine
import pro.opencode.mobile.data.PluginListItem
import pro.opencode.mobile.data.PluginProgress
import pro.opencode.mobile.data.PluginState

/** Display plugins of the current project (loaded from `<project>/.ocv2/plugins/NAME.json`). */
val LocalPlugins = compositionLocalOf<List<AppPlugin>> { emptyList() }

fun pluginAccent(name: String): Color = when (name.trim().lowercase()) {
    "amber" -> AgentAmber
    "blue" -> AgentBlue
    "violet" -> AgentViolet
    "green" -> AgentGreen
    "teal" -> AgentTeal
    "clay" -> AgentClay
    "gray", "grey" -> AgentGray
    else -> AgentViolet
}

fun pluginIcon(name: String): ImageVector = when (name.trim().lowercase()) {
    "kanban", "board" -> Icons.Rounded.ViewKanban
    "task", "check" -> Icons.Rounded.TaskAlt
    "list" -> Icons.Rounded.FormatListBulleted
    "dashboard" -> Icons.Rounded.Dashboard
    "search" -> Icons.Rounded.Search
    "browser", "web", "language" -> Icons.Rounded.Language
    "file" -> Icons.Rounded.InsertDriveFile
    "git" -> Icons.Rounded.CallSplit
    "database", "storage" -> Icons.Rounded.Storage
    "chat", "message" -> Icons.Rounded.Chat
    "mail", "email" -> Icons.Rounded.Mail
    "calendar" -> Icons.Rounded.CalendarMonth
    "settings" -> Icons.Rounded.Settings
    "key", "secret" -> Icons.Rounded.Key
    "cloud" -> Icons.Rounded.Cloud
    "terminal", "shell" -> Icons.Rounded.Terminal
    "check_circle", "done" -> Icons.Rounded.CheckCircle
    else -> Icons.Rounded.Build
}

@Composable
private fun PluginBadge(text: String, accent: Color) {
    Surface(shape = RoundedCornerShape(4.dp), color = accent.copy(alpha = 0.16f)) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp).widthIn(max = 140.dp),
        )
    }
}

private fun pluginDuration(tool: ContentPart.Tool): Long? = when {
    tool.completed != null && tool.created > 0 -> tool.completed - tool.created
    tool.completed != null && tool.ran != null -> tool.completed - tool.ran
    else -> null
}

private data class PluginCardModel(
    val title: String,
    val subtitle: String,
    val badge: String,
    val fields: List<Pair<String, String>>,
    val lists: List<Pair<String, List<PluginListItem>>>,
    val progress: PluginProgress?,
)

/** Resolves all plugin templates with a single input/metadata scope parse. */
private fun pluginCardModel(plugin: AppPlugin, tool: ContentPart.Tool): PluginCardModel {
    val scope = PluginEngine.scope(plugin, tool)
    return PluginCardModel(
        title = PluginEngine.title(plugin, scope),
        subtitle = PluginEngine.subtitle(plugin, scope),
        badge = PluginEngine.badge(plugin, scope),
        fields = PluginEngine.fields(plugin, scope),
        lists = PluginEngine.allLists(plugin, scope),
        progress = PluginEngine.progress(plugin, scope),
    )
}

/**
 * Plugin-rendered tool card ("как субагент"): accent colour of the plugin, its icon, a readable
 * title/subtitle/badge instead of a raw tool name, and a structured body when expanded.
 */
@Composable
fun PluginToolCard(
    tool: ContentPart.Tool,
    plugin: AppPlugin,
    defaultExpanded: Boolean = false,
    onOpenDetail: (ContentPart.Tool) -> Unit,
    onLink: (String) -> Unit = {},
    expanded: Boolean? = null,
    onToggleExpanded: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var localExpanded by remember(tool.callId) { mutableStateOf(defaultExpanded) }
    val isExpanded = expanded ?: localExpanded
    val toggle = {
        if (onToggleExpanded != null) onToggleExpanded() else localExpanded = !localExpanded
    }
    val accent = pluginAccent(plugin.accent)
    val running = tool.status == "running" || tool.status == "streaming"
    val duration = pluginDuration(tool)
    val model = remember(tool, plugin) { pluginCardModel(plugin, tool) }
    val title = model.title
    val subtitle = model.subtitle
    val badge = model.badge
    val fields = model.fields
    val lists = model.lists
    val progress = model.progress

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = accent.copy(alpha = 0.06f),
        border = BorderStroke(
            1.dp,
            if (tool.status == "error") AccentRed.copy(alpha = 0.55f) else accent.copy(alpha = 0.45f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { toggle() }.padding(start = 10.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(pluginIcon(plugin.icon), contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = plugin.name.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        if (badge.isNotBlank()) {
                            Spacer(Modifier.width(6.dp))
                            PluginBadge(badge, accent)
                        }
                        if (progress != null) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${progress.value.coerceAtMost(progress.total)}/${progress.total}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                                color = accent,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (duration != null && duration > 0 && !running) {
                            Spacer(Modifier.width(7.dp))
                            Text(formatDuration(duration), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 1.dp),
                        )
                    }
                }
                if (running) {
                    CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = accent)
                    Spacer(Modifier.width(8.dp))
                } else if (tool.status == "error") {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = "Ошибка", tint = AccentRed, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                } else {
                    // Completed: a quiet green check, like the subagent result card.
                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Готово", tint = AccentGreen, modifier = Modifier.size(15.dp))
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
                    HorizontalDivider(color = accent.copy(alpha = 0.25f))
                    PluginToolBody(
                        tool = tool,
                        plugin = plugin,
                        fields = fields,
                        lists = lists,
                        progress = progress,
                        accent = accent,
                        maxItems = 12,
                        onLink = onLink,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { onOpenDetail(tool) }) {
                            Icon(Icons.Rounded.OpenInFull, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ПОДРОБНЕЕ", style = MaterialTheme.typography.labelSmall)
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

/** Structured body shared by the inline card and the detail sheet. */
@Composable
private fun PluginToolBody(
    tool: ContentPart.Tool,
    plugin: AppPlugin,
    fields: List<Pair<String, String>>,
    lists: List<Pair<String, List<PluginListItem>>>,
    progress: PluginProgress?,
    accent: Color,
    maxItems: Int,
    onLink: (String) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (progress != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = progress.label.ifBlank { "Прогресс" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${progress.value.coerceAtMost(progress.total)}/${progress.total}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                        color = accent,
                        fontWeight = FontWeight.Bold,
                    )
                }
                LinearProgressIndicator(
                    progress = { (progress.value.toFloat() / progress.total).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                    color = accent,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    drawStopIndicator = {},
                )
            }
        }
        if (fields.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                fields.forEach { (label, value) ->
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            text = label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(104.dp).padding(top = 1.dp),
                        )
                        Text(
                            text = value,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        if (lists.isNotEmpty()) {
            lists.forEach { (heading, items) ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (heading.isNotBlank()) {
                        Text(
                            text = heading.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    items.take(maxItems).forEach { item -> PluginListRow(item, accent) }
                    if (items.size > maxItems) {
                        Text(
                            text = "… и ещё ${items.size - maxItems}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (fields.isEmpty() && lists.isEmpty() && progress == null) {
            val fallback = tool.output.ifBlank { tool.inputText }
            if (fallback.isNotBlank()) {
                MonoBlock(fallback, maxLines = 6)
            } else {
                Text(
                    text = "Нет данных для отображения",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!tool.error.isNullOrBlank()) {
            Text(tool.error ?: "", style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = AccentRed, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PluginListRow(item: PluginListItem, accent: Color) {
    val state = PluginEngine.stateOf(item.state)
    val stateColor = when (state) {
        PluginState.DONE -> AccentGreen
        PluginState.ACTIVE -> AccentAmber
        PluginState.ERROR -> AccentRed
        PluginState.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (state) {
            PluginState.DONE -> Icon(Icons.Rounded.CheckCircle, contentDescription = "Готово", tint = stateColor, modifier = Modifier.size(15.dp))
            PluginState.ERROR -> Icon(Icons.Rounded.ErrorOutline, contentDescription = "Ошибка", tint = stateColor, modifier = Modifier.size(15.dp))
            else -> Icon(Icons.Rounded.RadioButtonUnchecked, contentDescription = null, tint = stateColor, modifier = Modifier.size(15.dp))
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (item.badge.isNotBlank()) {
            Spacer(Modifier.width(6.dp))
            Surface(shape = RoundedCornerShape(4.dp), color = stateColor.copy(alpha = 0.14f)) {
                Text(
                    text = item.badge.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = stateColor,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
    }
}

/** Plugin section at the top of ToolDetailSheet: full list, all fields, progress. */
@Composable
fun PluginDetailBody(tool: ContentPart.Tool, plugin: AppPlugin) {
    val accent = pluginAccent(plugin.accent)
    val model = remember(tool, plugin) { pluginCardModel(plugin, tool) }
    val title = model.title
    val subtitle = model.subtitle
    val badge = model.badge
    val fields = model.fields
    val lists = model.lists
    val progress = model.progress
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(pluginIcon(plugin.icon), contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(plugin.name.uppercase(), style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                        if (badge.isNotBlank()) {
                            Spacer(Modifier.width(6.dp))
                            PluginBadge(badge, accent)
                        }
                    }
                    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                    if (subtitle.isNotBlank()) {
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            HorizontalDivider(color = accent.copy(alpha = 0.25f))
            PluginToolBody(
                tool = tool,
                plugin = plugin,
                fields = fields,
                lists = lists,
                progress = progress,
                accent = accent,
                maxItems = 200,
                onLink = {},
            )
        }
    }
}
