package pro.opencode.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import pro.opencode.mobile.AppViewModel
import pro.opencode.mobile.data.SessionInfo
import pro.opencode.mobile.data.unreadOverviewSessions

/**
 * "Обзор обновлений": root sessions with an unread finished reply (server
 * `time.idle` newer than `time.viewed`), with the latest message as a preview.
 * Opening a session marks it viewed and removes it from this list.
 */
@Composable
fun OverviewScreen(vm: AppViewModel, onClose: () -> Unit) {
    var search by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    BackHandler(onBack = onClose)

    // Refresh previews on open, then poll while the screen is visible.
    LaunchedEffect(Unit) {
        vm.refreshOverview()
        while (true) {
            delay(5_000)
            now = System.currentTimeMillis()
            vm.refreshOverview()
        }
    }

    val activeRoots = vm.activeRootSessions
    val entries = remember(vm.sessions, activeRoots) {
        unreadOverviewSessions(vm.sessions, activeRoots)
    }
    val query = search.trim()
    val filtered = remember(entries, query, vm.overviewPreviews, vm.projects) {
        if (query.isBlank()) entries else entries.filter { s ->
            s.displayTitle.contains(query, true) ||
                vm.projectNameFor(s).contains(query, true) ||
                vm.overviewPreviews[s.id].orEmpty().contains(query, true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(start = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onClose,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Назад",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Обзор обновлений",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "НЕПРОЧИТАННЫЕ СООБЩЕНИЯ · ${entries.size}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (vm.overviewLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(4.dp))
            }
            IconButton(onClick = { vm.refreshSessionsOnly(); vm.refreshOverview(force = true) }) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "Обновить",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SearchField(
            value = search,
            onValueChange = { search = it },
            placeholder = "Поиск по непрочитанным",
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )

        if (filtered.isEmpty()) {
            if (entries.isEmpty() && !query.isBlank()) {
                EmptyState(
                    icon = Icons.Rounded.Layers,
                    title = "Ничего не найдено",
                    text = "Нет активных сессий, подходящих под запрос.",
                )
            } else if (entries.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.Layers,
                    title = "Нет непрочитанных сообщений",
                    text = "Здесь показываются сессии с новыми ответами, которые вы ещё не открыли. Прочитанные сессии из обзора уходят.",
                )
            } else {
                EmptyState(
                    icon = Icons.Rounded.Layers,
                    title = "Ничего не найдено",
                    text = "Попробуйте изменить запрос.",
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(filtered, key = { it.id }) { s ->
                    OverviewRow(
                        vm = vm,
                        session = s,
                        preview = vm.overviewPreviews[s.id],
                        running = s.id in activeRoots,
                        loading = vm.overviewLoading,
                        now = now,
                        onOpen = { vm.openSession(s.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewRow(
    vm: AppViewModel,
    session: SessionInfo,
    preview: String?,
    running: Boolean,
    loading: Boolean,
    now: Long,
    onOpen: () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(modifier = Modifier.padding(top = 6.dp)) {
                Dot(color = if (running) AccentAmber else AccentBlue, size = 7.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = session.displayTitle,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatShortRelativeTime(session.idle ?: session.updated, now),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (running) AccentAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = vm.projectNameFor(session).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (running) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "· РАБОТАЕТ",
                            style = MaterialTheme.typography.labelSmall,
                            color = AccentAmber,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
                if (!preview.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (preview == null && loading) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Загружаем последнее сообщение…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        maxLines = 1,
                    )
                }
            }
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(start = 18.dp, end = 14.dp),
        )
    }
}
