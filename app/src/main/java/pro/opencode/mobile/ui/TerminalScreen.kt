package pro.opencode.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.collect
import pro.opencode.mobile.AppViewModel
import pro.opencode.mobile.TerminalSession

/**
 * Interactive terminal: renders a PTY session created on the computer (POST /api/pty)
 * and streams its output over the PTY WebSocket. The session itself is owned by
 * [AppViewModel], so leaving this screen via [onMinimize] keeps the process running
 * in the background, while [onStop] terminates the PTY (DELETE /api/pty/{id}).
 */
@Composable
fun TerminalScreen(
    vm: AppViewModel,
    session: TerminalSession,
    onMinimize: () -> Unit,
    onStop: () -> Unit,
) {
    BackHandler { onMinimize() }
    var screen by remember(session.clientId) { mutableStateOf("") }
    var input by remember(session.clientId) { mutableStateOf("") }
    var followOutput by remember(session.clientId) { mutableStateOf(true) }
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()

    val status = session.status
    val connected = session.connected
    val directory = session.directory

    LaunchedEffect(session.clientId, session.rev) {
        screen = session.screen.render()
    }
    // Follow new output only while the user stays near the bottom; scrolling up into history
    // must not be yanked back down (and repeated animated scrolls made output feel laggy).
    LaunchedEffect(vScroll) {
        snapshotFlow { Triple(vScroll.value, vScroll.maxValue, vScroll.isScrollInProgress) }.collect { (value, max, scrolling) ->
            if (max <= 0) return@collect
            if (scrolling) followOutput = value >= max - 32
        }
    }
    LaunchedEffect(screen) {
        if (!followOutput) return@LaunchedEffect
        withFrameNanos { }
        if (followOutput) vScroll.scrollTo(vScroll.maxValue)
    }

    fun sendRaw(s: String) {
        vm.sendTerminalInput(session, s)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(start = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onMinimize,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Свернуть терминал в фон",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Terminal, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Терминал", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                }
                Text(
                    status + (if (directory.isNotBlank()) " · " + compactPath(directory, 36) else ""),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                    color = if (connected) AccentGreen else if (session.failed) AccentRed else AccentAmber,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!connected && !session.exited && (session.failed || session.status == "Приостановлено")) {
                IconButton(onClick = { vm.retryTerminal(session) }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Повторить", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(4.dp))
            Surface(
                onClick = onStop,
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, AccentRed.copy(alpha = 0.5f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, tint = AccentRed, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("СТОП", style = MaterialTheme.typography.labelSmall, color = AccentRed, fontWeight = FontWeight.Bold)
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .verticalScroll(vScroll)
                .horizontalScroll(hScroll)
                .padding(10.dp),
        ) {
            if (screen.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!session.exited && !session.failed && status != "Приостановлено") {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = AccentAmber)
                    } else {
                        Icon(Icons.Rounded.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (connected) "Ожидание вывода…" else status,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                SelectionContainer {
                    Text(
                        text = screen,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono, fontSize = 11.sp, lineHeight = 15.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                placeholder = { Text("Команда…", style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono)) },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono, color = MaterialTheme.colorScheme.onSurface),
                shape = RoundedCornerShape(6.dp),
                colors = fieldColors(),
                modifier = Modifier.weight(1f),
            )
            Surface(
                onClick = {
                    if (input.isNotEmpty() || connected) {
                        sendRaw(input + "\r")
                        input = ""
                    }
                },
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("⏎", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                }
            }
            Surface(
                onClick = { sendRaw("\u0003") },
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("^C", style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = AccentRed, fontWeight = FontWeight.Bold)
                }
            }
            Surface(
                onClick = { sendRaw("\u001b[A") },
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("↑", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "PowerShell на ПК",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onMinimize) { Text("В фон", style = MaterialTheme.typography.labelSmall, color = AccentBlue) }
            TextButton(onClick = { vm.clearTerminalScreen(session) }) { Text("Очистить экран", style = MaterialTheme.typography.labelSmall) }
        }
    }
}
