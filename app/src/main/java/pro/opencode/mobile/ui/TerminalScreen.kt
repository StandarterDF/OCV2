package pro.opencode.mobile.ui

import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import pro.opencode.mobile.AppViewModel
import pro.opencode.mobile.data.AnsiTerminal

/**
 * Interactive terminal: creates a PTY on the computer (POST /api/pty), connects to its
 * WebSocket (/api/pty/{id}/connect with a single-use ticket) and renders the output through
 * the small ANSI screen buffer. Typed lines and control keys are sent as raw text frames.
 */
@Composable
fun TerminalScreen(vm: AppViewModel, directory: String, onClose: () -> Unit) {
    BackHandler { onClose() }
    val scope = rememberCoroutineScope()
    val terminal = remember(directory) { AnsiTerminal(cols = 120, rows = 40) }
    val main = remember { Handler(Looper.getMainLooper()) }
    var screen by remember(directory) { mutableStateOf("") }
    var status by remember(directory) { mutableStateOf("Запуск терминала…") }
    var connected by remember(directory) { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var socket by remember { mutableStateOf<WebSocket?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()

    DisposableEffect(directory, attempt) {
        var disposed = false
        var ptyIdLocal: String? = null
        val job = scope.launch {
            val started = withContext(Dispatchers.IO) {
                runCatching {
                    val created = vm.api.createPty(
                        command = "powershell.exe",
                        args = listOf("-NoLogo", "-NoProfile"),
                        cwd = directory.ifBlank { null },
                        title = "Терминал",
                    ) ?: error("PTY не создан")
                    if (disposed) return@runCatching null
                    val ticket = vm.api.ptyTicket(created.id)
                    if (ticket.isBlank()) {
                        vm.api.deletePty(created.id)
                        error("Сервер не выдал ticket для терминала")
                    }
                    val url = vm.api.ptySocketUrl(created.id, ticket) ?: error("Некорректный адрес WebSocket")
                    runCatching { vm.api.resizePty(created.id, 40, 120) }
                    created.id to url
                }
            }
            val pair = started.getOrNull()
            if (pair == null) {
                status = "Ошибка: " + (started.exceptionOrNull()?.message ?: "не удалось запустить терминал")
                return@launch
            }
            val (ptyId, url) = pair
            ptyIdLocal = ptyId
            val ws = vm.api.openWebSocket(url, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    main.post {
                        if (!disposed) {
                            status = "Подключено"
                            connected = true
                        }
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    main.post {
                        if (!disposed) {
                            terminal.feed(text)
                            tick++
                        }
                    }
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    // binary frames carry pty metadata (cursor marker), not screen output
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    main.post {
                        if (!disposed) {
                            status = "Сессия завершена"
                            connected = false
                        }
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    main.post {
                        if (!disposed) {
                            status = "Соединение потеряно: ${t.message ?: "ошибка сети"}"
                            connected = false
                        }
                    }
                }
            })
            socket = ws
        }
        onDispose {
            disposed = true
            job.cancel()
            val ws = socket
            socket = null
            runCatching { ws?.close(1000, "bye") }
            val pid = ptyIdLocal
            ptyIdLocal = null
            if (pid != null) {
                CoroutineScope(Dispatchers.IO).launch { vm.api.deletePty(pid) }
            }
        }
    }

    LaunchedEffect(tick) {
        screen = terminal.render()
    }
    // Follow new output only while the user stays near the bottom; scrolling up into history
    // must not be yanked back down (and repeated animated scrolls made output feel laggy).
    var followOutput by remember { mutableStateOf(true) }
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
    LaunchedEffect(status) {
        if (status.startsWith("Ошибка") || status.startsWith("Соединение")) connected = false
    }

    fun sendRaw(s: String) {
        val ws = socket
        if (ws != null && connected) ws.send(s) else vm.notice = "Терминал ещё не подключён"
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
                onClick = onClose,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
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
                    color = if (connected) AccentGreen else if (status.startsWith("Ошибка")) AccentRed else AccentAmber,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!connected && status.startsWith("Ошибка")) {
                IconButton(onClick = { attempt++ }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Повторить", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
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
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = AccentAmber)
                    Spacer(Modifier.width(8.dp))
                    Text("Ожидание вывода…", style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                "клавиатура ПК · PowerShell на компьютере",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = {
                terminal.clear()
                tick++
            }) { Text("Очистить экран", style = MaterialTheme.typography.labelSmall) }
        }
    }
}
