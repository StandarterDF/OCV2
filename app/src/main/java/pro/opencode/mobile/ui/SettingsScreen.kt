package pro.opencode.mobile.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import pro.opencode.mobile.AppViewModel
import pro.opencode.mobile.ConnState
import pro.opencode.mobile.PairRedeem
import pro.opencode.mobile.data.ServerProfile
import pro.opencode.mobile.net.parsePairQr
import pro.opencode.mobile.net.scanLocalServers

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var logoutOpen by remember { mutableStateOf(false) }
    var clearOpen by remember { mutableStateOf(false) }
    var showHiddenModels by remember { mutableStateOf(false) }
    var showVoiceProvider by remember { mutableStateOf(false) }
    var showTtsProvider by remember { mutableStateOf(false) }
    var showPluginHub by remember { mutableStateOf(false) }
    var showDefaultAgent by remember { mutableStateOf(false) }
    var showAccentPicker by remember { mutableStateOf(false) }
    var profileDialog by remember { mutableStateOf<ProfileDialogRequest?>(null) }
    var deleteProfileTarget by remember { mutableStateOf<ServerProfile?>(null) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.changeNotificationsEnabled(true)
        else vm.notice = "Разрешите уведомления для приложения в настройках Android"
    }
    LaunchedEffect(vm.connection) {
        if (vm.connection == ConnState.ONLINE) vm.refreshPing()
    }
    LaunchedEffect(Unit) {
        vm.updater.checkIfNeeded()
    }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item(key = "hdr") {
            ScreenTitle(title = "Настройки", subtitle = "Сервер, интерфейс и кэш")
        }
        item(key = "conn") {
            Column(modifier = Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Подключение")
                SectionCard {
                    Column {
                        Row(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            val (color, text) = when (vm.connection) {
                                ConnState.ONLINE -> AccentGreen to "Подключено"
                                ConnState.CONNECTING -> AccentAmber to "Подключение…"
                                ConnState.OFFLINE -> AccentRed to "Нет связи"
                                ConnState.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant to "Отключено"
                            }
                            Icon(if (vm.connection == ConnState.ONLINE) Icons.Rounded.CheckCircle else Icons.Rounded.Link, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text.uppercase(), style = MaterialTheme.typography.titleSmall, color = color, fontWeight = FontWeight.Bold)
                                Text(
                                    text = vm.settings.serverUrl.ifBlank { "адрес не задан" },
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { scope.launch { vm.connect() } }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Проверить подключение", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        InfoRow(label = "Пароль", value = if (vm.settings.password.isBlank()) "не задан" else "•".repeat(10))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        InfoRow(label = "Сервер", value = vm.serverInfo?.let { "OpenCode ${it.version} · ${it.hostname ?: "—"}" } ?: "—")
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        val pingSuffix = vm.pingMs?.let { " · (${it} мс)" } ?: ""
                        InfoRow(
                            label = "Сеть",
                            value = (if (vm.networkRemote) "Через интернет · фото сжимаются" else "Локальная · без сжатия") + pingSuffix,
                            valueColor = if (vm.networkRemote) AccentAmber else AccentGreen,
                        )
                        if (vm.connectionError != null) {
                            Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.Top) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AccentRed, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(vm.connectionError ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed)
                            }
                        }
                    }
                }
                val urls = vm.orderedServerUrls()
                if (urls.isNotEmpty()) {
                    SectionCard {
                        Column {
                            MonoEyebrow(
                                "Адреса сервера",
                                modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 2.dp),
                            )
                            Text(
                                "Показываются два рабочих адреса: локальный из текущей подсети устройства и внешняя ссылка.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 4.dp),
                            )
                            urls.forEachIndexed { i, u ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Language, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = u,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                                        color = if (u == vm.settings.serverUrl) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    IconButton(onClick = { copyText(context, u, "Адрес скопирован") }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Скопировать", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                                    }
                                }
                                if (i != urls.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = {
                            val active = vm.serverProfiles.firstOrNull { it.id == vm.activeProfileId }
                            profileDialog = if (active != null) {
                                ProfileDialogRequest(active.id, active.name, active.url, active.password)
                            } else {
                                ProfileDialogRequest(null, "", vm.settings.serverUrl, vm.settings.password)
                            }
                        },
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(modifier = Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Изменить подключение", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                    Surface(
                        onClick = { logoutOpen = true },
                        shape = RoundedCornerShape(6.dp),
                        color = AccentRed.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, AccentRed.copy(alpha = 0.3f)),
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Logout, contentDescription = "Отключиться", tint = AccentRed, modifier = Modifier.size(19.dp))
                        }
                    }
                }
                SectionCard {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MonoEyebrow(
                                "Профили серверов · ${vm.serverProfiles.size}",
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { profileDialog = ProfileDialogRequest(null, "", "", "") }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Добавить", maxLines = 1)
                            }
                        }
                        if (vm.serverProfiles.isEmpty()) {
                            Text(
                                "Профилей пока нет. Добавьте сервер, дайте ему название — потом можно будет переключаться между профилями одним нажатием.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        } else {
                            vm.serverProfiles.forEachIndexed { idx, p ->
                                val active = p.id == vm.activeProfileId
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        if (!active && vm.connection != ConnState.CONNECTING) vm.switchProfile(p.id)
                                    }.padding(start = 16.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Dot(color = if (active) AccentGreen else MaterialTheme.colorScheme.outline, size = 7.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            p.name + if (active) "  ·  АКТИВЕН" else "",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (active) AccentGreen else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            p.url,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(
                                        onClick = { profileDialog = ProfileDialogRequest(p.id, p.name, p.url, p.password) },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Изменить профиль", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { deleteProfileTarget = p }, modifier = Modifier.size(34.dp)) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Удалить профиль", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                    }
                                }
                                if (idx != vm.serverProfiles.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                            }
                            Text(
                                "Нажмите на профиль, чтобы переключиться. Карандаш меняет название, адрес и пароль.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }

        item(key = "appearance") {
            Column(modifier = Modifier.padding(horizontal = 12.dp).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Внешний вид")
                SectionCard {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Тема", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Spacer(Modifier.height(6.dp))
                        ThemeOptions.forEachIndexed { idx, option ->
                            ThemeRow(option, selected = vm.themeMode == option.key) { vm.changeThemeMode(option.key) }
                            if (idx != ThemeOptions.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 14.dp))
                            }
                        }
                    }
                }
                SectionCard {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Цвет акцента", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Spacer(Modifier.height(6.dp))
                        AccentOptions.forEachIndexed { idx, option ->
                            val preview = accentColorFor(option.key, vm.customAccent, LocalIsDark.current)
                            val subtitle = if (option.custom) "сейчас ${vm.customAccent.uppercase()}" else option.subtitle
                            AccentRow(
                                option = option,
                                preview = preview,
                                subtitle = subtitle,
                                selected = vm.accentKey == option.key,
                            ) {
                                if (option.custom) {
                                    vm.changeAccentKey("custom")
                                    showAccentPicker = true
                                } else {
                                    vm.changeAccentKey(option.key)
                                }
                            }
                            if (idx != AccentOptions.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 14.dp))
                            }
                        }
                    }
                }
            }
        }

        item(key = "models") {
            Column(modifier = Modifier.padding(horizontal = 12.dp).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Модели")
                SectionCard(onClick = { showHiddenModels = true }) {
                    Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Список моделей", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                            val total = vm.models.size
                            val hidden = vm.models.count { vm.isModelHidden(it) }
                            Text(
                                when {
                                    total == 0 -> "Модели ещё не загружены"
                                    hidden == 0 -> "Показываются все $total · выберите, какие скрыть"
                                    else -> "Скрыто $hidden из $total · нажмите, чтобы изменить"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        item(key = "background") {
            Column(modifier = Modifier.padding(horizontal = 12.dp).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Фоновая работа")
                SectionCard {
                    Column {
                        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Работать в фоне", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    "Сколько держать соединение с сервером после сворачивания приложения",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        SegmentedControl(
                            options = listOf(
                                "0" to "Выкл",
                                "15" to "15м",
                                "60" to "1ч",
                                "180" to "3ч",
                                "360" to "6ч",
                                "-1" to "∞",
                            ),
                            selected = vm.backgroundWorkMinutes.toString(),
                            onSelect = { vm.changeBackgroundWorkMinutes(it.toInt()) },
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        SettingSwitchRow(
                            title = "Обновлять чат в фоне",
                            subtitle = "Дописывать ответы и обновлять список сессий, пока приложение свёрнуто",
                            icon = Icons.Rounded.Refresh,
                            checked = vm.backgroundSyncChat,
                            onCheckedChange = { vm.changeBackgroundSyncChat(it) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        SettingSwitchRow(
                            title = "Уведомления о сессиях",
                            subtitle = "Когда бот закончил, упал, просит разрешение или задал вопрос",
                            icon = Icons.Rounded.Notifications,
                            checked = vm.notificationsEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= 33 &&
                                    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    vm.changeNotificationsEnabled(enabled)
                                }
                            },
                        )
                        if (vm.backgroundWorkMinutes != 0) {
                            Text(
                                "В фоне в шторке видно уведомление «OC V2 работает в фоне» — его можно остановить оттуда. На Android 15 система сама ограничивает фоновую работу 6 часами.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }

        item(key = "chat") {
            Column(modifier = Modifier.padding(horizontal = 12.dp).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Чат")
                SectionCard {
                    Column {
                        SettingSwitchRow(
                            title = "Показывать размышления",
                            subtitle = "Свёрнутый блок «Размышления» у ответов модели",
                            icon = Icons.Rounded.Psychology,
                            checked = vm.showReasoning,
                            onCheckedChange = { vm.changeShowReasoning(it) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showDefaultAgent = true }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val currentAgent = vm.defaultAgentId()
                            val accent = agentColor(currentAgent)
                            Icon(Icons.Rounded.SmartToy, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Агент по умолчанию", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    "Для новых чатов: ${vm.agentName(currentAgent)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = accent,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Выбрать агента", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.FormatSize, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Объём размышлений", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text("Заголовок блока THINKING: символы или токены (во время потока — оценка)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        SegmentedControl(
                            options = listOf("chars" to "Символы", "tokens" to "Токены"),
                            selected = vm.reasoningMetric,
                            onSelect = { vm.changeReasoningMetric(it) },
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 12.dp),
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        SettingSwitchRow(
                            title = "Раскрывать группы инструментов сразу",
                            subtitle = "По умолчанию вызовы и размышления свёрнуты в строку «Tools N · Thoughts M»",
                            icon = Icons.Rounded.AutoAwesome,
                            checked = vm.autoExpandTools,
                            onCheckedChange = { vm.changeAutoExpandTools(it) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        SettingSwitchRow(
                            title = "Отправка клавишей Enter",
                            subtitle = "Выключено — Enter переносит строку",
                            icon = Icons.Rounded.Settings,
                            checked = vm.sendOnEnter,
                            onCheckedChange = { vm.changeSendOnEnter(it) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        SettingSwitchRow(
                            title = "Голосовой ввод",
                            subtitle = "Кнопка микрофона в поле сообщения (запись и расшифровка речи)",
                            icon = Icons.Rounded.Mic,
                            checked = vm.voiceInputEnabled,
                            onCheckedChange = { vm.changeVoiceInputEnabled(it) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showVoiceProvider = true }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Распознавание речи", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    "Провайдер: ${vm.voiceProviderLabel}" + when {
                                        vm.voiceProvider == pro.opencode.mobile.data.VoiceProviders.TINYASR ->
                                            " · ${vm.tinyAsrLanguageLabel}" +
                                                if (vm.tinyAsrModelId in vm.tinyAsrDownloadedModels) "" else " · модель не скачана"
                                        vm.voiceProvider == pro.opencode.mobile.data.VoiceProviders.OPENCODE && vm.voiceModelLabel.isNotBlank() -> " · ${vm.voiceModelLabel}"
                                        vm.voiceProvider == pro.opencode.mobile.data.VoiceProviders.KIE && vm.kieVoiceModelLabel.isNotBlank() -> " · ${vm.kieVoiceModelLabel}"
                                        else -> ""
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Выбрать провайдера", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showTtsProvider = true }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Озвучка ответов", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    "Провайдер: ${vm.ttsProviderLabel}" + when {
                                        vm.ttsProvider == pro.opencode.mobile.data.TtsProviders.DEEPSEEK -> " · ${vm.ttsVoiceLabel}"
                                        vm.ttsProvider == pro.opencode.mobile.data.TtsProviders.OPENCODE && vm.ttsModelLabel.isNotBlank() -> " · ${vm.ttsModelLabel}"
                                        vm.ttsProvider == pro.opencode.mobile.data.TtsProviders.KIE -> " · ${vm.kieTtsModelLabel}"
                                        else -> ""
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Выбрать провайдера озвучки", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        SettingSwitchRow(
                            title = "Встроенный браузер",
                            subtitle = "Ссылки из ответов открываются внутри приложения",
                            icon = Icons.Rounded.Language,
                            checked = vm.builtinBrowser,
                            onCheckedChange = { vm.changeBuiltinBrowser(it) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.FormatSize, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Размер текста в чате", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text("Только сообщения, не интерфейс", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            listOf(0.9f to "Мелкий", 1.0f to "Обычный", 1.15f to "Крупный").forEach { (scale, label) ->
                                val on = kotlin.math.abs(vm.chatFontScale - scale) < 0.01f
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.clickable { vm.changeChatFontScale(scale) }.padding(horizontal = 6.dp, vertical = 6.dp),
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        SettingSwitchRow(
                            title = "Скрывать пустые проекты",
                            subtitle = "В списке проектов остаются только папки, где есть сессии",
                            icon = Icons.Rounded.FolderOpen,
                            checked = vm.hideEmptyProjects,
                            onCheckedChange = { vm.changeHideEmptyProjects(it) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Archive, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Автоархивация сессий", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    when (vm.autoArchiveDays) {
                                        0 -> "Выключено — сессии остаются в списке, пока вы не отправите их в архив вручную"
                                        else -> "В архив уходят сессии без активности дольше ${vm.autoArchiveDays} дн. · закреплённые и запущенные не трогаются"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        SegmentedControl(
                            options = listOf("0" to "Выкл", "3" to "3 дня", "7" to "7 дней", "30" to "30 дней"),
                            selected = vm.autoArchiveDays.toString(),
                            onSelect = { vm.changeAutoArchiveDays(it.toInt()) },
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 12.dp),
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Сколько ещё считать сессию активной после конца работы?", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    "Сессия остаётся в «Активных» ещё ${vm.activeLingerMinutes} мин. после завершения",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        SegmentedControl(
                            options = listOf("5" to "5 мин", "10" to "10 мин", "30" to "30 мин", "60" to "60 мин"),
                            selected = vm.activeLingerMinutes.toString(),
                            onSelect = { vm.changeActiveLingerMinutes(it.toInt()) },
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 12.dp),
                        )
                    }
                }
                SectionCard(onClick = { vm.browserUrl = "https://opencode.ai/docs" }) {
                    Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Открыть браузер", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                            Text("Документация OpenCode — проверить, как работает встроенный просмотр", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item(key = "plugins") {
            Column(modifier = Modifier.padding(horizontal = 12.dp).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Плагины")
                SectionCard(onClick = { showPluginHub = true }) {
                    Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Extension, contentDescription = null, tint = AccentViolet, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Каталог плагинов", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                            val installedCount = vm.installedPlugins.size
                            val sourceCount = vm.pluginSources.size
                            Text(
                                "Установлено $installedCount · источников $sourceCount · поиск и установка из репозиториев",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        item(key = "cache") {
            Column(modifier = Modifier.padding(horizontal = 12.dp).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Кэш и данные")
                SectionCard {
                    Column {
                        Row(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Локальный кэш", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text("Сессии, сообщения, модели и MCP — для мгновенного открытия", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(formatBytes(vm.cacheBytes), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { vm.refreshAll() }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Обновить данные")
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { clearOpen = true }) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = AccentRed, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Очистить кэш", color = AccentRed)
                            }
                        }
                    }
                }
            }
        }

        item(key = "updates") {
            Column(modifier = Modifier.padding(horizontal = 12.dp).padding(top = 14.dp)) {
                AppUpdateSection(vm)
            }
        }

        item(key = "about") {
            Column(modifier = Modifier.padding(horizontal = 12.dp).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("О приложении")
                SectionCard {
                    Column {
                        InfoRow(label = "Приложение", value = "OC V2 для Android")
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        InfoRow(label = "Версия", value = pro.opencode.mobile.BuildConfig.VERSION_NAME)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                        InfoRow(label = "API сервера", value = "OpenCode V2 · /api/*")
                    }
                }
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Пароль хранится в приватных настройках приложения на этом устройстве и передаётся только на указанный сервер. Кэш можно очистить в любой момент.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    profileDialog?.let { req ->
        ProfileEditorDialog(vm, req, onDismiss = { profileDialog = null })
    }
    deleteProfileTarget?.let { p ->
        val wasActive = p.id == vm.activeProfileId
        val hasOthers = vm.serverProfiles.any { it.id != p.id }
        AlertDialog(
            onDismissRequest = { deleteProfileTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Удалить профиль?") },
            text = {
                Text(
                    "«${p.name}» будет удалён с устройства." + when {
                        wasActive && hasOthers -> " Текущее подключение переключится на следующий профиль."
                        wasActive -> " Текущее подключение будет отключено."
                        else -> ""
                    }
                )
            },
            confirmButton = { TextButton(onClick = { vm.deleteProfile(p.id); deleteProfileTarget = null }) { Text("Удалить", color = AccentRed) } },
            dismissButton = { TextButton(onClick = { deleteProfileTarget = null }) { Text("Отмена") } },
        )
    }
    if (logoutOpen) {
        AlertDialog(
            onDismissRequest = { logoutOpen = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Отключиться от сервера?") },
            text = { Text("Адрес и пароль будут удалены с устройства. Кэш сессий останется, но без пароля его нельзя будет обновить.") },
            confirmButton = { TextButton(onClick = { logoutOpen = false; vm.disconnectServer() }) { Text("Отключиться", color = AccentRed) } },
            dismissButton = { TextButton(onClick = { logoutOpen = false }) { Text("Отмена") } },
        )
    }
    if (clearOpen) {
        AlertDialog(
            onDismissRequest = { clearOpen = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Очистить кэш?") },
            text = { Text("Сохранённые сессии, сообщения и списки моделей будут удалены с устройства и загрузятся заново с сервера.") },
            confirmButton = { TextButton(onClick = { clearOpen = false; vm.clearCache() }) { Text("Очистить", color = AccentRed) } },
            dismissButton = { TextButton(onClick = { clearOpen = false }) { Text("Отмена") } },
        )
    }
    if (showHiddenModels) {
        HiddenModelsSheet(vm, onDismiss = { showHiddenModels = false })
    }
    if (showVoiceProvider) {
        VoiceProviderSheet(vm, onDismiss = { showVoiceProvider = false })
    }
    if (showTtsProvider) {
        TtsProviderSheet(vm, onDismiss = { showTtsProvider = false })
    }
    if (showPluginHub) {
        PluginHubSheet(vm, onDismiss = { showPluginHub = false })
    }
    if (showDefaultAgent) {
        DefaultAgentSheet(vm, onDismiss = { showDefaultAgent = false })
    }
    if (showAccentPicker) {
        AccentPickerDialog(
            initialHex = vm.customAccent,
            onDismiss = { showAccentPicker = false },
            onConfirm = { hex ->
                vm.changeCustomAccent(hex)
                vm.changeAccentKey("custom")
                showAccentPicker = false
            },
        )
    }
}

@Composable
private fun ThemeRow(option: ThemeOption, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Swatch: background + signal bar; "system" is split dark/light.
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.size(width = 40.dp, height = 28.dp),
        ) {
            if (option.background == null) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f).fillMaxSize().background(Color(0xFF101113)))
                    Box(modifier = Modifier.weight(1f).fillMaxSize().background(Color(0xFFF4F0E7)))
                }
            } else {
                Box(modifier = Modifier.fillMaxSize().background(option.background)) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 6.dp, bottom = 6.dp)
                            .size(width = 16.dp, height = 3.dp)
                            .background(AccentAmber)
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(option.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            Text(option.subtitle.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "Выбрана", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun AccentRow(
    option: AccentOption,
    preview: Color,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.size(width = 40.dp, height = 28.dp),
        ) {
            Box(modifier = Modifier.fillMaxSize().background(preview))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(option.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            Text(subtitle.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "Выбран", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
        }
    }
}

private data class ProfileDialogRequest(
    val id: String?,
    val name: String,
    val url: String,
    val password: String,
)

@Composable
private fun ProfileEditorDialog(vm: AppViewModel, request: ProfileDialogRequest, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember(request) { mutableStateOf(request.name) }
    var url by remember(request) { mutableStateOf(request.url) }
    var password by remember(request) { mutableStateOf(request.password) }
    var show by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showScanner by remember { mutableStateOf(false) }
    var scanLoading by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<pro.opencode.mobile.net.DiscoveredServer>>(emptyList()) }
    var scanDone by remember { mutableStateOf(false) }
    val isEdit = request.id != null
    val activateOnSave = request.id == null || request.id == vm.activeProfileId

    fun handleQr(raw: String) {
        val data = parsePairQr(raw, url)
        if (data == null) {
            error = "Этот QR-код не похож на код подключения OpenCode"
            return
        }
        if (data.loopbackOnly || data.baseUrl == null) {
            error = "В QR локальный адрес компьютера (127.0.0.1). Укажите адрес сервера в поле выше и отсканируйте QR ещё раз."
            return
        }
        val base = data.baseUrl
        val candidates = data.baseUrls.ifEmpty { listOfNotNull(base) }
        if (base == null || candidates.isEmpty()) {
            error = "В QR локальный адрес компьютера (127.0.0.1). Укажите адрес сервера в поле выше и отсканируйте QR ещё раз."
            return
        }
        url = base
        error = null
        loading = true
        scope.launch {
            val tokenRes = when {
                !data.code.isNullOrBlank() -> vm.redeemPairToken(candidates, data.code)
                !data.password.isNullOrBlank() -> Result.success(PairRedeem(data.password, base))
                else -> Result.failure(Exception("В QR нет кода подключения"))
            }
            val redeemed = tokenRes.getOrNull()
            if (redeemed == null) {
                loading = false
                error = tokenRes.exceptionOrNull()?.message ?: "Не удалось подключиться по QR"
                return@launch
            }
            password = redeemed.token
            val saveUrls = if (!data.code.isNullOrBlank()) listOf(redeemed.baseUrl) else candidates
            val res = vm.saveProfile(request.id, name, saveUrls, redeemed.token, activateOnSave)
            loading = false
            res.onSuccess { onDismiss() }.onFailure { error = it.message ?: "Не удалось подключиться по QR" }
        }
    }

    if (showScanner) {
        QrScannerDialog(
            onResult = { text ->
                showScanner = false
                handleQr(text)
            },
            onDismiss = { showScanner = false },
        )
    }
    AlertDialog(
        onDismissRequest = { if (!loading) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(if (isEdit) "Профиль сервера" else "Новый профиль") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it; error = null },
                    label = { Text("Название профиля") }, singleLine = true,
                    placeholder = { Text("Домашний ПК, работа, ноутбук…") },
                    shape = RoundedCornerShape(6.dp), colors = fieldColors(), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url, onValueChange = { url = it; error = null },
                    label = { Text("Адрес сервера") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    shape = RoundedCornerShape(6.dp), colors = fieldColors(), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password, onValueChange = { password = it; error = null },
                    label = { Text("Пароль") }, singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(17.dp)) },
                    trailingIcon = {
                        IconButton(onClick = { show = !show }) {
                            Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "Показать", modifier = Modifier.size(17.dp))
                        }
                    },
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    shape = RoundedCornerShape(6.dp), colors = fieldColors(), modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { showScanner = true }, enabled = !loading, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("QR-код", maxLines = 1)
                    }
                    TextButton(
                        onClick = {
                            if (scanLoading) return@TextButton
                            scanLoading = true
                            scanDone = false
                            scope.launch {
                                found = runCatching { scanLocalServers(28894) }.getOrDefault(emptyList())
                                scanLoading = false
                                scanDone = true
                                if (found.isNotEmpty() && url.isBlank()) url = found.first().url
                            }
                        },
                        enabled = !scanLoading,
                    ) {
                        if (scanLoading) CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.8.dp)
                        else Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(if (scanLoading) "Ищем…" else "Найти в сети", maxLines = 1)
                    }
                }
                if (scanDone) {
                    if (found.isEmpty()) {
                        Text("Серверы OpenCode в локальной сети не найдены", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            found.forEach { s ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                                        .clickable { url = s.url; error = null }
                                        .padding(horizontal = 6.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Language, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "${s.url}  ·  ${s.latencyMs} мс",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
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
            Button(
                onClick = {
                    if (loading) return@Button
                    if (url.isBlank() || password.isBlank()) { error = "Заполните адрес и пароль"; return@Button }
                    loading = true
                    scope.launch {
                        val res = vm.saveProfile(request.id, name, url, password, activateOnSave)
                        loading = false
                        res.onSuccess { onDismiss() }.onFailure { error = it.message ?: "Не удалось сохранить профиль" }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
            ) {
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("Проверяем…")
                } else Text(if (isEdit) "Проверить и сохранить" else "Проверить и добавить")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !loading) { Text("Отмена") } },
    )
}
