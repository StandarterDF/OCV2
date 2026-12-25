package pro.opencode.mobile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import okhttp3.WebSocket
import pro.opencode.mobile.data.AnsiTerminal

/**
 * One interactive PTY session on the computer. The transport lives in [AppViewModel]
 * and stays alive when [pro.opencode.mobile.ui.TerminalScreen] is left, so a running
 * terminal can be sent to the background and opened again later.
 */
class TerminalSession(
    val clientId: String,
    val directory: String,
    val started: Long = System.currentTimeMillis(),
) {
    var ptyId: String? = null
    var status: String by mutableStateOf("Запуск терминала…")
    var connected: Boolean by mutableStateOf(false)
    var exited: Boolean by mutableStateOf(false)
    /** Bumped on every output frame and screen clear so Compose re-renders [screen]. */
    var rev: Int by mutableIntStateOf(0)
    val screen = AnsiTerminal(cols = 120, rows = 40)

    internal var socket: WebSocket? = null
    internal var connecting = false
    @Volatile internal var generation = 0
    @Volatile internal var deleted = false
    internal val revPostPending = java.util.concurrent.atomic.AtomicBoolean(false)

    val failed: Boolean
        get() = status.startsWith("Ошибка") || status.startsWith("Соединение потеряно")
}
