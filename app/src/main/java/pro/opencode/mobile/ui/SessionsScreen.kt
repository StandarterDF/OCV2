package pro.opencode.mobile.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pro.opencode.mobile.AppViewModel
import pro.opencode.mobile.ConnState
import pro.opencode.mobile.data.ProjectInfo
import pro.opencode.mobile.data.SessionInfo
import pro.opencode.mobile.data.unreadOverviewSessions

/** Underlined text tab used instead of pill chips. */
@Composable
fun FilterTab(text: String, active: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(2.dp))
            .clickable(onClick = onClick)
            .padding(top = 8.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
        )
        Spacer(Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(2.dp)
                .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
        )
    }
}

@Composable
fun SessionsScreen(vm: AppViewModel, onNewChat: (String?) -> Unit) {
    var search by remember { mutableStateOf("") }
    val filter = vm.sessionFilter
    var sort by remember { mutableStateOf("recent") }
    var sortMenu by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<SessionInfo?>(null) }
    var deleteTarget by remember { mutableStateOf<SessionInfo?>(null) }
    var showStats by remember { mutableStateOf(false) }
    var showAutomations by remember { mutableStateOf(false) }
    var showSavedPerms by remember { mutableStateOf(false) }
    var showProviders by remember { mutableStateOf(false) }
    var showBlobs by remember { mutableStateOf(false) }
    var showArtifacts by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val importContext = androidx.compose.ui.platform.LocalContext.current
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { importContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
                }
                if (text.isNullOrBlank()) vm.notice = "Не удалось прочитать файл" else vm.importSession(text)
            }
        }
    }
    var hits by remember { mutableStateOf<List<pro.opencode.mobile.data.MessageSearchHit>>(emptyList()) }
    val searchQuery = search.trim()
    androidx.compose.runtime.LaunchedEffect(searchQuery, vm.sessions) {
        hits = if (searchQuery.length >= 2) vm.searchMessages(searchQuery) else emptyList()
    }

    val filterProject = vm.projectFilter
    val filtered = remember(vm.sessions, vm.pinned, vm.activeRootSessions, vm.projects, search, filter, sort, filterProject) {
        val list = vm.sessions.filter { s ->
            // Subagent child sessions are never separate rows in the project list.
            if (s.parentID != null) return@filter false
            val matchesProject = filterProject == null || s.projectID == filterProject
            val matchesSearch = search.isBlank() ||
                s.title.contains(search, true) ||
                vm.projectNameFor(s).contains(search, true) ||
                s.locationDir.contains(search, true)
            val matchesTab = when (filter) {
                "active" -> vm.activeRootSessions.contains(s.id)
                "pinned" -> vm.pinned.contains(s.id)
                "archived" -> s.isArchived
                else -> !s.isArchived
            }
            matchesProject && matchesSearch && matchesTab
        }
        val sessionComparator = when (sort) {
            "oldest" -> compareBy<SessionInfo> { it.updated }
            "alpha" -> compareBy { it.title.lowercase() }
            else -> compareByDescending { it.updated }
        }
        val pinnedList = if (filter == "pinned") list.sortedWith(sessionComparator) else list.filter { vm.pinned.contains(it.id) }.sortedWith(sessionComparator)
        val rest = if (filter == "pinned") emptyList() else list.filter { !vm.pinned.contains(it.id) }
        val groups = rest.groupBy { it.projectID }.map { (pid, sessions) ->
            val project = vm.projects.firstOrNull { it.id == pid }
            Triple(project, sessions.sortedWith(sessionComparator), sessions.maxOfOrNull { it.updated } ?: 0L)
        }.sortedWith(
            when (sort) {
                "oldest" -> compareBy { it.third }
                "alpha" -> compareBy { (it.first?.name ?: "").lowercase() }
                else -> compareByDescending { it.third }
            }
        )
        Triple(pinnedList, groups, list)
    }
    val pinnedList = filtered.first
    val groups = filtered.second
    val totalFiltered = filtered.third.size
    val overviewCount = remember(vm.sessions, vm.activeRootSessions) {
        unreadOverviewSessions(vm.sessions, vm.activeRootSessions).size
    }
    val filterOrder = listOf("all", "active", "pinned", "archived")
    val swipeThreshold = with(androidx.compose.ui.platform.LocalDensity.current) { 64.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(filter, swipeThreshold) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragCancel = { total = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        total += dragAmount
                    },
                    onDragEnd = {
                        if (kotlin.math.abs(total) >= swipeThreshold) {
                            val idx = filterOrder.indexOf(filter).coerceAtLeast(0)
                            val next = if (total < 0) (idx + 1) % filterOrder.size
                            else (idx - 1 + filterOrder.size) % filterOrder.size
                            vm.changeSessionFilter(filterOrder[next])
                        }
                        total = 0f
                    },
                )
            },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 104.dp),
        ) {
            item(key = "header") {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BrandMark(size = 32.dp)
                        Spacer(Modifier.width(11.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text("OC", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
                                Spacer(Modifier.width(5.dp))
                                Text("V2", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 4.dp))
                            }
                            val (dotColor, statusText) = when (vm.connection) {
                                ConnState.ONLINE -> AccentGreen to "на связи · ${vm.serverInfo?.hostname ?: "сервер"}"
                                ConnState.CONNECTING -> AccentAmber to "подключение…"
                                ConnState.OFFLINE -> AccentRed to "нет связи · показан кэш"
                                ConnState.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant to "не подключено"
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Dot(color = dotColor, size = 6.dp)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    statusText.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (vm.activeRootSessions.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(top = 2.dp).clickable { vm.changeSessionFilter("active") },
                                ) {
                                    Dot(color = AccentAmber, size = 5.dp)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "РАБОТАЕТ ${vm.activeRootSessions.size} · ПОКАЗАТЬ".uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AccentAmber,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                        if (vm.dataRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                        }
                        IconButton(onClick = { vm.refreshAll() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Обновить", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        var moreMenu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { moreMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Ещё", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                DropdownMenuItem(text = { Text("Статистика") }, onClick = { moreMenu = false; showStats = true })
                                DropdownMenuItem(text = { Text("Автоматизации") }, onClick = { moreMenu = false; showAutomations = true })
                                DropdownMenuItem(text = { Text("Сохранённые разрешения") }, onClick = { moreMenu = false; showSavedPerms = true })
                                DropdownMenuItem(text = { Text("Провайдеры и интеграции") }, onClick = { moreMenu = false; showProviders = true })
                                DropdownMenuItem(text = { Text("Blob-файлы") }, onClick = { moreMenu = false; showBlobs = true })
                                DropdownMenuItem(text = { Text("Артефакты") }, onClick = { moreMenu = false; showArtifacts = true })
                                DropdownMenuItem(text = { Text("Импорт сессии") }, onClick = { moreMenu = false; importPicker.launch(arrayOf("application/json", "text/*")) })
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.openOverview() }
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Layers,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Обзор обновлений",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = overviewCount.toString(),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = Mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = "Открыть",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 18.dp, end = 14.dp))
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SearchField(value = search, onValueChange = { search = it }, placeholder = "Поиск сессий и проектов", modifier = Modifier.weight(1f))
                        Box {
                            IconButton(onClick = { sortMenu = true }) {
                                Icon(Icons.Rounded.Sort, contentDescription = "Сортировка", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                listOf("recent" to "Сначала новые", "oldest" to "Сначала старые", "alpha" to "По алфавиту").forEach { (k, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        trailingIcon = { if (sort == k) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp)) },
                                        onClick = { sort = k; sortMenu = false },
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterTab("Все", filter == "all") { vm.changeSessionFilter("all") }
                        FilterTab("Активные", filter == "active") { vm.changeSessionFilter("active") }
                        FilterTab("Закреплённые", filter == "pinned") { vm.changeSessionFilter("pinned") }
                        FilterTab("Архив", filter == "archived") { vm.changeSessionFilter("archived") }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (filterProject != null) {
                        val p = vm.projects.firstOrNull { it.id == filterProject }
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { vm.applyProjectFilter(null) }.padding(horizontal = 18.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("ПРОЕКТ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = (p?.name ?: shortPath(vm.sessions.firstOrNull { it.projectID == filterProject }?.locationDir ?: "выбранный")).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(Icons.Rounded.Close, contentDescription = "Сбросить фильтр", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    if (vm.connection == ConnState.OFFLINE) {
                        Row(
                            modifier = Modifier.fillMaxWidth().background(AccentRed.copy(alpha = 0.08f)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(modifier = Modifier.width(3.dp).height(52.dp).background(AccentRed))
                            Column(modifier = Modifier.weight(1f).padding(start = 12.dp, top = 8.dp, bottom = 8.dp)) {
                                Text("СЕРВЕР НЕДОСТУПЕН", style = MaterialTheme.typography.labelSmall, color = AccentRed, fontWeight = FontWeight.Bold)
                                Text(vm.connectionError ?: "Проверьте адрес и пароль", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            TextButton(onClick = { vm.connect() }) { Text("ПОВТОРИТЬ", style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }

            if (vm.sessions.isEmpty() && vm.dataRefreshing) {
                item(key = "loading") {
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 50.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(10.dp))
                        Text("ЗАГРУЖАЕМ СЕССИИ…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else if (totalFiltered == 0) {
                item(key = "empty") {
                    EmptyState(
                        icon = if (search.isNotBlank()) Icons.Rounded.Search else Icons.Rounded.ChatBubbleOutline,
                        title = when {
                            search.isNotBlank() -> "Ничего не найдено"
                            filter == "archived" -> "Архив пуст"
                            filter == "pinned" -> "Нет закреплённых сессий"
                            filter == "active" -> "Сейчас ничего не выполняется"
                            else -> "Пока нет сессий"
                        },
                        text = when {
                            search.isNotBlank() -> "Попробуйте изменить запрос или сбросить фильтр проекта."
                            filterProject != null -> "В этом проекте ещё нет сессий. Создайте новый чат."
                            else -> "Создайте новый чат — он появится здесь и будет сгруппирован по проекту."
                        },
                        actionLabel = if (filter == "all" || filter == "pinned") "Новый чат" else null,
                        onAction = { onNewChat(filterProject) },
                    )
                }
            }

            if (hits.isNotEmpty()) {
                item(key = "hdr_hits") {
                    MonoEyebrow(
                        text = "Сообщения · ${hits.size}",
                        modifier = Modifier.padding(start = 18.dp, top = 12.dp, bottom = 2.dp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                items(hits, key = { "hit_${it.sessionId}_${it.messageId}_${it.snippet.hashCode()}" }) { hit ->
                    Column(
                        modifier = Modifier.fillMaxWidth().clickable { vm.openSession(hit.sessionId) }.padding(horizontal = 18.dp, vertical = 9.dp),
                    ) {
                        Text(hit.title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(2.dp))
                        Text(hit.snippet, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 18.dp))
                }
            }

            if (pinnedList.isNotEmpty()) {
                item(key = "hdr_pinned") {
                    MonoEyebrow(
                        text = "Закреплённые · ${pinnedList.size}",
                        modifier = Modifier.padding(start = 18.dp, top = 16.dp, bottom = 4.dp),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                items(pinnedList, key = { "pin_${it.id}" }) { s ->
                    SessionLedgerRow(
                        vm = vm,
                        session = s,
                        showProject = true,
                        onOpen = { vm.openSession(s.id) },
                        onRename = { renameTarget = s },
                        onDelete = { deleteTarget = s },
                    )
                }
            }

            groups.forEach { (project, sessions, _) ->
                val pid = project?.id ?: sessions.firstOrNull()?.projectID ?: "unknown"
                val collapsed = vm.collapsedProjects.contains(pid)
                item(key = "grp_$pid") {
                    val name = project?.name ?: sessions.firstOrNull()?.let { vm.projectNameFor(it) } ?: "Без проекта"
                    val path = project?.canonical ?: sessions.firstOrNull()?.locationDir ?: ""
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.toggleProjectCollapsed(pid) }
                            .padding(start = 18.dp, end = 14.dp, top = 18.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.width(3.dp).height(17.dp).clip(RoundedCornerShape(1.dp)).background(colorFor(pid)))
                        Spacer(Modifier.width(9.dp))
                        Text(name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Spacer(Modifier.width(7.dp))
                        Text("[${sessions.size}]", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = shortPath(path, 2),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = if (collapsed) Icons.Rounded.ChevronRight else Icons.Rounded.ExpandMore,
                            contentDescription = if (collapsed) "Развернуть" else "Свернуть",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (!collapsed) {
                    items(sessions, key = { it.id }) { s ->
                        SessionLedgerRow(
                            vm = vm,
                            session = s,
                            showProject = false,
                            onOpen = { vm.openSession(s.id) },
                            onRename = { renameTarget = s },
                            onDelete = { deleteTarget = s },
                        )
                    }
                }
            }
        }

        Surface(
            onClick = { onNewChat(filterProject) },
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 16.dp),
        ) {
            Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(6.dp))
                Text("Новый чат", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showStats) StatsSheet(vm, onDismiss = { showStats = false })
    if (showAutomations) {
        val dir = vm.projects.firstOrNull { it.id == filterProject }?.canonical ?: ""
        AutomationsSheet(vm, dir, onDismiss = { showAutomations = false })
    }
    if (showSavedPerms) SavedPermissionsSheet(vm, onDismiss = { showSavedPerms = false })
    if (showProviders) {
        val dir = vm.projects.firstOrNull { it.id == filterProject }?.canonical ?: ""
        ProvidersSheet(vm, dir, onDismiss = { showProviders = false })
    }
    if (showBlobs) BlobsSheet(vm, null, onDismiss = { showBlobs = false })
    if (showArtifacts) {
        val dir = vm.projects.firstOrNull { it.id == filterProject }?.canonical ?: ""
        ArtifactsSheet(vm, dir, onDismiss = { showArtifacts = false })
    }
    renameTarget?.let { s ->
        RenameSessionDialog(vm, s.id, s.title, onDismiss = { renameTarget = null })
    }
    deleteTarget?.let { s ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Удалить сессию?") },
            text = { Text("«${s.displayTitle}» и вся её история будут удалены на сервере. Отменить это действие нельзя.") },
            confirmButton = { TextButton(onClick = { vm.deleteSession(s.id); deleteTarget = null }) { Text("Удалить", color = AccentRed) } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Отмена") } },
        )
    }
}

/** One row of the session ledger: timestamp gutter, title, mono meta, hairline. */
@Composable
private fun SessionLedgerRow(
    vm: AppViewModel,
    session: SessionInfo,
    showProject: Boolean,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val running = vm.activeRootSessions.contains(session.id)
    val pinned = vm.pinned.contains(session.id)
    val active = vm.currentSessionId == session.id
    var menu by remember { mutableStateOf(false) }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    when {
                        active -> MaterialTheme.colorScheme.surfaceContainerHigh
                        running -> MaterialTheme.colorScheme.surfaceContainerLow
                        else -> Color.Transparent
                    }
                )
                .clickable(onClick = onOpen)
                .padding(start = 18.dp, end = 2.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // left gutter: time + running signal
            Column(modifier = Modifier.width(58.dp).padding(top = 2.dp)) {
                Text(
                    text = formatLedgerTime(session.updated),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (running || active) AccentAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                if (running) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.width(6.dp).height(6.dp).background(AccentAmber))
                        Spacer(Modifier.width(4.dp))
                        Text("RUN", style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp), color = AccentAmber, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session.displayTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    session.model?.let { m ->
                        Text(
                            text = vm.modelName(m) + (m.variant?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    if (showProject) {
                        if (session.model != null) Text("  /  ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        Text(
                            text = vm.projectNameFor(session),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (pinned) {
                Icon(Icons.Rounded.PushPin, contentDescription = "Закреплена", tint = AccentAmber, modifier = Modifier.padding(top = 4.dp).size(13.dp))
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Действия", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    DropdownMenuItem(text = { Text("Открыть") }, leadingIcon = { Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null) }, onClick = { menu = false; onOpen() })
                    DropdownMenuItem(text = { Text("Переименовать") }, leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) }, onClick = { menu = false; onRename() })
                    DropdownMenuItem(
                        text = { Text(if (pinned) "Открепить" else "Закрепить") },
                        leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                        onClick = { menu = false; vm.togglePin(session.id) },
                    )
                    DropdownMenuItem(
                        text = { Text(if (session.isArchived) "Из архива" else "В архив") },
                        leadingIcon = { Icon(Icons.Rounded.Archive, contentDescription = null) },
                        onClick = { menu = false; vm.setArchived(session.id, !session.isArchived) },
                    )
                    DropdownMenuItem(text = { Text("Ответвление") }, leadingIcon = { Icon(Icons.Rounded.CallSplit, contentDescription = null) }, onClick = { menu = false; vm.forkSession(session.id) })
                    DropdownMenuItem(text = { Text("Сжать сессию") }, leadingIcon = { Icon(Icons.Rounded.Compress, contentDescription = null) }, onClick = { menu = false; vm.compactSession(session.id) })
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("Удалить", color = AccentRed) }, leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = AccentRed) }, onClick = { menu = false; onDelete() })
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 18.dp, end = 14.dp))
    }
}

// ---------------------------------------------------------------------------
// Projects tab (ledger of folders)
// ---------------------------------------------------------------------------

@Composable
fun ProjectsScreen(vm: AppViewModel, onOpenChats: () -> Unit, onNewChat: (String) -> Unit) {
    var search by remember { mutableStateOf("") }
    var pluginsProject by remember { mutableStateOf<ProjectInfo?>(null) }
    var deleteProject by remember { mutableStateOf<ProjectInfo?>(null) }
    var showHidden by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var showAutomations by remember { mutableStateOf(false) }
    var showSavedPerms by remember { mutableStateOf(false) }
    var showProviders by remember { mutableStateOf(false) }
    var showBlobs by remember { mutableStateOf(false) }
    var showArtifacts by remember { mutableStateOf(false) }
    val hiddenCount = remember(vm.projects, vm.hiddenProjects, vm.removedProjects) {
        vm.projects.count { it.id !in vm.removedProjects && it.id in vm.hiddenProjects }
    }
    val projects = remember(
        vm.projects, vm.sessions, vm.activeRootSessions, search, vm.hideEmptyProjects,
        vm.favoriteProjects, vm.hiddenProjects, vm.removedProjects, showHidden,
    ) {
        vm.projects
            .filter { it.id !in vm.removedProjects }
            .filter { showHidden || it.id !in vm.hiddenProjects }
            .filter { search.isBlank() || it.name.contains(search, true) || it.canonical.contains(search, true) }
            .filter { !vm.hideEmptyProjects || vm.sessions.any { s -> s.projectID == it.id } }
            .sortedWith(compareByDescending<ProjectInfo> { it.id in vm.favoriteProjects }.thenByDescending { maxOf(it.active, it.updated) })
    }
    val projectCount = remember(vm.projects, vm.hiddenProjects, vm.removedProjects, showHidden) {
        vm.projects.count { it.id !in vm.removedProjects && (showHidden || it.id !in vm.hiddenProjects) }
    }
    val activeRoots = vm.activeRootSessions
    // Per-project counters are computed once instead of filtering all sessions inside every row.
    data class ProjectSessionStats(val count: Int, val running: Int, val last: Long)
    val sessionStats = remember(vm.sessions, activeRoots) {
        val stats = HashMap<String, ProjectSessionStats>()
        val count = HashMap<String, Int>()
        val running = HashMap<String, Int>()
        val last = HashMap<String, Long>()
        for (s in vm.sessions) {
            if (s.parentID != null) continue
            val pid = s.projectID
            count[pid] = (count[pid] ?: 0) + 1
            if (s.id in activeRoots) running[pid] = (running[pid] ?: 0) + 1
            if (s.updated > (last[pid] ?: 0L)) last[pid] = s.updated
        }
        for ((pid, n) in count) {
            stats[pid] = ProjectSessionStats(n, running[pid] ?: 0, last[pid] ?: 0L)
        }
        stats
    }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item(key = "hdr") {
            Column {
                ScreenTitle(
                    title = "Проекты",
                    subtitle = "$projectCount проектов · ${vm.sessions.size} сессий",
                    actions = {
                        if (vm.dataRefreshing) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                        var pMenu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { pMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Ещё", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            DropdownMenu(expanded = pMenu, onDismissRequest = { pMenu = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                DropdownMenuItem(
                                    text = { Text(if (showHidden) "Скрыть скрытые проекты" else if (hiddenCount > 0) "Показать скрытые ($hiddenCount)" else "Показать скрытые") },
                                    enabled = hiddenCount > 0 || showHidden,
                                    onClick = { pMenu = false; showHidden = !showHidden },
                                )
                                DropdownMenuItem(text = { Text(if (vm.hideEmptyProjects) "Показать пустые проекты" else "Скрыть пустые проекты") }, onClick = { pMenu = false; vm.changeHideEmptyProjects(!vm.hideEmptyProjects) })
                                DropdownMenuItem(text = { Text("Статистика") }, onClick = { pMenu = false; showStats = true })
                                DropdownMenuItem(text = { Text("Автоматизации") }, onClick = { pMenu = false; showAutomations = true })
                                DropdownMenuItem(text = { Text("Сохранённые разрешения") }, onClick = { pMenu = false; showSavedPerms = true })
                                DropdownMenuItem(text = { Text("Провайдеры и интеграции") }, onClick = { pMenu = false; showProviders = true })
                                DropdownMenuItem(text = { Text("Blob-файлы") }, onClick = { pMenu = false; showBlobs = true })
                                DropdownMenuItem(text = { Text("Артефакты") }, onClick = { pMenu = false; showArtifacts = true })
                            }
                        }
                        IconButton(onClick = { vm.refreshAll() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Обновить", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                )
                SearchField(value = search, onValueChange = { search = it }, placeholder = "Поиск проектов")
                Spacer(Modifier.height(6.dp))
            }
        }
        if (projects.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = Icons.Rounded.FolderOpen,
                    title = if (search.isBlank()) "Проектов пока нет" else "Ничего не найдено",
                    text = if (search.isBlank()) "Проекты появляются здесь, как только вы откроете сессию в папке на компьютере." else "Попробуйте другой запрос.",
                )
            }
        }
        items(projects, key = { it.id }) { p ->
            val stat = sessionStats[p.id] ?: ProjectSessionStats(0, 0, 0L)
            val running = stat.running
            val last = stat.last.takeIf { it > 0 } ?: maxOf(p.active, p.updated)
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { vm.applyProjectFilter(p.id); onOpenChats() }.padding(start = 18.dp, end = 8.dp, top = 13.dp, bottom = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.width(3.dp).height(38.dp).clip(RoundedCornerShape(1.dp)).background(colorFor(p.id)))
                    Spacer(Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            if (running > 0) {
                                Spacer(Modifier.width(8.dp))
                                Text("● $running", style = MaterialTheme.typography.labelSmall, color = AccentAmber, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(compactPath(p.canonical, 52), style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${stat.count} СЕССИЙ · ${formatRelativeTime(last).uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        )
                    }
                    Box(
                        modifier = Modifier.size(32.dp).clip(RoundedCornerShape(4.dp)).clickable { vm.toggleFavoriteProject(p.id) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (p.id in vm.favoriteProjects) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = if (p.id in vm.favoriteProjects) "Убрать из избранного" else "В избранное",
                            tint = if (p.id in vm.favoriteProjects) AccentAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Surface(
                        onClick = { pluginsProject = p },
                        shape = RoundedCornerShape(4.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.size(32.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Extension, contentDescription = "Плагины проекта", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    val hidden = p.id in vm.hiddenProjects
                    Surface(
                        onClick = { vm.toggleProjectHidden(p.id) },
                        shape = RoundedCornerShape(4.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.size(32.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (hidden) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                contentDescription = if (hidden) "Показать проект" else "Скрыть проект",
                                tint = if (hidden) AccentAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        onClick = { deleteProject = p },
                        shape = RoundedCornerShape(4.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, AccentRed.copy(alpha = 0.45f)),
                        modifier = Modifier.size(32.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Удалить проект", tint = AccentRed, modifier = Modifier.size(17.dp))
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 18.dp, end = 14.dp))
            }
        }
    }
    deleteProject?.let { p ->
        val sessionCount = vm.sessions.count { it.projectID == p.id }
        AlertDialog(
            onDismissRequest = { deleteProject = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Удалить проект?") },
            text = {
                Text(
                    "«${p.name}»" +
                        (if (sessionCount > 0) " и его сессии ($sessionCount)" else " и его сессии") +
                        " будут удалены с сервера. Папка на компьютере не удаляется. Отменить это действие нельзя.",
                )
            },
            confirmButton = {
                TextButton(onClick = { val target = p; deleteProject = null; vm.deleteProject(target) }) {
                    Text("Удалить", color = AccentRed)
                }
            },
            dismissButton = { TextButton(onClick = { deleteProject = null }) { Text("Отмена") } },
        )
    }
    pluginsProject?.let { p ->
        PluginsSheet(
            vm = vm,
            projectKey = p.id,
            projectLabel = p.name + " · " + compactPath(p.canonical, 60),
            onDismiss = { pluginsProject = null },
        )
    }
    if (showStats) StatsSheet(vm, onDismiss = { showStats = false })
    if (showAutomations) AutomationsSheet(vm, "", onDismiss = { showAutomations = false })
    if (showProviders) ProvidersSheet(vm, "", onDismiss = { showProviders = false })
    if (showBlobs) BlobsSheet(vm, null, onDismiss = { showBlobs = false })
    if (showArtifacts) ArtifactsSheet(vm, "", onDismiss = { showArtifacts = false })
    if (showSavedPerms) SavedPermissionsSheet(vm, onDismiss = { showSavedPerms = false })
}
