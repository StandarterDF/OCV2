package pro.opencode.mobile

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Base64
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collect
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import pro.opencode.mobile.data.AttachmentInfo
import pro.opencode.mobile.data.AgentInfo
import pro.opencode.mobile.data.AppPlugin
import pro.opencode.mobile.data.CacheDb
import pro.opencode.mobile.data.CatalogPlugin
import pro.opencode.mobile.data.CommandInfo
import pro.opencode.mobile.data.ContentPart
import pro.opencode.mobile.data.ContextUsage
import pro.opencode.mobile.data.FileDiff
import pro.opencode.mobile.data.FormInfo
import pro.opencode.mobile.data.InboxItem
import pro.opencode.mobile.data.KieVoiceModel
import pro.opencode.mobile.data.LocalSites
import pro.opencode.mobile.data.LocalMedia
import pro.opencode.mobile.data.MessageMedia
import pro.opencode.mobile.data.MessageSearchHit
import pro.opencode.mobile.data.McpServer
import pro.opencode.mobile.data.ModelInfo
import pro.opencode.mobile.data.ModelRef
import pro.opencode.mobile.data.PermissionRequestInfo
import pro.opencode.mobile.data.PluginSource
import pro.opencode.mobile.data.ProjectInfo
import pro.opencode.mobile.data.SavedPermission
import pro.opencode.mobile.data.ServerInfo
import pro.opencode.mobile.data.ServerProfile
import pro.opencode.mobile.data.SessionInfo
import pro.opencode.mobile.data.RunningShell
import pro.opencode.mobile.data.SettingsStore
import pro.opencode.mobile.data.SkillInfo
import pro.opencode.mobile.data.TokenUsage
import pro.opencode.mobile.data.UiMessage
import pro.opencode.mobile.data.activeRootSessions as resolveActiveRootSessions
import pro.opencode.mobile.data.sessionTreeHasActive
import pro.opencode.mobile.data.sessionTreeRoot
import pro.opencode.mobile.data.autoFormAnswer
import pro.opencode.mobile.data.currentDeviceIpv4
import pro.opencode.mobile.data.gatewayCandidates
import pro.opencode.mobile.data.ipv4HostOfUrl
import pro.opencode.mobile.data.isPrivateIpv4
import pro.opencode.mobile.data.normalizeGatewayUrl
import pro.opencode.mobile.data.parseIpv4
import pro.opencode.mobile.data.primaryGateways
import pro.opencode.mobile.data.subnet24
import pro.opencode.mobile.data.unreadOverviewSessions
import pro.opencode.mobile.data.agentsToJson
import pro.opencode.mobile.data.overviewPreviewFromRaw
import pro.opencode.mobile.data.sessionsToAutoArchive
import pro.opencode.mobile.data.applyPluginAlias
import pro.opencode.mobile.data.commandsToJson
import pro.opencode.mobile.data.defaultSourceName
import pro.opencode.mobile.data.jsonEquivalent
import pro.opencode.mobile.data.normalizePluginSourceUrl
import pro.opencode.mobile.data.resolvePluginSource
import pro.opencode.mobile.data.estimateCost
import pro.opencode.mobile.data.mcpToJson
import pro.opencode.mobile.data.modelsToJson
import pro.opencode.mobile.data.parseCachedAgents
import pro.opencode.mobile.data.parseCachedCommands
import pro.opencode.mobile.data.parseCachedMcp
import pro.opencode.mobile.data.parseCachedModels
import pro.opencode.mobile.data.parseCachedProjects
import pro.opencode.mobile.data.parseCachedSessions
import pro.opencode.mobile.data.parseCachedSkills
import pro.opencode.mobile.data.parseFormInfo
import pro.opencode.mobile.data.parseMessage
import pro.opencode.mobile.data.parseMessages
import pro.opencode.mobile.data.parsePlugins
import pro.opencode.mobile.data.pluginsToJson
import pro.opencode.mobile.data.projectsToJson
import pro.opencode.mobile.data.sessionsToJson
import pro.opencode.mobile.data.skillsToJson
import pro.opencode.mobile.data.toJson
import pro.opencode.mobile.data.toolContentText
import pro.opencode.mobile.data.visibleModels
import pro.opencode.mobile.ui.AccentKeys
import pro.opencode.mobile.ui.SubagentStats
import pro.opencode.mobile.ui.countSubagentStats
import pro.opencode.mobile.ui.normalizeAccentHex
import pro.opencode.mobile.net.ApiClient
import pro.opencode.mobile.net.ApiException
import pro.opencode.mobile.net.PluginHubClient
import pro.opencode.mobile.net.normalizeServerUrl
import java.io.IOException

/** Pairing code redeemed on a working gateway of the server. */
data class PairRedeem(val token: String, val baseUrl: String)

private data class CacheSnapshot(
    val sessions: List<SessionInfo>?,
    val projects: List<ProjectInfo>?,
    val active: Set<String>?,
    val models: List<ModelInfo>?,
    val modelsDir: String?,
    val agents: List<AgentInfo>?,
    val skills: List<SkillInfo>?,
    val commands: List<CommandInfo>?,
    val defaultModel: ModelInfo?,
    val bytes: Long,
)

private data class CachedContext(
    val models: List<ModelInfo>?,
    val agents: List<AgentInfo>?,
    val skills: List<SkillInfo>?,
    val commands: List<CommandInfo>?,
)

private data class HistoryPage(
    val messages: List<UiMessage>,
    val next: String?,
    val hasMore: Boolean,
    /** New cache size, or null when the cached transcript was already up to date. */
    val cacheBytes: Long? = null,
    /** Raw transcript kept in memory so the next reconcile can skip cache reads/writes. */
    val cacheState: TranscriptCacheState? = null,
)

private data class CachedHistory(
    val messages: List<UiMessage>,
    val next: String?,
    val hasMore: Boolean,
)

private data class CachedRawMessage(
    val obj: JSONObject,
    val id: String,
    val fingerprint: Long,
)

private data class TranscriptCacheState(
    val sessionId: String,
    val messages: List<CachedRawMessage>,
    val next: String?,
    val hasMore: Boolean,
)

private data class ToolPatchKey(val msgId: String, val callId: String)

private class PendingToolPatch {
    var hasMetadata: Boolean = false
    var metadata: JSONObject? = null
    var hasOutput: Boolean = false
    var output: String = ""
}

private const val SHELL_POLL_LIMIT = 200_000
private const val SHELL_TAIL_MAX = 120_000
private const val SUBAGENT_STATS_TTL_MS = 2_500L
/** Bounds for first-load/older-page history fetching so image-heavy chats never pull tens of MB. */
private const val HISTORY_PAGE_LIMIT = 20
private const val HISTORY_MAX_TOTAL_CHARS = 3_000_000

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val settings = SettingsStore(app)
    val cache = CacheDb(app)
    val api = ApiClient({ settings.serverUrl }, { settings.password })
    val relay = pro.opencode.mobile.net.LocalRelay(api)
    val pluginStore = pro.opencode.mobile.data.PluginStore(app)
    val pluginHub = PluginHubClient()
    val updater = pro.opencode.mobile.util.AppUpdater(app)
    val appContext: Application get() = getApplication()

    /** Single-threaded dispatcher for cache writes: keeps their order and offloads disk/JSON work from the UI thread. */
    private val cacheDispatcher = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "ocv2-cache").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    /** Single background thread for ANSI terminal frame parsing (keeps main free of frame work). */
    private val terminalWorkExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "ocv2-terminal").apply { isDaemon = true }
    }

    // ---- connection --------------------------------------------------------
    var configured by mutableStateOf(settings.isConfigured)
        private set
    var connection by mutableStateOf(ConnState.DISCONNECTED)
        private set
    var connectionError by mutableStateOf<String?>(null)
        private set
    var serverInfo by mutableStateOf<ServerInfo?>(null)
        private set
    /** Round-trip time to the server in milliseconds (measured via GET /api/info). */
    var pingMs by mutableStateOf<Long?>(null)
        private set

    // ---- collections -------------------------------------------------------
    var sessions by mutableStateOf<List<SessionInfo>>(emptyList())
        private set
    var projects by mutableStateOf<List<ProjectInfo>>(emptyList())
        private set
    var activeSessions by mutableStateOf<Set<String>>(emptySet())
        private set
    /** Child subagent session id -> its parent session id, learned from SSE and API lookups. */
    var sessionParents by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    private val sessionParentChecked = HashSet<String>()

    /** A session shell/terminal job that is running right now (from SSE, tools or loaded shell messages). */
    private var runningShellList by mutableStateOf<List<RunningShell>>(emptyList())
    val runningShells: List<RunningShell>
        get() = runningShellList
    /** Live output of tracked background shells, keyed by shell id (read by the shells sheet only). */
    private var shellOutputsMap by mutableStateOf<Map<String, String>>(emptyMap())
    val backgroundShellOutputs: Map<String, String>
        get() = shellOutputsMap
    private val bgShellJobs = HashMap<String, Job>()
    private val shellIdInText = Regex("shell ID:\\s*(sh_[A-Za-z0-9]+)")

    private var shellActiveSource: List<RunningShell>? = null
    private var shellActiveCache: Set<String> = emptySet()
    private val shellActiveSessions: Set<String>
        get() {
            val list = runningShellList
            if (list !== shellActiveSource) {
                shellActiveSource = list
                shellActiveCache = list.asSequence().map { it.sessionId }.toSet()
            }
            return shellActiveCache
        }

    private fun resolveSessionDir(sessionId: String): String {
        if (sessionId.isBlank()) return ""
        currentSession?.takeIf { it.id == sessionId }?.locationDir?.takeIf { it.isNotBlank() }?.let { return it }
        sessions.firstOrNull { it.id == sessionId }?.locationDir?.takeIf { it.isNotBlank() }?.let { return it }
        return currentSession?.locationDir.orEmpty()
    }

    private fun upsertRunningShell(entry: RunningShell) {
        if (entry.sessionId.isBlank()) return
        val shellId = entry.shellId.ifBlank { "shell" }
        val normalized = if (entry.shellId.isBlank()) entry.copy(shellId = shellId) else entry
        val existing = runningShellList.indexOfFirst { it.sessionId == normalized.sessionId && it.shellId == normalized.shellId }
        if (existing >= 0) {
            val cur = runningShellList[existing]
            val merged = cur.copy(
                command = normalized.command.ifBlank { cur.command },
                started = if (normalized.started > 0) normalized.started else cur.started,
                cwd = normalized.cwd.ifBlank { cur.cwd },
            )
            if (merged == cur) return
            runningShellList = runningShellList.toMutableList().also { it[existing] = merged }
        } else {
            runningShellList = runningShellList + normalized
        }
    }

    private fun stopBackgroundShellTracking(shellId: String) {
        bgShellJobs.remove(shellId)?.cancel()
    }

    private fun removeRunningShell(sessionId: String, shellId: String) {
        if (sessionId.isBlank()) return
        val removed = ArrayList<RunningShell>()
        val next = runningShellList.filterNot {
            val match = it.sessionId == sessionId && (shellId.isBlank() || it.shellId == shellId)
            if (match) removed.add(it)
            match
        }
        if (next.size != runningShellList.size) {
            runningShellList = next
            var outputs = shellOutputsMap
            for (r in removed) {
                stopBackgroundShellTracking(r.shellId)
                if (next.none { it.shellId == r.shellId }) outputs = outputs - r.shellId
            }
            if (outputs !== shellOutputsMap) shellOutputsMap = outputs
        }
    }

    private fun removeRunningShellById(shellId: String): String? {
        if (shellId.isBlank()) return null
        val match = runningShellList.firstOrNull { it.shellId == shellId } ?: return null
        removeRunningShell(match.sessionId, shellId)
        return match.sessionId
    }

    private fun onShellStarted(sessionId: String, shell: JSONObject?) {
        if (sessionId.isBlank()) return
        val shellId = shell?.optString("id").orEmpty()
        if (shellId.isBlank()) return
        val time = shell?.optJSONObject("time")
        val started = time?.optLong("started", System.currentTimeMillis()) ?: System.currentTimeMillis()
        val entry = RunningShell(
            sessionId = sessionId,
            shellId = shellId,
            command = shell?.optString("command").orEmpty(),
            started = started,
            cwd = shell?.optString("cwd").orEmpty().ifBlank { resolveSessionDir(sessionId) },
        )
        upsertRunningShell(entry)
        ensureBackgroundShellTracking(entry)
    }

    private fun onShellEnded(sessionId: String, shellId: String) {
        removeRunningShell(sessionId, shellId)
    }

    /** Polls status/output of a background shell, keeping its live output and removing it on exit. */
    private fun ensureBackgroundShellTracking(entry: RunningShell) {
        val shellId = entry.shellId
        if (shellId.isBlank() || shellId == "shell") return
        if (bgShellJobs[shellId]?.isActive == true) return
        bgShellJobs[shellId] = viewModelScope.launch {
            var failures = 0
            var byteCursor = 0L
            val outBuf = StringBuilder()
            while (isActive) {
                if (!appInForeground) {
                    delay(1500)
                    continue
                }
                val cur = runningShellList.firstOrNull { it.shellId == shellId } ?: break
                val dir = cur.cwd.ifBlank { resolveSessionDir(cur.sessionId) }
                val queryDir = dir.ifBlank { null }
                val info = withContext(Dispatchers.IO) {
                    runCatching { api.getShell(shellId, queryDir) }.getOrNull()
                }
                if (info == null) {
                    failures++
                    if (failures >= 3) {
                        val sid = cur.sessionId
                        removeRunningShell(sid, shellId)
                        if (sid == currentSessionId) scheduleChatReconcile(sid, 250)
                        break
                    }
                    delay(1200)
                    continue
                }
                failures = 0
                if (info.status != "running") {
                    val sid = cur.sessionId
                    removeRunningShell(sid, shellId)
                    if (sid == currentSessionId) scheduleChatReconcile(sid, 250)
                    if (appInForeground) scheduleSessionsRefresh(300)
                    break
                }
                val page = withContext(Dispatchers.IO) {
                    runCatching { api.getShellOutput(shellId, cursor = byteCursor, limit = SHELL_TAIL_MAX, dir = queryDir) }.getOrNull()
                }
                if (page != null) {
                    if (page.size < byteCursor) {
                        byteCursor = 0L
                        outBuf.setLength(0)
                        continue
                    }
                    if (page.cursor > byteCursor) byteCursor = page.cursor
                    if (page.output.isNotEmpty()) {
                        outBuf.append(page.output)
                        if (outBuf.length > SHELL_TAIL_MAX) outBuf.delete(0, outBuf.length - SHELL_TAIL_MAX)
                        val tail = outBuf.toString()
                        if (shellOutputsMap[shellId] != tail) shellOutputsMap = shellOutputsMap + (shellId to tail)
                    }
                }
                delay(900)
            }
            if (isActive) bgShellJobs.remove(shellId)
        }
    }

    private fun reconcileShellMessages(sessionId: String, msgs: List<UiMessage>, dir: String = "") {
        if (sessionId.isBlank()) return
        val effectiveDir = dir.ifBlank { resolveSessionDir(sessionId) }

        // Finished background shells come back as synthetic <background-result kind="shell"> messages.
        val finishedIds = HashSet<String>()
        for (m in msgs) {
            if (m.type != "user" && m.type != "synthetic") continue
            if (!m.text.trimStart().startsWith("<background-result")) continue
            val bg = pro.opencode.mobile.ui.parseBackgroundResult(m.text) ?: continue
            if (!bg.kind.equals("shell", ignoreCase = true)) continue
            val id = bg.id?.trim().orEmpty()
            if (id.isBlank()) continue
            val st = bg.state?.lowercase()
            val running = st == "running" || st == "pending" || st == "in_progress"
            if (running) {
                val entry = RunningShell(sessionId, id, bg.command.orEmpty(), m.created.takeIf { it > 0 } ?: System.currentTimeMillis(), effectiveDir)
                upsertRunningShell(entry)
                ensureBackgroundShellTracking(entry)
            } else {
                finishedIds.add(id)
            }
        }
        finishedIds.forEach { removeRunningShellById(it) }

        for (m in msgs) {
            if (m.type != "shell") continue
            val shellId = m.shellID.ifBlank { m.id }
            if (shellId in finishedIds) continue
            if (m.status == "running") {
                val entry = RunningShell(sessionId, shellId, m.text, m.created, effectiveDir)
                upsertRunningShell(entry)
                ensureBackgroundShellTracking(entry)
            } else {
                removeRunningShell(sessionId, shellId)
            }
        }
        // Shell tool calls that are running or were moved to the background while still executing.
        for (m in msgs) {
            if (m.type != "assistant") continue
            for (p in m.content) {
                if (p !is ContentPart.Tool || !isShellToolName(p.name)) continue
                val shellId = shellIdOf(p) ?: continue
                if (shellId in finishedIds) {
                    removeRunningShell(sessionId, shellId)
                    continue
                }
                val out = p.output
                val background = out.contains("moved to the background", ignoreCase = true) ||
                    out.contains("You will be notified automatically", ignoreCase = true)
                val runningTool = p.status == "running" || p.status == "streaming"
                if (runningTool || background) {
                    val command = p.input?.optString("command").orEmpty().ifBlank { p.inputText }
                    val started = p.ran ?: p.created.takeIf { it > 0 } ?: System.currentTimeMillis()
                    val entry = RunningShell(sessionId, shellId, command, started, effectiveDir)
                    upsertRunningShell(entry)
                    ensureBackgroundShellTracking(entry)
                } else {
                    removeRunningShell(sessionId, shellId)
                }
            }
        }
    }

    /** Stop a running session shell/terminal job (DELETE /api/shell/{id}) in its project location. */
    fun stopRunningShell(shell: RunningShell) {
        removeRunningShell(shell.sessionId, shell.shellId)
        val dir = shell.cwd.ifBlank { resolveSessionDir(shell.sessionId) }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { api.deleteShell(shell.shellId, dir.ifBlank { null }) }
            if (currentSessionId == shell.sessionId) scheduleChatReconcile(shell.sessionId, 150)
            scheduleSessionsRefresh(300)
            notice = "Терминал остановлен"
        }
    }

    /** Running shell jobs of this session and all its descendant subagent sessions. */
    private var shellsForSessionId: String? = null
    private var shellsForSessionList: List<RunningShell>? = null
    private var shellsForSessionParents: Map<String, String>? = null
    private var shellsForSessionResult: List<RunningShell> = emptyList()

    fun runningShellsForSession(sessionId: String): List<RunningShell> {
        if (sessionId.isBlank()) return emptyList()
        val list = runningShellList
        val parents = sessionParents
        if (sessionId == shellsForSessionId && list === shellsForSessionList && parents === shellsForSessionParents) {
            return shellsForSessionResult
        }
        val result = list.filter { shell ->
            var cur: String? = shell.sessionId
            val seen = HashSet<String>()
            var match = false
            while (cur != null && seen.add(cur)) {
                if (cur == sessionId) { match = true; break }
                cur = parents[cur]
            }
            match
        }
        shellsForSessionId = sessionId
        shellsForSessionList = list
        shellsForSessionParents = parents
        shellsForSessionResult = result
        return result
    }

    /** Root sessions that finished work within the last [activeLingerMinutes] minutes. */
    private var lastLiveRoots: Set<String> = emptySet()
    private var lingerEndedAt by mutableStateOf<Map<String, Long>>(emptyMap())
    private var lingerJob: Job? = null

    private fun isKnownChildSession(id: String): Boolean =
        id in sessionParents || id in subagentSessionIds ||
            sessions.any { it.id == id && it.parentID != null }

    private fun onLiveRootsChanged(live: Set<String>) {
        val now = System.currentTimeMillis()
        val prev = lastLiveRoots
        lastLiveRoots = live
        val map = (lingerEndedAt - live).toMutableMap()
        (prev - live).forEach { id ->
            // A subagent child id may look like a root until its parent is learned: never
            // keep it as a lingering "active" root, otherwise the counter drifts.
            if (!isKnownChildSession(id)) map[id] = now
        }
        lingerEndedAt = map.filterKeys { !isKnownChildSession(it) }
        pruneLinger(now)
        ensureLingerTicker()
    }

    private fun pruneLinger(now: Long) {
        val ms = activeLingerMinutes * 60_000L
        val next = lingerEndedAt.filter { (id, at) -> now - at < ms && !isKnownChildSession(id) }
        if (next.size != lingerEndedAt.size) lingerEndedAt = next
    }

    private fun ensureLingerTicker() {
        if (lingerEndedAt.isEmpty()) {
            lingerJob?.cancel()
            lingerJob = null
            return
        }
        if (lingerJob?.isActive == true) return
        lingerJob = viewModelScope.launch {
            while (isActive) {
                delay(10_000)
                pruneLinger(System.currentTimeMillis())
                if (lingerEndedAt.isEmpty()) break
            }
        }
    }

    private var liveRootsMemoActive: Set<String>? = null
    private var liveRootsMemoShells: Set<String>? = null
    private var liveRootsMemoParents: Map<String, String>? = null
    private var liveRootsMemoValue: Set<String> = emptySet()
    private val liveActiveRootSessions: Set<String>
        get() {
            val active = activeSessions
            val shells = shellActiveSessions
            val parents = sessionParents
            if (active === liveRootsMemoActive && shells === liveRootsMemoShells && parents === liveRootsMemoParents) {
                return liveRootsMemoValue
            }
            val value = resolveActiveRootSessions(active + shells, parents)
            liveRootsMemoActive = active
            liveRootsMemoShells = shells
            liveRootsMemoParents = parents
            liveRootsMemoValue = value
            return value
        }

    private var cachedRootIdsSource: List<SessionInfo>? = null
    private var cachedRootIds: Set<String> = emptySet()
    private var activeRootsMemoRoots: Set<String> = emptySet()
    private var activeRootsMemoLive: Set<String> = emptySet()
    private var activeRootsMemoLinger: Map<String, Long> = emptyMap()
    private var activeRootsMemoMinutes = -1
    private var activeRootsMemoAt = 0L
    private var activeRootsMemoValue: Set<String> = emptySet()

    private fun rootSessionIds(): Set<String> {
        val list = sessions
        if (list !== cachedRootIdsSource) {
            cachedRootIdsSource = list
            cachedRootIds = list.asSequence().filter { it.parentID == null }.map { it.id }.toHashSet()
        }
        return cachedRootIds
    }

    /**
     * Root sessions that are busy right now or finished within the configured linger period
     * ("сколько ещё считать сессию активной после конца работы"). Cached for short intervals:
     * session rows and chat headers read it many times while scrolling.
     */
    val activeRootSessions: Set<String>
        get() {
            val live = liveActiveRootSessions
            val now = System.currentTimeMillis()
            val linger = lingerEndedAt
            val roots = rootSessionIds()
            val minutes = activeLingerMinutes
            if (roots === activeRootsMemoRoots && live == activeRootsMemoLive && linger == activeRootsMemoLinger &&
                minutes == activeRootsMemoMinutes && now - activeRootsMemoAt in 0..900
            ) return activeRootsMemoValue
            val ms = minutes * 60_000L
            val lingering = if (linger.isEmpty()) emptySet() else linger.filterValues { now - it < ms }.keys
            // Count/show only root sessions that actually exist in the list: active subagent
            // children and just-deleted roots must not inflate «РАБОТАЕТ N».
            val out = HashSet<String>()
            if (roots.isEmpty()) {
                out.addAll(live)
            } else {
                for (id in live) if (id in roots) out.add(id)
                for (id in lingering) if (id in roots && id !in live) out.add(id)
            }
            activeRootsMemoRoots = roots
            activeRootsMemoLive = live
            activeRootsMemoLinger = linger
            activeRootsMemoMinutes = minutes
            activeRootsMemoAt = now
            activeRootsMemoValue = out
            return out
        }

    /** True when the session itself is actually running, has a running shell, or is a root with a running subagent. */
    fun isSessionActive(id: String): Boolean =
        id in activeSessions || id in shellActiveSessions || id in liveActiveRootSessions

    fun changeActiveLingerMinutes(minutes: Int) {
        val n = if (minutes in SettingsStore.ACTIVE_LINGER_OPTIONS) minutes else 5
        activeLingerMinutes = n
        settings.activeLingerMinutes = n
        pruneLinger(System.currentTimeMillis())
        if (lingerEndedAt.isNotEmpty()) ensureLingerTicker()
    }

    private fun rememberSessionParent(childId: String, parentId: String?) {
        if (childId.isBlank() || parentId.isNullOrBlank()) return
        subagentSessionIds += childId
        if (lingerEndedAt.containsKey(childId)) lingerEndedAt = lingerEndedAt - childId
        if (sessionParents[childId] == parentId) return
        sessionParents = sessionParents + (childId to parentId)
        sessionParentChecked += childId
    }

    private fun applyCurrentSessionId(id: String?) {
        currentSessionId = id
        sseCurrentSessionId = id
    }

    /** Updates one session entry in place (one list copy only when the value actually changes). */
    private fun updateSessionInfo(id: String, transform: (SessionInfo) -> SessionInfo): Boolean {
        if (id.isBlank()) return false
        var changed = false
        val list = sessions
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val old = list[idx]
            val next = transform(old)
            if (next != old) {
                val copy = list.toMutableList()
                copy[idx] = next
                sessions = copy
                changed = true
            }
        }
        val cur = currentSession
        if (cur != null && cur.id == id) {
            val next = transform(cur)
            if (next != cur) {
                currentSession = next
                changed = true
            }
        }
        return changed
    }

    private fun recordParentFromData(data: JSONObject) {
        val nested = data.optJSONObject("session")
        val child = data.optString("sessionID")
            .ifBlank { data.optString("id") }
            .ifBlank { nested?.optString("id").orEmpty() }
        val parent = data.optString("parentID").ifBlank { nested?.optString("parentID").orEmpty() }
        if (child.isNotBlank() && parent.isNotBlank()) rememberSessionParent(child, parent)
    }
    var models by mutableStateOf<List<ModelInfo>>(emptyList())
        private set
    var agents by mutableStateOf<List<AgentInfo>>(emptyList())
        private set
    var skills by mutableStateOf<List<SkillInfo>>(emptyList())
        private set
    var commands by mutableStateOf<List<CommandInfo>>(emptyList())
        private set
    /** All display plugins installed on the phone (filesDir/plugins). */
    var installedPlugins by mutableStateOf<List<AppPlugin>>(emptyList())
        private set
    /** Installed plugins enabled for the current project — these render tool calls. */
    var plugins by mutableStateOf<List<AppPlugin>>(emptyList())
        private set
    /** Plugin catalog sources (repositories / JSON URLs) editable in Settings. */
    var pluginSources by mutableStateOf(settings.pluginSources)
        private set
    /** Catalog entries fetched from every source. */
    var catalogPlugins by mutableStateOf<List<CatalogPlugin>>(emptyList())
        private set
    /** Per-source fetch errors (source id → message). */
    var catalogErrors by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var catalogLoading by mutableStateOf(false)
        private set
    /** User-assigned display names for plugins (id → alias). */
    var pluginAliases by mutableStateOf(settings.pluginAliases)
        private set
    /** Project key used for the per-project enabled set: projectID or "dir:<directory>". */
    var pluginsProjectKey by mutableStateOf("")
        private set
    var defaultModel by mutableStateOf<ModelInfo?>(null)
        private set
    /** Last model chosen/used on the current server; reused when creating a new chat. */
    var lastModel by mutableStateOf<ModelRef?>(null)
        private set
    var modelsDir by mutableStateOf<String?>(null)
        private set
    var dataRefreshing by mutableStateOf(false)
        private set

    // ---- MCP ---------------------------------------------------------------
    var mcpServers by mutableStateOf<List<McpServer>>(emptyList())
        private set
    var mcpDir by mutableStateOf("")
        private set
    /** Session whose MCP sheet is currently open (its own enabled set is persisted). */
    var mcpSessionId by mutableStateOf("")
        private set
    var mcpLoading by mutableStateOf(false)
        private set
    var mcpBusy by mutableStateOf<Set<String>>(emptySet())
        private set
    var mcpError by mutableStateOf<String?>(null)
        private set

    // ---- chat --------------------------------------------------------------
    var currentSessionId by mutableStateOf<String?>(null)
        private set
    var currentSession by mutableStateOf<SessionInfo?>(null)
        private set
    var messages by mutableStateOf<List<UiMessage>>(emptyList())
        private set
    var messagesLoading by mutableStateOf(false)
        private set
    var loadingOlder by mutableStateOf(false)
        private set
    var hasMoreOlder by mutableStateOf(false)
        private set
    var chatError by mutableStateOf<String?>(null)
        private set
    var runError by mutableStateOf<String?>(null)
        private set
    var permissions by mutableStateOf<List<PermissionRequestInfo>>(emptyList())
        private set
    var usage by mutableStateOf<ContextUsage?>(null)
        private set
    var sending by mutableStateOf(false)
        private set
    /** Pending agent forms/questions for the open session. */
    var forms by mutableStateOf<List<FormInfo>>(emptyList())
        private set
    /** Messages waiting in the open session's inbox queue. */
    var inbox by mutableStateOf<List<InboxItem>>(emptyList())
        private set
    /** Saved "always allow" permissions (loaded on demand from Settings). */
    var savedPermissions by mutableStateOf<List<SavedPermission>>(emptyList())
        private set
    var savedPermissionsLoading by mutableStateOf(false)
        private set
    /** True while the activity is in the foreground; notifications are posted only in background. */
    var appInForeground by mutableStateOf(true)
        private set

    // ---- settings-backed additions -----------------------------------------
    var notificationsEnabled by mutableStateOf(settings.notificationsEnabled)
        private set

    /** Known subagent child sessions; they never post finish notifications (the root session does). */
    private val subagentSessionIds = HashSet<String>()
    /** Pending root-finish notification checks keyed by root session id. */
    private val finishNotifyJobs = HashMap<String, Job>()
    /** Last outcome of the root execution while its subagent tree is still finishing. */
    private val rootFinishOutcome = HashMap<String, Pair<Boolean, String?>>()
    var backgroundWorkMinutes by mutableStateOf(settings.backgroundWorkMinutes)
        private set
    var backgroundSyncChat by mutableStateOf(settings.backgroundSyncChat)
        private set
    var hideEmptyProjects by mutableStateOf(settings.hideEmptyProjects)
        private set
    var sessionFilter by mutableStateOf(settings.sessionFilter)
        private set
    fun changeSessionFilter(filter: String) {
        val v = if (filter in SettingsStore.SESSION_FILTERS) filter else "all"
        sessionFilter = v
        settings.sessionFilter = v
    }
    var autoArchiveDays by mutableStateOf(settings.autoArchiveDays)
        private set
    var activeLingerMinutes by mutableStateOf(settings.activeLingerMinutes)
        private set
    var chatFontScale by mutableStateOf(settings.chatFontScale)
        private set
    fun changeChatFontScale(v: Float) {
        chatFontScale = v
        settings.chatFontScale = v
    }
    var favoriteProjects by mutableStateOf(settings.favoriteProjects)
        private set
    var hiddenProjects by mutableStateOf(settings.hiddenProjects)
        private set
    var removedProjects by mutableStateOf(settings.removedProjects)
        private set
    /** Sessions where agent questions are answered automatically (second checkbox under auto-approve). */
    var autoAnswerForms by mutableStateOf(settings.autoAnswerForms)
        private set
    var hiddenModels by mutableStateOf(settings.hiddenModels)
        private set
    var serverProfiles by mutableStateOf(run {
        val saved = settings.serverProfiles
        if (saved.isEmpty() && settings.isConfigured) {
            val host = settings.serverUrl.removePrefix("http://").removePrefix("https://").substringBefore("/")
            val p = ServerProfile("p_" + System.currentTimeMillis(), host, settings.serverUrl, settings.password)
            settings.serverProfiles = listOf(p)
            settings.activeProfileId = p.id
            listOf(p)
        } else saved
    })
        private set
    var activeProfileId by mutableStateOf(settings.activeProfileId)
        private set
    /** Last known server gateway URLs for the active profile (local LAN + public fallback). */
    var serverUrls by mutableStateOf(settings.gateways(settings.activeProfileId.ifBlank { "default" }))
        private set

    // ---- subagent stats ----------------------------------------------------
    var subagentStats by mutableStateOf<Map<String, SubagentStats>>(emptyMap())
        private set
    private val subagentStatsLoading = HashSet<String>()

    /** Counts tools and thoughts in a subagent's child session (cached in memory + CacheDb). */
    fun ensureSubagentStats(sessionId: String, refresh: Boolean = false) {
        if (sessionId.isBlank()) return
        if (!refresh && subagentStats.containsKey(sessionId)) return
        if (subagentStatsLoading.contains(sessionId)) return
        if (refresh) {
            val last = subagentStatsFetchedAt[sessionId] ?: 0L
            if (System.currentTimeMillis() - last < SUBAGENT_STATS_TTL_MS) return
        }
        subagentStatsLoading.add(sessionId)
        viewModelScope.launch {
            try {
                if (!refresh) {
                    val cached = withContext(Dispatchers.IO) {
                        cache.get("subagent_stats:$sessionId")?.let { raw ->
                            runCatching {
                                val o = JSONObject(raw)
                                SubagentStats(o.optInt("tools"), o.optInt("thoughts"))
                            }.getOrNull()
                        }
                    }
                    if (cached != null) {
                        if (subagentStats[sessionId] != cached) subagentStats = subagentStats + (sessionId to cached)
                        return@launch
                    }
                }
                val archived = isSessionArchivedForCache(sessionId)
                val stats = withContext(Dispatchers.IO) {
                    val all = ArrayList<JSONObject>()
                    var cursor: String? = null
                    var pages = 0
                    do {
                        val page = api.getMessages(sessionId, limit = 200, cursor = cursor, order = "desc")
                        all.addAll(page.data)
                        if (page.data.isEmpty()) break
                        // With order=desc, cursor.next leads to older messages.
                        cursor = page.nextCursor
                        pages++
                    } while (cursor != null && pages < 10)
                    val parsed = all.map {
                        MessageMedia.sanitizeMessage(it)
                        parseMessage(it)
                    }
                    val st = countSubagentStats(parsed)
                    if (archived) {
                        cache.remove("subagent_stats:$sessionId")
                    } else {
                        cache.put("subagent_stats:$sessionId", JSONObject().put("tools", st.tools).put("thoughts", st.thoughts).toString())
                    }
                    st
                }
                subagentStatsFetchedAt[sessionId] = System.currentTimeMillis()
                if (subagentStats[sessionId] != stats) subagentStats = subagentStats + (sessionId to stats)
            } catch (_: Exception) {
            } finally {
                subagentStatsLoading.remove(sessionId)
            }
        }
    }

    // ---- overview ----------------------------------------------------------
    /** "Обзор обновлений" screen is open (full-screen overlay). */
    var overviewOpen by mutableStateOf(false)
        private set
    /** Latest readable message preview per unread session. */
    var overviewPreviews by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var overviewLoading by mutableStateOf(false)
        private set
    private var overviewJob: Job? = null
    private var autoArchiveJob: Job? = null
    private var gatewayProbeJob: Job? = null
    private var gatewayProbing = false
    private var lastGatewayProbeAt = 0L
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    // ---- transient UI ------------------------------------------------------
    var notice by mutableStateOf<String?>(null)
    var browserUrl by mutableStateOf<String?>(null)
    /** Project directory shown in the file explorer; null = closed. */
    var explorerDir by mutableStateOf<String?>(null)
    /** Interactive terminals on the computer: open one and those sent to the background. */
    var terminalSessions by mutableStateOf<List<TerminalSession>>(emptyList())
        private set
    /** Client id of the terminal shown full-screen; null when another screen is visible. */
    var activeTerminalId by mutableStateOf<String?>(null)
        private set
    /** Mirrors [activeTerminalId] for the terminal frame worker thread. */
    @Volatile private var activeTerminalIdForWorker: String? = null
    private val terminalHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private fun applyActiveTerminalId(id: String?) {
        activeTerminalId = id
        activeTerminalIdForWorker = id
    }
    private var terminalSeq = 0
    var projectFilter by mutableStateOf<String?>(null)
        private set

    val activeTerminal: TerminalSession?
        get() = activeTerminalId?.let { id -> terminalSessions.firstOrNull { it.clientId == id } }

    /** Terminals that keep running while another screen is shown. */
    val backgroundTerminals: List<TerminalSession>
        get() = terminalSessions.filter { it.clientId != activeTerminalId }

    fun applyProjectFilter(id: String?) {
        projectFilter = id
    }

    // ---- settings backed by prefs -----------------------------------------
    var favorites by mutableStateOf(settings.favorites)
        private set
    var pinned by mutableStateOf(settings.pinned)
        private set
    var collapsedProjects by mutableStateOf(settings.collapsedProjects)
        private set
    var themeMode by mutableStateOf(settings.themeMode)
        private set
    var accentKey by mutableStateOf(settings.accentKey)
        private set
    var customAccent by mutableStateOf(settings.customAccent)
        private set
    var showReasoning by mutableStateOf(settings.showReasoning)
        private set
    var autoExpandTools by mutableStateOf(settings.autoExpandTools)
        private set
    var builtinBrowser by mutableStateOf(settings.builtinBrowser)
        private set
    var localSitesRelay by mutableStateOf(settings.localSitesRelay)
        private set
    var sendOnEnter by mutableStateOf(settings.sendOnEnter)
        private set
    var reasoningMetric by mutableStateOf(settings.reasoningMetric)
        private set
    var voiceInputEnabled by mutableStateOf(settings.voiceInputEnabled)
        private set
    var voiceProvider by mutableStateOf(settings.voiceProvider)
        private set
    var ttsProvider by mutableStateOf(settings.ttsProvider)
        private set
    var ttsVoice by mutableStateOf(settings.ttsVoice)
        private set
    var voiceModel by mutableStateOf(settings.voiceModel)
        private set
    var ttsModel by mutableStateOf(settings.ttsModel)
        private set
    var transcriptionModels by mutableStateOf<List<ModelInfo>>(emptyList())
        private set
    var speechModels by mutableStateOf<List<ModelInfo>>(emptyList())
        private set
    var transcriptionModelsLoading by mutableStateOf(false)
        private set
    var speechModelsLoading by mutableStateOf(false)
        private set
    var transcriptionModelsError by mutableStateOf<String?>(null)
        private set
    var speechModelsError by mutableStateOf<String?>(null)
        private set
    var voicePrices by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var deepseekApiKey by mutableStateOf(settings.deepseekApiKey)
        private set
    var googleApiKey by mutableStateOf(settings.googleApiKey)
        private set
    var googleSpeechLanguage by mutableStateOf(settings.googleSpeechLanguage)
        private set
    var tinyAsrLanguage by mutableStateOf(settings.tinyAsrLanguage)
        private set
    var tinyAsrDownloading by mutableStateOf(false)
        private set
    var tinyAsrProgress by mutableStateOf(0f)
        private set
    var tinyAsrError by mutableStateOf<String?>(null)
        private set
    var tinyAsrDownloadedModels by mutableStateOf<Set<String>>(emptySet())
        private set
    var kieApiKey by mutableStateOf(settings.kieApiKey)
        private set
    var kieVoiceModel by mutableStateOf(settings.kieVoiceModel)
        private set
    var kieTtsModel by mutableStateOf(settings.kieTtsModel)
        private set
    var kieTranscriptionModels by mutableStateOf<List<KieVoiceModel>>(emptyList())
        private set
    var kieSpeechModels by mutableStateOf<List<KieVoiceModel>>(emptyList())
        private set
    var kieTranscriptionModelsLoading by mutableStateOf(false)
        private set
    var kieSpeechModelsLoading by mutableStateOf(false)
        private set
    var kieTranscriptionModelsError by mutableStateOf<String?>(null)
        private set
    var kieSpeechModelsError by mutableStateOf<String?>(null)
        private set
    val voiceProviderLabel: String get() = pro.opencode.mobile.data.voiceProviderLabel(voiceProvider)
    val voiceMaxRecordingMs: Long get() = pro.opencode.mobile.data.voiceMaxRecordingMs(voiceProvider)
    val tinyAsrLanguageLabel: String
        get() = pro.opencode.mobile.data.TinyAsrCatalog.language(tinyAsrLanguage).title
    val tinyAsrModelId: String get() = pro.opencode.mobile.data.TinyAsrCatalog.language(tinyAsrLanguage).modelId
    val ttsProviderLabel: String get() = pro.opencode.mobile.data.ttsProviderLabel(ttsProvider)
    val ttsVoiceLabel: String get() = pro.opencode.mobile.data.deepSeekTtsVoiceTitle(ttsVoice)
    val voiceModelLabel: String
        get() = voiceModelName(pro.opencode.mobile.data.parseVoiceModelKey(voiceModel), transcriptionModels)
    val ttsModelLabel: String
        get() = voiceModelName(pro.opencode.mobile.data.parseVoiceModelKey(ttsModel), speechModels)
    val kieVoiceModelLabel: String
        get() = kieVoiceModel.ifBlank { pro.opencode.mobile.data.KIE_DEFAULT_TRANSCRIPTION_MODEL }
            .let { id -> kieTranscriptionModels.firstOrNull { it.model == id }?.displayTitle ?: id }
    val kieTtsModelLabel: String
        get() = kieTtsModel.ifBlank { pro.opencode.mobile.data.KIE_DEFAULT_TTS_MODEL }
            .let { id -> kieSpeechModels.firstOrNull { it.model == id }?.displayTitle ?: id }
    var cacheBytes by mutableStateOf(0L)
        private set

    private var sseJob: Job? = null
    /** Session id currently shown in the chat; mirrored for the IO SSE filter. */
    @Volatile private var sseCurrentSessionId: String? = null
    /** Live output pollers for running shell tools of the open chat (callId -> job/shellID). */
    private val shellOutputJobs = HashMap<String, Job>()
    private val shellOutputIds = HashMap<String, String>()
    /** True while the SSE stream is deliberately closed because the app is idle in background. */
    private var ssePaused = false
    private var sessionsRefreshJob: Job? = null
    private var sessionsRefreshRunJob: Job? = null
    private var sessionsRefreshQueued = false
    private var resyncJob: Job? = null
    private var mcpPollJob: Job? = null
    private var backgroundCatchupJob: Job? = null
    /** Read from the SSE reader thread; mirrors [appInForeground] for event filtering. */
    @Volatile private var foregroundFlag = true
    private val streamIndex = HashMap<String, Int>()
    /** Assistant messages whose streaming is still in progress (survives reconcile refreshes). */
    private val streamingMsgIds = HashSet<String>()
    /** Buffered streaming deltas (flushed at ~20 fps: smoother layout, fewer recompositions). */
    private val pendingDeltaBuffers = LinkedHashMap<String, StringBuilder>()
    /** Coalesced tool metadata/output updates applied in one messages copy on the same flush. */
    private val pendingToolPatches = LinkedHashMap<ToolPatchKey, PendingToolPatch>()
    /** Persistent text builders per streaming key: avoids re-copying the whole part tail per delta. */
    private val streamBuffers = HashMap<String, StringBuilder>()
    private var deltaFlushJob: Job? = null
    /** Identity cache of the current messages list -> id => index (rebuilt when the list changes). */
    private var messageIndexList: List<UiMessage>? = null
    private val messageIndexById = HashMap<String, Int>()
    /** In-memory raw transcript of the current session (avoids re-reading/re-serializing the cache each reconcile). */
    private var transcriptCacheState: TranscriptCacheState? = null
    /** Timestamp of the last network refresh of subagent stats (for the TTL guard). */
    private val subagentStatsFetchedAt = HashMap<String, Long>()
    private var contextLoadJob: Job? = null
    private var contextLoadingDir: String? = null
    private var contextLoadGeneration = 0
    private var lastContextDir: String? = null
    private var olderCursor: String? = null

    init {
        // Older builds bundled the Kanban test plugin; remove it once so fresh defaults are empty.
        if (!settings.legacyBuiltinPluginCleaned) {
            runCatching { pluginStore.remove("kanban") }
            settings.removePluginFromAllProjects("kanban")
            settings.legacyBuiltinPluginCleaned = true
        }
        installedPlugins = pluginStore.list()
        tinyAsrDownloadedModels = runCatching {
            pro.opencode.mobile.data.TinyAsrStore.installedModels(appContext)
        }.getOrDefault(emptySet())
        viewModelScope.launch { loadCache() }
        registerNetworkMonitor()
        // Track when root sessions stop being live so they can stay "active" for the linger period.
        viewModelScope.launch {
            snapshotFlow { liveActiveRootSessions }.collect { onLiveRootsChanged(it) }
        }
        if (configured) connect() else connection = ConnState.DISCONNECTED
    }

    override fun onCleared() {
        flushDrafts()
        networkCallback?.let { cb ->
            runCatching {
                (getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager)
                    ?.unregisterNetworkCallback(cb)
            }
        }
        networkCallback = null
        gatewayProbeJob?.cancel()
        for (s in terminalSessions) {
            s.deleted = true
            s.generation++
            runCatching { s.socket?.close(1000, "bye") }
            s.socket = null
        }
        terminalSessions = emptyList()
        applyActiveTerminalId(null)
        runCatching { systemTts?.stop() }
        runCatching { systemTts?.shutdown() }
        systemTts = null
        runCatching { pro.opencode.mobile.data.TinyAsrEngine.release() }
        runCatching { cacheDispatcher.close() }
        runCatching { terminalWorkExecutor.shutdownNow() }
        super.onCleared()
    }

    // =======================================================================
    // Cache
    // =======================================================================

    /** Cache sections already filled from a network/user refresh while [loadCache] was in flight. */
    private val networkLoadedSections = HashSet<String>()
    /** Bumped when the active server profile changes, invalidating an older cache snapshot. */
    private var cacheLoadEpoch = 0
    private var lastModelChangedSinceLoad = false

    private fun markNetworkLoaded(vararg sections: String) {
        for (s in sections) networkLoadedSections.add(s)
    }

    private suspend fun loadCache() {
        val startEpoch = cacheLoadEpoch
        val lastDirSetting = settings.lastDirectory
        val lastModelSetting = settings.lastModel
        val dir = lastDirSetting.ifBlank { "default" }
        val snapshot = withContext(Dispatchers.IO) {
            CacheSnapshot(
                sessions = cache.get("sessions")?.let { parseCachedSessions(it).filter { s -> s.parentID == null } },
                projects = cache.get("projects")?.let { parseCachedProjects(it) },
                active = cache.get("active")?.let { raw ->
                    runCatching {
                        val a = JSONArray(raw)
                        (0 until a.length()).map { a.optString(it) }.toSet()
                    }.getOrNull()
                },
                models = cache.get("models:$dir")?.let { parseCachedModels(it) },
                modelsDir = lastDirSetting,
                agents = cache.get("agents:$dir")?.let { parseCachedAgents(it) },
                skills = cache.get("skills:$dir")?.let { parseCachedSkills(it) },
                commands = cache.get("commands:$dir")?.let { parseCachedCommands(it) },
                defaultModel = cache.get("default_model:$dir")?.let { raw ->
                    parseCachedModels("[$raw]").firstOrNull()
                },
                bytes = cache.approximateBytes(),
            )
        }
        if (startEpoch != cacheLoadEpoch) return
        if (!lastModelChangedSinceLoad) lastModel = lastModelSetting
        // The network refresh may have finished first: never overwrite fresher live data (including
        // legitimately empty network results) with the cache snapshot.
        if ("sessions" !in networkLoadedSections && sessions.isEmpty()) snapshot.sessions?.let { sessions = it }
        if ("projects" !in networkLoadedSections && projects.isEmpty()) snapshot.projects?.let { projects = it }
        if ("active" !in networkLoadedSections && activeSessions.isEmpty()) snapshot.active?.let { activeSessions = it }
        if ("models" !in networkLoadedSections && models.isEmpty()) snapshot.models?.let { models = it; modelsDir = snapshot.modelsDir }
        if ("agents" !in networkLoadedSections && agents.isEmpty()) snapshot.agents?.let { agents = it }
        if ("skills" !in networkLoadedSections && skills.isEmpty()) snapshot.skills?.let { skills = it }
        if ("commands" !in networkLoadedSections && commands.isEmpty()) snapshot.commands?.let { commands = it }
        if ("defaultModel" !in networkLoadedSections && defaultModel == null) snapshot.defaultModel?.let { defaultModel = it }
        cacheBytes = snapshot.bytes
        purgeArchivedSessionsCache()
    }

    /** True when [sessionId] (or its parent tree) is archived: its chat data must not stay cached. */
    private fun isSessionArchivedForCache(
        sessionId: String,
        sessionsSnap: List<SessionInfo> = sessions,
        currentSnap: SessionInfo? = currentSession,
        parentsSnap: Map<String, String> = sessionParents,
    ): Boolean {
        if (sessionId.isBlank()) return false
        if (sessionsSnap.firstOrNull { it.id == sessionId }?.isArchived == true) return true
        if (currentSnap?.id == sessionId && currentSnap.isArchived == true) return true
        var cur = sessionId
        val seen = HashSet<String>()
        while (seen.add(cur)) {
            val parent = parentsSnap[cur]
                ?: sessionsSnap.firstOrNull { it.id == cur }?.parentID
                ?: currentSnap?.takeIf { it.id == cur }?.parentID
                ?: break
            if (sessionsSnap.firstOrNull { it.id == parent }?.isArchived == true) return true
            cur = parent
        }
        return false
    }

    /** Removes cached chat keys of [sessionId] in the background and clears in-memory state on main. */
    private fun clearSessionCacheState(sessionId: String) {
        if (sessionId.isBlank()) return
        subagentStats = subagentStats - sessionId
        subagentStatsFetchedAt.remove(sessionId)
        if (transcriptCacheState?.sessionId == sessionId) transcriptCacheState = null
    }

    /** Persists the session list off the main thread (serialized, so writes stay in order). */
    private fun persistSessionsCache() {
        val snapshot = sessions
        viewModelScope.launch(cacheDispatcher) {
            runCatching { cache.put("sessions", snapshot.sessionsToJson()) }
        }
    }

    /** Removes cached chat data of [rootId] and all its known subagent descendants. */
    private fun purgeSessionCacheTree(rootId: String) {
        if (rootId.isBlank()) return
        val ids = HashSet<String>()
        ids.add(rootId)
        sessionParents.forEach { (child, parent) ->
            if (parent == rootId || sessionTreeRoot(child, sessionParents) == rootId) ids.add(child)
        }
        ids.forEach { clearSessionCacheState(it) }
        val allIds = ids.toList()
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                for (sid in allIds) {
                    cache.remove("messages:$sid")
                    cache.remove("messages_meta:$sid")
                    cache.remove("overview_preview:$sid")
                    cache.remove("subagent_stats:$sid")
                }
                cache.approximateBytes()
            }
            cacheBytes = bytes
        }
    }

    private var lastPurgedArchivedRoots: Set<String>? = null

    /** Removes cached transcripts/previews/stats of every archived session (including old leftovers). */
    private suspend fun purgeArchivedSessionsCache() {
        val sessionsSnap = sessions
        val archivedRoots = sessionsSnap.filter { it.isArchived }.map { it.id }.toSet()
        if (archivedRoots.isEmpty() || archivedRoots == lastPurgedArchivedRoots) return
        lastPurgedArchivedRoots = archivedRoots
        val currentSnap = currentSession
        val parentsSnap = sessionParents
        val ids = withContext(Dispatchers.IO) {
            val found = HashSet<String>()
            for (prefix in listOf("messages:", "messages_meta:", "overview_preview:", "subagent_stats:")) {
                for (key in cache.keys(prefix)) {
                    val sid = key.removePrefix(prefix)
                    if (sid in archivedRoots || sessionTreeRoot(sid, parentsSnap) in archivedRoots ||
                        isSessionArchivedForCache(sid, sessionsSnap, currentSnap, parentsSnap)
                    ) {
                        found.add(sid)
                    }
                }
            }
            found
        }
        if (ids.isEmpty()) return
        val bytes = withContext(Dispatchers.IO) {
            for (sid in ids) {
                cache.remove("messages:$sid")
                cache.remove("messages_meta:$sid")
                cache.remove("overview_preview:$sid")
                cache.remove("subagent_stats:$sid")
            }
            cache.approximateBytes()
        }
        ids.forEach { clearSessionCacheState(it) }
        cacheBytes = bytes
    }

    // =======================================================================
    // Connection
    // =======================================================================

    /**
     * Connects using the fastest reachable gateway: a local address on the phone's subnet is
     * probed first with a short timeout, then the current/remote URL. Avoids waiting on a stale
     * remote URL or tunnel when the server is right there in the local network.
     */
    fun connect() {
        sseJob?.cancel()
        connection = ConnState.CONNECTING
        connectionError = null
        viewModelScope.launch {
            val started = System.nanoTime()
            val current = normalizeGatewayUrl(settings.serverUrl)
            val ordered = orderedServerUrls()
            val candidates = ArrayList<String>()
            ordered.firstOrNull()?.let { candidates.add(it) }
            // If the server is currently reachable over LAN, try it before any public tunnel.
            if (!LocalSites.isRemoteServer(current)) candidates.add(current)
            candidates.addAll(ordered)
            candidates.add(current)
            val tried = LinkedHashSet<String>()
            var chosenUrl: String? = null
            var info: ServerInfo? = null
            var lastError: Throwable? = null
            for (candidate in candidates) {
                if (!tried.add(normalizeGatewayUrl(candidate))) continue
                val remote = LocalSites.isRemoteServer(candidate)
                // Quick fail for a local address; remote tunnel gets a bit more time.
                val timeout = if (remote) 6L else 2L
                val res = testConnection(candidate, settings.password, timeoutSec = timeout)
                val value = res.getOrNull()
                if (value != null) {
                    chosenUrl = normalizeGatewayUrl(candidate)
                    info = value
                    break
                }
                lastError = res.exceptionOrNull()
            }
            val connectedInfo = info
            if (connectedInfo != null && chosenUrl != null) {
                if (chosenUrl != current) switchServerAddress(chosenUrl)
                pingMs = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
                failedImages.clear()
                imageCache.evictAll()
                serverInfo = connectedInfo
                rememberServerUrls(connectedInfo.urls + chosenUrl)
                connection = ConnState.ONLINE
                connectionError = null
                startSse()
                refreshAll()
            } else {
                pingMs = null
                connection = ConnState.OFFLINE
                connectionError = lastError?.message ?: "Сервер недоступен"
                scheduleGatewayProbe(150, force = true)
            }
        }
    }

    /** Re-measure server latency without reconnecting. */
    fun refreshPing() {
        if (!configured) { pingMs = null; return }
        viewModelScope.launch {
            val started = System.nanoTime()
            val ok = withContext(Dispatchers.IO) { runCatching { api.getInfo() }.isSuccess }
            pingMs = if (ok) ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L) else null
        }
    }

    /** Test a URL/password pair without saving it. */
    suspend fun testConnection(url: String, pw: String, timeoutSec: Long = 12): Result<ServerInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val client = ApiClient({ normalizeServerUrl(url) }, { pw }, connectTimeoutSec = timeoutSec, readTimeoutSec = timeoutSec + 5)
            client.getInfo()
        }
    }

    private fun gatewayCacheKey(): String = activeProfileId.ifBlank { "default" }

    private fun rememberServerUrls(urls: List<String>) {
        val merged = (urls + serverUrls + settings.serverUrl)
            .map { normalizeGatewayUrl(it) }
            .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
            .distinct()
        if (merged == serverUrls) return
        serverUrls = merged
        settings.setGateways(gatewayCacheKey(), merged)
    }

    /** Only the two server addresses used on the phone: current-subnet LAN and public link. */
    fun orderedServerUrls(): List<String> {
        val all = (serverInfo?.urls.orEmpty() + serverUrls + settings.serverUrl)
            .map { normalizeGatewayUrl(it) }
            .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
            .distinct()
        return primaryGateways(settings.serverUrl, all, currentDeviceIpv4(getApplication()))
    }

    private fun registerNetworkMonitor() {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scheduleGatewayProbe(900, force = true)
            }

            override fun onLost(network: Network) {
                scheduleGatewayProbe(600, force = true)
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                scheduleGatewayProbe(900, force = true)
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                scheduleGatewayProbe(900, force = true)
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        }
    }

    private fun scheduleGatewayProbe(delayMs: Long = 600, force: Boolean = false) {
        if (!configured) return
        gatewayProbeJob?.cancel()
        gatewayProbeJob = viewModelScope.launch {
            delay(delayMs)
            if (!configured) return@launch
            probeAndSwitchGateway(force)
        }
    }

    /**
     * Picks a reachable server gateway for the current network: a local address in the
     * phone's subnet first, otherwise the public tunnel URL. Reconnects without clearing chat.
     */
    private suspend fun probeAndSwitchGateway(force: Boolean) {
        if (gatewayProbing || !configured) return
        val now = System.currentTimeMillis()
        if (!force && now - lastGatewayProbeAt < 8_000L) return
        val deviceIp = currentDeviceIpv4(getApplication())
        val known = (serverInfo?.urls.orEmpty() + serverUrls).distinct()
        val ordered = primaryGateways(settings.serverUrl, known, deviceIp)
        if (ordered.isEmpty()) return
        val current = normalizeGatewayUrl(settings.serverUrl)
        if (connection == ConnState.ONLINE && ordered.first() == current) return
        lastGatewayProbeAt = now
        gatewayProbing = true
        try {
            val password = settings.password
            for (candidate in ordered) {
                val timeout = if (LocalSites.isRemoteServer(candidate)) 4L else 2L
                val info = testConnection(candidate, password, timeoutSec = timeout).getOrNull() ?: continue
                val normalized = normalizeGatewayUrl(candidate)
                if (normalized != current) {
                    applyGateway(normalized, info)
                    notice = if (LocalSites.isRemoteServer(normalized)) {
                        "Подключено через внешний адрес"
                    } else {
                        "Подключено через локальную сеть"
                    }
                } else if (connection != ConnState.ONLINE) {
                    // Same address came back: reconnect without refetching everything.
                    serverInfo = info
                    connection = ConnState.ONLINE
                    connectionError = null
                    rememberServerUrls(info.urls + normalized)
                    startSse()
                    refreshAll()
                } else {
                    // Already online on this gateway: just refresh the server metadata.
                    serverInfo = info
                    connectionError = null
                    rememberServerUrls(info.urls + normalized)
                }
                return
            }
            if (connection == ConnState.ONLINE) {
                connection = ConnState.OFFLINE
                connectionError = "Сервер недоступен по известным адресам"
            }
        } finally {
            gatewayProbing = false
        }
    }

    /** Persist a different gateway address for the active server profile. */
    private fun switchServerAddress(url: String) {
        val normalized = normalizeGatewayUrl(url)
        if (settings.serverUrl == normalized) return
        settings.serverUrl = normalized
        val pid = activeProfileId
        if (pid.isNotBlank()) {
            val updated = serverProfiles.map { if (it.id == pid) it.copy(url = normalized) else it }
            if (updated != serverProfiles) {
                serverProfiles = updated
                settings.serverProfiles = updated
            }
        }
    }

    /** Switch to a reachable gateway of the current server without wiping the open chat. */
    private suspend fun applyGateway(url: String, info: ServerInfo) {
        val normalized = normalizeGatewayUrl(url)
        switchServerAddress(normalized)
        rememberServerUrls(info.urls + normalized)
        serverInfo = info
        connection = ConnState.ONLINE
        connectionError = null
        pingMs = runCatching {
            val started = System.nanoTime()
            withContext(Dispatchers.IO) { api.getInfo() }
            ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
        }.getOrNull()
        startSse()
        refreshAll()
    }

    private fun profileHost(url: String): String =
        url.removePrefix("http://").removePrefix("https://").substringBefore("/")

    private fun newProfileId(): String =
        "p_" + System.currentTimeMillis().toString(36) + "_" + java.util.UUID.randomUUID().toString().take(6)

    /** Make [profile] the active server connection and start fresh sync for it. */
    private suspend fun activateProfile(profile: ServerProfile, info: ServerInfo) {
        clearTerminalSessions()
        cacheLoadEpoch++
        networkLoadedSections.clear()
        settings.serverUrl = profile.url
        settings.password = profile.password
        lastModel = settings.lastModel
        activeProfileId = profile.id
        settings.activeProfileId = profile.id
        configured = true
        serverUrls = settings.gateways(profile.id.ifBlank { "default" })
        rememberServerUrls(info.urls + profile.url)
        serverInfo = info
        connection = ConnState.ONLINE
        connectionError = null
        pingMs = runCatching {
            val started = System.nanoTime()
            withContext(Dispatchers.IO) { api.getInfo() }
            ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
        }.getOrNull()
        // Different servers have different session lists/models/agents; don't show stale data.
        applyCurrentSessionId(null)
        currentSession = null
        messages = emptyList()
        transcriptCacheState = null
        permissions = emptyList()
        forms = emptyList()
        inbox = emptyList()
        usage = null
        sessions = emptyList()
        projects = emptyList()
        activeSessions = emptySet()
        mcpServers = emptyList()
        withContext(Dispatchers.IO) {
            cache.remove("sessions")
            cache.remove("projects")
            cache.remove("active")
            cache.removePrefix("models:")
            cache.removePrefix("agents:")
            cache.removePrefix("skills:")
            cache.removePrefix("commands:")
            cache.removePrefix("mcp:")
            cache.removePrefix("default_model:")
        }
        startSse()
        refreshAll()
    }

    private fun candidateTimeoutSec(url: String): Long = if (LocalSites.isRemoteServer(url)) 10L else 2L

    /**
     * Orders pairing/connection candidates for the current network: local addresses in the
     * phone's /24 subnet first, then the remote HTTPS tunnel, then any other origin.
     */
    private fun pairCandidates(urls: List<String>): List<String> {
        val normalized = urls.map { normalizeServerUrl(it) }
            .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
            .distinct()
        if (normalized.size <= 1) return normalized
        val deviceSubnet = currentDeviceIpv4(getApplication())?.let { subnet24(it) }
        val local = ArrayList<String>()
        val tunnel = ArrayList<String>()
        val other = ArrayList<String>()
        for (candidate in normalized) {
            val host = LocalSites.hostOf(candidate)
            val ip = ipv4HostOfUrl(candidate)
            when {
                ip != null && parseIpv4(ip)?.get(0) == 127 -> Unit
                ip != null && deviceSubnet != null && subnet24(ip) == deviceSubnet -> local.add(candidate)
                ip != null && isPrivateIpv4(ip) -> other.add(candidate)
                LocalSites.isLocalHost(host) -> other.add(candidate)
                candidate.startsWith("https://", true) -> tunnel.add(candidate)
                else -> other.add(candidate)
            }
        }
        val out = (local + tunnel + other).distinct()
        return out.ifEmpty { normalized }
    }

    /** Test candidates (local first, then tunnel) and persist the first reachable one. */
    suspend fun applyConnection(urls: List<String>, pw: String): Result<ServerInfo> {
        val candidates = pairCandidates(urls)
        if (candidates.isEmpty()) return Result.failure(ApiException(0, "Некорректный адрес сервера"))
        var lastError: Throwable? = null
        for (candidate in candidates) {
            val res = testConnection(candidate, pw, timeoutSec = candidateTimeoutSec(candidate))
            val info = res.getOrNull()
            if (info == null) {
                lastError = res.exceptionOrNull()
                continue
            }
            val host = profileHost(candidate)
            // Existing flow (onboarding/pairing): update the matching profile or add one.
            val existing = serverProfiles.firstOrNull { it.url == candidate }
            val prof = existing?.copy(password = pw, name = existing.name.ifBlank { host })
                ?: ServerProfile(newProfileId(), host, candidate, pw)
            serverProfiles = if (existing != null) serverProfiles.map { if (it.id == prof.id) prof else it } else serverProfiles + prof
            settings.serverProfiles = serverProfiles
            activateProfile(prof, info)
            return Result.success(info)
        }
        return Result.failure(lastError ?: ApiException(0, "Сервер недоступен"))
    }

    /** Test and, on success, persist the new connection settings as a server profile. */
    suspend fun applyConnection(url: String, pw: String): Result<ServerInfo> = applyConnection(listOf(url), pw)

    /**
     * Explicit profile editor: validates the server and saves/updates a named profile.
     * When [activate] is true (or the edited profile is already active) it becomes current.
     */
    suspend fun saveProfile(
        profileId: String?,
        name: String,
        url: String,
        password: String,
        activate: Boolean,
    ): Result<ServerProfile> = saveProfile(profileId, name, listOf(url), password, activate)

    suspend fun saveProfile(
        profileId: String?,
        name: String,
        urls: List<String>,
        password: String,
        activate: Boolean,
    ): Result<ServerProfile> {
        val candidates = pairCandidates(urls)
        if (candidates.isEmpty()) return Result.failure(ApiException(0, "Некорректный адрес сервера"))
        var lastError: Throwable? = null
        for (candidate in candidates) {
            val res = testConnection(candidate, password, timeoutSec = candidateTimeoutSec(candidate))
            val info = res.getOrNull()
            if (info == null) {
                lastError = res.exceptionOrNull()
                continue
            }
            val host = profileHost(candidate)
            val cleanName = name.trim().ifBlank { host }.ifBlank { "Сервер" }
            val existing = profileId?.let { id -> serverProfiles.firstOrNull { it.id == id } }
            val prof = if (existing != null) {
                existing.copy(name = cleanName, url = candidate, password = password)
            } else {
                ServerProfile(newProfileId(), cleanName, candidate, password)
            }
            serverProfiles = if (existing != null) serverProfiles.map { if (it.id == prof.id) prof else it } else serverProfiles + prof
            settings.serverProfiles = serverProfiles
            if (activate || activeProfileId == prof.id || !configured) {
                activateProfile(prof, info)
            } else if (activeProfileId.isBlank() && settings.serverUrl == candidate) {
                activeProfileId = prof.id
                settings.activeProfileId = prof.id
            }
            return Result.success(prof)
        }
        return Result.failure(lastError ?: ApiException(0, "Сервер недоступен"))
    }

    /** Redeem a pairing code trying each candidate address until one answers. */
    private suspend fun redeemPairCode(candidates: List<String>, code: String): Result<PairRedeem> {
        var lastError: Throwable? = null
        for (candidate in candidates) {
            val timeout = candidateTimeoutSec(candidate)
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    ApiClient({ candidate }, { "" }, connectTimeoutSec = timeout, readTimeoutSec = timeout + 5)
                        .redeemPairing(code)
                }
            }
            val token = res.getOrNull()
            if (token == null) {
                lastError = res.exceptionOrNull()
                continue
            }
            // The single-use code is redeemed; the token is valid on every address of this
            // server, so pick a gateway that actually connects (local first, then tunnel).
            val ordered = listOf(candidate) + candidates.filter { it != candidate }
            var probeError: Throwable? = null
            for (gateway in ordered) {
                val probe = testConnection(gateway, token, timeoutSec = candidateTimeoutSec(gateway))
                if (probe.isSuccess) return Result.success(PairRedeem(token, gateway))
                probeError = probe.exceptionOrNull()
            }
            return Result.failure(probeError ?: ApiException(0, "Сервер недоступен"))
        }
        return Result.failure(lastError ?: ApiException(0, "Сервер недоступен"))
    }

    /** Redeem a pairing code into a password without switching the current connection yet. */
    suspend fun redeemPairToken(urls: List<String>, code: String): Result<PairRedeem> =
        redeemPairCode(pairCandidates(urls), code)

    /** Redeem a pairing code and connect through the first reachable gateway (LAN then tunnel). */
    suspend fun pairWithCode(urls: List<String>, code: String): Result<ServerInfo> {
        val candidates = pairCandidates(urls)
        if (candidates.isEmpty()) return Result.failure(ApiException(0, "Некорректный адрес сервера"))
        val redeemed = redeemPairCode(candidates, code).getOrElse { return Result.failure(it) }
        return applyConnection(redeemed.baseUrl, redeemed.token)
    }

    suspend fun pairWithCode(url: String, code: String): Result<ServerInfo> = pairWithCode(listOf(url), code)

    fun disconnectServer() {
        clearTerminalSessions()
        cacheLoadEpoch++
        networkLoadedSections.clear()
        sseJob?.cancel()
        sessionsRefreshJob?.cancel()
        sessionsRefreshRunJob?.cancel()
        sessionsRefreshQueued = false
        backgroundCatchupJob?.cancel()
        clearPendingDeltas()
        cancelChatReconciles()
        streamIndex.clear()
        settings.clearConnection()
        configured = false
        connection = ConnState.DISCONNECTED
        connectionError = null
        serverInfo = null
        pingMs = null
        applyCurrentSessionId(null)
        currentSession = null
        messages = emptyList()
        transcriptCacheState = null
        sessions = emptyList()
        lastModel = null
        lastModelChangedSinceLoad = true
        explorerDir = null
        projects = emptyList()
        activeSessions = emptySet()
        models = emptyList()
        agents = emptyList()
        skills = emptyList()
        commands = emptyList()
        plugins = emptyList()
        pluginsProjectKey = ""
        mcpServers = emptyList()
        usage = null
        permissions = emptyList()
        forms = emptyList()
        inbox = emptyList()
    }

    fun closeBrowser() {
        browserUrl = null
    }

    fun openExplorer(dir: String) {
        explorerDir = dir
    }

    fun closeExplorer() {
        explorerDir = null
    }

    fun openTerminal(dir: String) {
        val session = TerminalSession("term_" + (++terminalSeq), dir)
        terminalSessions = terminalSessions + session
        applyActiveTerminalId(session.clientId)
        startTerminalConnection(session, fresh = true)
    }

    /** Leave the terminal screen without stopping its PTY; it stays available in the background bar. */
    fun minimizeTerminal() {
        applyActiveTerminalId(null)
    }

    /** Open a terminal that was sent to the background; reconnects if its stream was paused or lost. */
    fun focusTerminal(session: TerminalSession) {
        if (session.deleted || terminalSessions.none { it.clientId == session.clientId }) return
        applyActiveTerminalId(session.clientId)
        session.rev++
        if (!session.exited && !session.connected && !session.connecting) reconnectTerminal(session)
    }

    /** Retry creating/connecting the terminal after an error. */
    fun retryTerminal(session: TerminalSession) {
        if (session.deleted || session.exited) return
        closeTerminalSocket(session)
        if (session.ptyId.isNullOrBlank()) {
            session.status = "Запуск терминала…"
            startTerminalConnection(session, fresh = true)
        } else {
            reconnectTerminal(session)
        }
    }

    private fun reconnectTerminal(session: TerminalSession) {
        if (session.deleted || session.exited || session.connecting) return
        closeTerminalSocket(session)
        val id = session.ptyId
        if (id.isNullOrBlank()) {
            startTerminalConnection(session, fresh = true)
        } else {
            synchronized(session.screen) {
                session.screen.clear()
                session.rev++
            }
            startTerminalConnection(session, fresh = false)
        }
    }

    /** Stop a terminal process and remove its PTY on the computer (DELETE /api/pty/{id}). */
    fun stopTerminal(session: TerminalSession) {
        if (session.deleted) return
        session.deleted = true
        closeTerminalSocket(session)
        val pid = session.ptyId
        session.ptyId = null
        session.exited = true
        session.status = "Остановлен"
        terminalSessions = terminalSessions.filterNot { it.clientId == session.clientId }
        if (activeTerminalId == session.clientId) applyActiveTerminalId(null)
        if (!pid.isNullOrBlank()) {
            viewModelScope.launch { withContext(Dispatchers.IO) { api.deletePty(pid) } }
        }
        notice = "Терминал остановлен"
    }

    fun sendTerminalInput(session: TerminalSession, data: String) {
        val ws = session.socket
        if (ws != null && session.connected && !session.deleted) ws.send(data)
        else notice = "Терминал ещё не подключён"
    }

    fun clearTerminalScreen(session: TerminalSession) {
        synchronized(session.screen) {
            session.screen.clear()
            session.rev++
        }
    }

    private fun startTerminalConnection(session: TerminalSession, fresh: Boolean) {
        if (session.deleted || session.exited || session.connecting) return
        session.connecting = true
        session.connected = false
        session.status = if (fresh) "Запуск терминала…" else "Подключение…"
        val gen = ++session.generation
        val dir = session.directory
        viewModelScope.launch {
            var createdPty: String? = null
            try {
                val prepared = withContext(Dispatchers.IO) {
                    val ptyId = if (fresh) {
                        val created = api.createPty(
                            command = "powershell.exe",
                            args = listOf("-NoLogo", "-NoProfile"),
                            cwd = dir.ifBlank { null },
                            title = "Терминал",
                        ) ?: error("PTY не создан")
                        createdPty = created.id
                        created.id
                    } else {
                        session.ptyId ?: error("PTY не создан")
                    }
                    val ticket = api.ptyTicket(ptyId)
                    if (ticket.isBlank()) error("Сервер не выдал ticket для терминала")
                    val url = api.ptySocketUrl(ptyId, ticket) ?: error("Некорректный адрес WebSocket")
                    runCatching { api.resizePty(ptyId, 40, 120) }
                    ptyId to url
                }
                if (session.deleted || session.generation != gen) {
                    if (fresh) createdPty?.let { pid -> withContext(Dispatchers.IO) { api.deletePty(pid) } }
                    return@launch
                }
                val (ptyId, url) = prepared
                if (fresh) session.ptyId = ptyId
                connectTerminalSocket(session, url, gen)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (fresh) createdPty?.let { pid -> withContext(Dispatchers.IO) { api.deletePty(pid) } }
                if (session.deleted || session.generation != gen) return@launch
                if (!fresh && e is ApiException && e.status == 404) session.ptyId = null
                session.connecting = false
                session.connected = false
                session.status = "Ошибка: " + (e.message ?: "не удалось запустить терминал")
            }
        }
    }

    private fun connectTerminalSocket(session: TerminalSession, url: String, gen: Int) {
        val ws = api.openWebSocket(url, object : okhttp3.WebSocketListener() {
            override fun onOpen(webSocket: okhttp3.WebSocket, response: okhttp3.Response) {
                terminalHandler.post {
                    if (session.deleted || session.generation != gen) {
                        runCatching { webSocket.close(1000, "bye") }
                        return@post
                    }
                    session.connecting = false
                    session.connected = true
                    session.status = "Подключено"
                }
            }

            override fun onMessage(webSocket: okhttp3.WebSocket, text: String) {
                if (session.deleted || session.generation != gen) return
                runCatching {
                    terminalWorkExecutor.execute {
                        val current = synchronized(session.screen) {
                            if (session.deleted || session.generation != gen) false
                            else {
                                session.screen.feed(text)
                                true
                            }
                        }
                        // Only the visible terminal bumps Compose state; a minimized one is redrawn on focus.
                        if (current && activeTerminalIdForWorker == session.clientId &&
                            session.revPostPending.compareAndSet(false, true)
                        ) {
                            terminalHandler.post {
                                session.revPostPending.set(false)
                                if (session.deleted || session.generation != gen) return@post
                                if (activeTerminalId == session.clientId) session.rev++
                            }
                        }
                    }
                }
            }

            override fun onMessage(webSocket: okhttp3.WebSocket, bytes: okio.ByteString) {
                // binary frames carry pty metadata (cursor marker), not screen output
            }

            override fun onClosed(webSocket: okhttp3.WebSocket, code: Int, reason: String) {
                terminalHandler.post {
                    if (session.deleted || session.generation != gen) return@post
                    session.connecting = false
                    session.connected = false
                    session.exited = true
                    session.status = "Сессия завершена"
                }
            }

            override fun onFailure(webSocket: okhttp3.WebSocket, t: Throwable, response: okhttp3.Response?) {
                terminalHandler.post {
                    if (session.deleted || session.generation != gen) return@post
                    session.connecting = false
                    session.connected = false
                    session.status = "Соединение потеряно: " + (t.message ?: "ошибка сети")
                }
            }
        })
        session.socket = ws
    }

    private fun closeTerminalSocket(session: TerminalSession) {
        session.generation++
        session.connecting = false
        session.connected = false
        val ws = session.socket
        session.socket = null
        if (ws != null) runCatching { ws.close(1000, "bye") }
    }

    /** Pause terminal streams in the app background; the PTYs keep running and are reattached on return. */
    private fun pauseTerminalSockets() {
        for (s in terminalSessions) {
            if (s.deleted || s.exited) continue
            if (s.socket != null || s.connecting) {
                closeTerminalSocket(s)
                s.status = "Приостановлено"
            }
        }
    }

    private fun resumeActiveTerminal() {
        val s = activeTerminal ?: return
        if (!s.deleted && !s.exited && !s.connected && !s.connecting) reconnectTerminal(s)
    }

    /** Clear all terminal sessions and best-effort delete their PTYs on the server that owned them. */
    private fun clearTerminalSessions() {
        if (terminalSessions.isEmpty()) return
        val oldUrl = settings.serverUrl
        val oldPw = settings.password
        val ids = ArrayList<String>()
        for (s in terminalSessions) {
            s.deleted = true
            s.generation++
            s.connecting = false
            s.connected = false
            val ws = s.socket
            s.socket = null
            if (ws != null) runCatching { ws.close(1000, "bye") }
            s.ptyId?.let { ids += it }
            s.ptyId = null
        }
        terminalSessions = emptyList()
        applyActiveTerminalId(null)
        if (ids.isNotEmpty() && oldUrl.isNotBlank()) {
            viewModelScope.launch {
                val stale = ApiClient({ oldUrl }, { oldPw })
                withContext(Dispatchers.IO) { ids.forEach { runCatching { stale.deletePty(it) } } }
            }
        }
    }

    /** Import a session from an exported JSON document and refresh the list. */
    fun importSession(json: String, onDone: (String?) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val newId = withContext(Dispatchers.IO) { api.importSession(json) }
                notice = "Сессия импортирована"
                scheduleSessionsRefresh(300)
                onDone(newId.takeIf { it.isNotBlank() })
            } catch (e: Exception) {
                notice = e.message ?: "Не удалось импортировать сессию"
                onDone(null)
            }
        }
    }

    fun dismissNotice() {
        notice = null
    }

    fun dismissRunError() {
        runError = null
    }

    fun dismissChatError() {
        chatError = null
    }

    // =======================================================================
    // Forms, inbox, diff / revert, drafts, saved permissions, notifications
    // =======================================================================

    fun replyForm(form: FormInfo, answer: JSONObject) {
        forms = forms.filter { it.id != form.id }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { api.replyForm(form.sessionID, form.id, answer) }
                notice = "Ответ отправлен"
            } catch (e: Exception) {
                forms = (forms + form).distinctBy { it.id }
                notice = e.message ?: "Не удалось ответить на форму"
            }
        }
    }

    fun cancelForm(form: FormInfo) {
        forms = forms.filter { it.id != form.id }
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { api.cancelForm(form.sessionID, form.id) } }
        }
    }

    fun refreshInbox() {
        val id = currentSessionId ?: return
        viewModelScope.launch { refreshFormsAndInbox(id) }
    }

    /** Ask the server to deliver a queued inbox message before the next model call. */
    fun boostInbox(item: InboxItem) {
        val id = currentSessionId ?: return
        inbox = inbox.map { if (it.id == item.id) it.copy(delivery = "steer") else it }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { api.setInboxDelivery(id, item.id, "steer") }
            } catch (e: Exception) {
                notice = e.message ?: "Не удалось отправить сразу"
                refreshInbox()
            }
        }
    }

    fun deleteInbox(item: InboxItem) {
        val id = currentSessionId ?: return
        inbox = inbox.filter { it.id != item.id }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { api.deleteInbox(id, item.id) }
            } catch (e: Exception) {
                notice = e.message ?: "Не удалось удалить из очереди"
                refreshInbox()
            }
        }
    }

    suspend fun sessionDiff(id: String): List<FileDiff> = withContext(Dispatchers.IO) { api.sessionDiff(id) }

    /**
     * Revert the file changes produced by [messageID]: stage a revert (files included) and
     * commit it in one go, then reload the transcript and session list.
     */
    fun revertFromMessage(messageID: String) {
        val id = currentSessionId ?: return
        viewModelScope.launch {
            var staged = false
            try {
                withContext(Dispatchers.IO) { api.stageRevert(id, messageID, files = true) }
                staged = true
                withContext(Dispatchers.IO) { api.commitRevert(id) }
                notice = "Правки отменены"
                scheduleResync()
                scheduleSessionsRefresh(400)
            } catch (e: Exception) {
                if (staged) runCatching { withContext(Dispatchers.IO) { api.clearRevert(id) } }
                notice = e.message ?: "Не удалось отменить правки"
            }
        }
    }

    fun clearRevert() {
        val id = currentSessionId ?: return
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { api.clearRevert(id) } }
        }
    }

    fun loadSavedPermissions() {
        if (savedPermissionsLoading) return
        savedPermissionsLoading = true
        viewModelScope.launch {
            try {
                savedPermissions = withContext(Dispatchers.IO) { api.listSavedPermissions() }
            } catch (e: Exception) {
                notice = e.message ?: "Не удалось загрузить разрешения"
            } finally {
                savedPermissionsLoading = false
            }
        }
    }

    fun deleteSavedPermission(id: String) {
        val backup = savedPermissions
        savedPermissions = savedPermissions.filter { it.id != id }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { api.deleteSavedPermission(id) }
                notice = "Разрешение отозвано"
            } catch (e: Exception) {
                savedPermissions = backup
                notice = e.message ?: "Не удалось отозвать разрешение"
            }
        }
    }

    var transcribing by mutableStateOf(false)
        private set
    var speakingText by mutableStateOf<String?>(null)
        private set
    /** Identity of the UI item currently being spoken (message id or turn id), for O(1) checks. */
    var speakingId by mutableStateOf<String?>(null)
        private set
    private var speechPlayer: android.media.MediaPlayer? = null
    private var speechTrack: android.media.AudioTrack? = null
    private var speechFile: java.io.File? = null
    private var speakJob: Job? = null
    private var systemTts: android.speech.tts.TextToSpeech? = null
    private var systemTtsReady = false
    private var systemTtsIniting = false
    private var pendingSystemSpeech: String? = null
    private var systemSpeechGen = 0
    private var systemSpeechLeft = 0

    fun stopSpeak() {
        speakJob?.cancel()
        speakJob = null
        systemSpeechGen++
        systemSpeechLeft = 0
        pendingSystemSpeech = null
        runCatching { systemTts?.stop() }
        runCatching { speechTrack?.pause() }
        runCatching { speechTrack?.flush() }
        runCatching { speechTrack?.release() }
        speechTrack = null
        runCatching { speechPlayer?.stop() }
        runCatching { speechPlayer?.release() }
        speechPlayer = null
        runCatching { speechFile?.delete() }
        speechFile = null
        speakingText = null
        speakingId = null
    }

    private fun clearSpeaking(text: String) {
        if (speakingText == text) {
            speakingText = null
            speakingId = null
        }
    }

    private fun splitTtsChunks(text: String, maxChars: Int = 3000): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val out = ArrayList<String>()
        var start = 0
        while (start < text.length) {
            var end = minOf(start + maxChars, text.length)
            if (end < text.length) {
                val nl = text.lastIndexOf('\n', end - 1)
                val dot = maxOf(
                    text.lastIndexOf('.', end - 1),
                    text.lastIndexOf('!', end - 1),
                    text.lastIndexOf('?', end - 1),
                )
                val brk = maxOf(nl, dot)
                if (brk > start + maxChars / 2) end = brk + 1
            }
            text.substring(start, end).trim().takeIf { it.isNotEmpty() }?.let { out.add(it) }
            start = end
        }
        return out
    }

    private fun systemTtsFailed(gen: Int, text: String, silent: Boolean = false) {
        if (gen != systemSpeechGen) return
        systemSpeechLeft = 0
        clearSpeaking(text)
        if (!silent) notice = "Не удалось озвучить ответ системным TTS"
    }

    private fun startSystemSpeak(text: String) {
        val tts = systemTts
        if (tts == null || !systemTtsReady) {
            clearSpeaking(text)
            notice = "Системный синтез речи недоступен на устройстве"
            return
        }
        val clean = text.trim()
        if (clean.isEmpty()) {
            clearSpeaking(text)
            return
        }
        val cyrillic = clean.any { it in '\u0400'..'\u04FF' }
        var lang = tts.setLanguage(if (cyrillic) java.util.Locale("ru", "RU") else java.util.Locale.getDefault())
        if (lang == android.speech.tts.TextToSpeech.LANG_MISSING_DATA ||
            lang == android.speech.tts.TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            lang = tts.setLanguage(java.util.Locale.getDefault())
        }
        if (lang == android.speech.tts.TextToSpeech.LANG_MISSING_DATA ||
            lang == android.speech.tts.TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            clearSpeaking(text)
            notice = "На устройстве нет русского голоса TTS (Настройки Android → Синтез речи)"
            return
        }
        val chunks = splitTtsChunks(clean)
        if (chunks.isEmpty()) {
            clearSpeaking(text)
            return
        }
        systemSpeechGen++
        val gen = systemSpeechGen
        systemSpeechLeft = chunks.size
        tts.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) {
                if (!utteranceId.orEmpty().startsWith("sys_${gen}_")) return
                if (gen != systemSpeechGen) return
                systemSpeechLeft--
                if (systemSpeechLeft <= 0) clearSpeaking(text)
            }

            override fun onError(utteranceId: String?) = systemTtsFailed(gen, text)
            override fun onError(utteranceId: String?, errorCode: Int) = systemTtsFailed(gen, text)
            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                if (utteranceId.orEmpty().startsWith("sys_${gen}_")) systemTtsFailed(gen, text, silent = true)
            }
        })
        val params = android.os.Bundle()
        params.putInt(android.speech.tts.TextToSpeech.Engine.KEY_PARAM_STREAM, android.media.AudioManager.STREAM_MUSIC)
        chunks.forEachIndexed { index, chunk ->
            val mode = if (index == 0) android.speech.tts.TextToSpeech.QUEUE_FLUSH else android.speech.tts.TextToSpeech.QUEUE_ADD
            val code = tts.speak(chunk, mode, params, "sys_${gen}_$index")
            if (code != android.speech.tts.TextToSpeech.SUCCESS) {
                systemTtsFailed(gen, text)
                return
            }
        }
    }

    private fun speakWithSystemTts(text: String, id: String?) {
        if (text.isBlank()) return
        stopSpeak()
        speakingText = text
        speakingId = id
        if (systemTts != null && systemTtsReady) {
            startSystemSpeak(text)
            return
        }
        pendingSystemSpeech = text
        if (systemTtsIniting) return
        systemTtsIniting = true
        var created: android.speech.tts.TextToSpeech? = null
        created = android.speech.tts.TextToSpeech(appContext) { status ->
            systemTtsIniting = false
            val pending = pendingSystemSpeech
            pendingSystemSpeech = null
            if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                systemTts = created
                systemTtsReady = true
                if (pending != null && speakingText == pending) startSystemSpeak(pending)
            } else {
                systemTtsReady = false
                if (pending != null) clearSpeaking(pending)
                if (pending != null) notice = "Системный синтез речи недоступен на устройстве"
            }
        }
    }

    /**
     * Plays 16-bit mono PCM (WAV decoded by decodeWavTo16k) through AudioTrack directly.
     * MediaPlayer rejects/crops some WAV streams on certain phones, while AudioTrack takes
     * raw PCM reliably; the completion marker clears [speakingText].
     */
    private suspend fun playPcm16(text: String, wav16: ByteArray, sampleRate: Int) {
        if (wav16.size <= 44) throw IllegalStateException("Сервер вернул пустое аудио")
        val pcm = wav16.copyOfRange(44, wav16.size)
        val frames = pcm.size / 2
        if (frames <= 0) throw IllegalStateException("Сервер вернул пустое аудио")
        val minBuf = android.media.AudioTrack.getMinBufferSize(
            sampleRate,
            android.media.AudioFormat.CHANNEL_OUT_MONO,
            android.media.AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) throw IllegalStateException("Аудиовыход недоступен")
        val track = android.media.AudioTrack.Builder()
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setAudioFormat(
                android.media.AudioFormat.Builder()
                    .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(android.media.AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minBuf * 2, 8192))
            .build()
        if (track.state != android.media.AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            throw IllegalStateException("Не удалось инициализировать аудиовыход")
        }
        speechTrack = track
        track.setNotificationMarkerPosition(frames)
        track.setPlaybackPositionUpdateListener(
            object : android.media.AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(t: android.media.AudioTrack) {
                    if (speechTrack === t) speechTrack = null
                    clearSpeaking(text)
                    runCatching { t.release() }
                }

                override fun onPeriodicNotification(t: android.media.AudioTrack) = Unit
            },
            android.os.Handler(android.os.Looper.getMainLooper()),
        )
        track.play()
        var offset = 0
        var failed = false
        withContext(Dispatchers.IO) {
            while (offset < pcm.size) {
                if (speakingText != text || speechTrack !== track) break
                val chunk = minOf(16_384, pcm.size - offset)
                val written = track.write(pcm, offset, chunk, android.media.AudioTrack.WRITE_BLOCKING)
                if (written <= 0) {
                    failed = true
                    break
                }
                offset += written
            }
        }
        if (failed) {
            if (speechTrack === track) speechTrack = null
            clearSpeaking(text)
            runCatching { track.stop() }
            runCatching { track.release() }
            throw IllegalStateException("Не удалось воспроизвести озвучку")
        }
    }

    /**
     * Read a message aloud with the selected TTS provider (OpenCode server model or DeepSeek TTS);
     * second tap stops it. [id] identifies the UI item being spoken.
     */
    fun toggleSpeak(text: String, id: String? = null) {
        if ((id != null && speakingId == id) || (id == null && speakingText == text)) {
            stopSpeak()
            return
        }
        if (text.isBlank()) return
        val provider = pro.opencode.mobile.data.TtsProviders.normalize(ttsProvider)
        if (provider == pro.opencode.mobile.data.TtsProviders.SYSTEM) {
            speakWithSystemTts(text, id)
            return
        }
        val selectedModel = pro.opencode.mobile.data.parseVoiceModelKey(ttsModel)
        when (provider) {
            pro.opencode.mobile.data.TtsProviders.DEEPSEEK -> if (deepseekApiKey.isBlank()) {
                notice = "Укажите API-ключ DeepSeek в настройках: Чат → Озвучка ответов"
                return
            }
            pro.opencode.mobile.data.TtsProviders.KIE -> if (kieApiKey.isBlank()) {
                notice = "Укажите API-ключ KIE в настройках: Чат → Озвучка ответов"
                return
            }
        }
        stopSpeak()
        speakingText = text
        speakingId = id
        val voice = ttsVoice
        val key = deepseekApiKey
        val kieKey = kieApiKey
        val kieModel = kieTtsModel.ifBlank { pro.opencode.mobile.data.KIE_DEFAULT_TTS_MODEL }
        speakJob = viewModelScope.launch {
            var audioFile: java.io.File? = null
            try {
                val model = if (provider == pro.opencode.mobile.data.TtsProviders.OPENCODE) {
                    resolveServerVoiceModel(
                        selectedModel,
                        listOf(pro.opencode.mobile.data.VOICE_MODEL_TYPE_SPEECH),
                        isTts = true,
                    )
                } else null
                if (provider == pro.opencode.mobile.data.TtsProviders.OPENCODE && model == null) {
                    throw IllegalStateException("Нужна модель с поддержкой озвучки речи (TTS). Выберите её в настройках: Чат → Озвучка ответов")
                }
                val (bytes, ext) = withContext(Dispatchers.IO) {
                    when (provider) {
                        pro.opencode.mobile.data.TtsProviders.DEEPSEEK ->
                            api.synthesizeDeepSeek(key, text, voice) to "wav"
                        pro.opencode.mobile.data.TtsProviders.KIE ->
                            api.synthesizeKie(kieKey, kieModel, text.take(4000)) to "mp3"
                        else ->
                            api.speech(model!!, text.take(4000)) to "mp3"
                    }
                }
                if (bytes.isEmpty()) throw IllegalStateException("Сервер вернул пустое аудио")
                val isWav = bytes.size >= 12 &&
                    String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                    String(bytes, 8, 4, Charsets.US_ASCII) == "WAVE"
                if (isWav) {
                    // Decode WAV to 16 kHz mono PCM and play via AudioTrack (avoids MediaPlayer
                    // system errors on some phones; unlike MediaPlayer this does not leave
                    // speakingText stuck if the decoder fails silently).
                    val wav16 = withContext(Dispatchers.IO) {
                        pro.opencode.mobile.data.decodeWavTo16k(bytes)
                    } ?: throw IllegalStateException("Не удалось разобрать WAV от DeepSeek TTS")
                    playPcm16(text, wav16.bytes, wav16.sampleRate)
                    return@launch
                }
                // Unique file per request: a cancelled request must never overwrite the new audio.
                val f = java.io.File(appContext.cacheDir, "tts_reply_${System.nanoTime()}.$ext")
                audioFile = f
                withContext(Dispatchers.IO) { f.writeBytes(bytes) }
                if (speakingText != text) return@launch
                speechFile = f
                val mp = android.media.MediaPlayer()
                mp.setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                mp.setDataSource(f.absolutePath)
                fun cleanup(p: android.media.MediaPlayer) {
                    if (speechPlayer === p) speechPlayer = null
                    if (speechFile === f) speechFile = null
                    runCatching { p.release() }
                    runCatching { f.delete() }
                }
                mp.setOnCompletionListener { done ->
                    clearSpeaking(text)
                    cleanup(done)
                }
                mp.setOnErrorListener { err, what, extra ->
                    val active = speechPlayer === err && speakingText == text
                    clearSpeaking(text)
                    cleanup(err)
                    if (active) notice = "Не удалось воспроизвести озвучку (код $what/$extra)"
                    true
                }
                mp.setOnPreparedListener { ready ->
                    if (speechPlayer !== ready || speakingText != text) {
                        cleanup(ready)
                    } else {
                        ready.start()
                    }
                }
                speechPlayer = mp
                mp.prepareAsync()
            } catch (e: CancellationException) {
                audioFile?.let { runCatching { it.delete() } }
                clearSpeaking(text)
                throw e
            } catch (e: Exception) {
                audioFile?.let { runCatching { it.delete() } }
                clearSpeaking(text)
                val raw = e.message ?: ""
                notice = when {
                    provider == pro.opencode.mobile.data.TtsProviders.DEEPSEEK ||
                        provider == pro.opencode.mobile.data.TtsProviders.KIE ->
                        raw.ifBlank { "Не удалось озвучить ответ" }
                    raw.contains("UnsupportedModelError", true) || raw.contains("speech", true) || raw.contains("tts", true) ->
                        "Нужна модель с поддержкой озвучки речи (TTS). Выберите её в настройках: Чат → Озвучка ответов"
                    else -> raw.ifBlank { "Не удалось озвучить ответ" }
                }
            }
        }
    }

    /** Save a base64 attachment into the project folder via fs/write (binary-safe). */
    fun saveAttachmentToProject(rootDir: String, relPath: String, base64: String) {
        if (relPath.isBlank()) {
            notice = "Укажите путь в проекте"
            return
        }
        viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    if (LocalMedia.isRef(base64)) {
                        LocalMedia.readBytes(base64) ?: throw IllegalStateException("Вложение больше не доступно")
                    } else {
                        android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
                    }
                }
                withContext(Dispatchers.IO) { api.fsWriteBytes(rootDir.ifBlank { null }, relPath.trim(), bytes) }
                notice = "Сохранено в проект: ${relPath.trim()}"
            } catch (e: Exception) {
                notice = e.message ?: "Не удалось сохранить вложение в проект"
            }
        }
    }

    /** Send the same user message again as a new turn. */
    /** Resolve a stored attachment (inline base64 or a local media file ref) for sending. */
    private fun uiAttachmentFromInfo(f: AttachmentInfo): UiAttachment? {
        val raw = f.data ?: return null
        val b64 = if (LocalMedia.isRef(raw)) LocalMedia.readBase64(raw) else raw
        if (b64.isNullOrBlank()) return null
        return UiAttachment(f.name ?: "file", f.mime ?: "application/octet-stream", b64)
    }

    fun resendMessage(msg: UiMessage) {
        val atts = msg.files.mapNotNull(::uiAttachmentFromInfo)
        if (msg.text.isBlank() && atts.isEmpty()) return
        sendMessage(msg.text, atts)
    }

    /**
     * Edit a user message: revert the session to just before it (stage + commit without touching
     * project files), drop the local tail and send the edited text with the same attachments.
     */
    fun editAndResend(messageID: String, newText: String) {
        val id = currentSessionId ?: return
        val original = messages.firstOrNull { it.id == messageID } ?: return
        val atts = original.files.mapNotNull(::uiAttachmentFromInfo)
        if (newText.isBlank() && atts.isEmpty()) return
        viewModelScope.launch {
            var staged = false
            try {
                withContext(Dispatchers.IO) { api.stageRevert(id, messageID, files = false) }
                staged = true
                withContext(Dispatchers.IO) { api.commitRevert(id) }
                val idx = messages.indexOfFirst { it.id == messageID }
                if (idx >= 0) messages = messages.take(idx)
                runError = null
                chatError = null
                scheduleResync()
                scheduleSessionsRefresh(400)
                sendMessage(newText.trim(), atts)
            } catch (e: Exception) {
                if (staged) runCatching { withContext(Dispatchers.IO) { api.clearRevert(id) } }
                notice = e.message ?: "Не удалось изменить сообщение"
            }
        }
    }

    /**
     * Reset the session to before [messageID]: revert staged and committed (with or without
     * reverting file changes), drop the local tail and resync with the server.
     */
    fun resetToMessage(messageID: String, revertFiles: Boolean) {
        val id = currentSessionId ?: return
        viewModelScope.launch {
            var staged = false
            try {
                withContext(Dispatchers.IO) { api.stageRevert(id, messageID, files = revertFiles) }
                staged = true
                withContext(Dispatchers.IO) { api.commitRevert(id) }
                val idx = messages.indexOfFirst { it.id == messageID }
                if (idx >= 0) messages = messages.take(idx)
                runError = null
                chatError = null
                notice = "Сессия сброшена до этого момента"
                scheduleResync()
                scheduleSessionsRefresh(400)
            } catch (e: Exception) {
                if (staged) runCatching { withContext(Dispatchers.IO) { api.clearRevert(id) } }
                notice = e.message ?: "Не удалось сбросить сессию"
            }
        }
    }

    /** Export the open session as a JSON file and offer the system share sheet. */
    fun exportSession(sessionId: String) {
        viewModelScope.launch {
            try {
                val json = withContext(Dispatchers.IO) { api.exportSession(sessionId) }
                val exportDir = java.io.File(appContext.cacheDir, "open").apply { mkdirs() }
                val f = java.io.File(exportDir, "opencode-session-${sessionId.take(12)}.json")
                withContext(Dispatchers.IO) { f.writeText(json) }
                pro.opencode.mobile.util.shareCachedFile(appContext, f, "application/json", "Экспорт сессии")
            } catch (e: Exception) {
                notice = e.message ?: "Не удалось экспортировать сессию"
            }
        }
    }

    /**
     * Voice input: transcribe the recorded file with the selected provider and return the
     * recognized text (or null). OpenCode uses the session's audio-capable model; DeepSeek
     * and Google receive a local 16 kHz mono WAV, and all provider errors become friendly notices.
     */
    fun transcribeAudio(audioPath: String, mime: String, onResult: (String?) -> Unit) {
        if (transcribing) return
        val provider = pro.opencode.mobile.data.VoiceProviders.normalize(voiceProvider)
        val selectedModel = pro.opencode.mobile.data.parseVoiceModelKey(voiceModel)
        if (provider == pro.opencode.mobile.data.VoiceProviders.DEEPSEEK && deepseekApiKey.isBlank()) {
            notice = "Укажите API-ключ DeepSeek в настройках: Чат → Распознавание речи"
            runCatching { java.io.File(audioPath).delete() }
            onResult(null)
            return
        }
        if (provider == pro.opencode.mobile.data.VoiceProviders.GOOGLE && googleApiKey.isBlank()) {
            notice = "Укажите API-ключ Google в настройках: Чат → Распознавание речи"
            runCatching { java.io.File(audioPath).delete() }
            onResult(null)
            return
        }
        if (provider == pro.opencode.mobile.data.VoiceProviders.KIE && kieApiKey.isBlank()) {
            notice = "Укажите API-ключ KIE в настройках: Чат → Распознавание речи"
            runCatching { java.io.File(audioPath).delete() }
            onResult(null)
            return
        }
        val tinyLangCode = tinyAsrLanguage
        if (provider == pro.opencode.mobile.data.VoiceProviders.TINYASR) {
            val lang = pro.opencode.mobile.data.TinyAsrCatalog.language(tinyLangCode)
            if (!pro.opencode.mobile.data.TinyAsrStore.isModelInstalled(appContext, lang.modelId)) {
                notice = "Скачайте модель tinyasr для языка «${lang.title}»: Настройки → Чат → Распознавание речи"
                runCatching { java.io.File(audioPath).delete() }
                onResult(null)
                return
            }
        }
        transcribing = true
        viewModelScope.launch {
            try {
                val model = if (provider == pro.opencode.mobile.data.VoiceProviders.OPENCODE) {
                    resolveServerVoiceModel(
                        selectedModel,
                        listOf(pro.opencode.mobile.data.VOICE_MODEL_TYPE_TRANSCRIPTION),
                        isTts = false,
                    )
                } else null
                if (provider == pro.opencode.mobile.data.VoiceProviders.OPENCODE && model == null) {
                    throw IOException("Нужна модель для распознавания речи. Выберите её в настройках: Чат → Распознавание речи")
                }
                val kieKey = kieApiKey
                val kieModel = kieVoiceModel.ifBlank { pro.opencode.mobile.data.KIE_DEFAULT_TRANSCRIPTION_MODEL }
                val text = withContext(Dispatchers.IO) {
                    when (provider) {
                        pro.opencode.mobile.data.VoiceProviders.TINYASR -> {
                            val wav = pro.opencode.mobile.data.AudioDecoder.decodeToWav16k(audioPath)
                                ?: throw IOException("Не удалось подготовить аудио для tinyasr")
                            val pcm = pro.opencode.mobile.data.wavPcm16ToFloat(wav.bytes)
                            if (pcm.isEmpty()) throw IOException("В записи нет звука")
                            pro.opencode.mobile.data.TinyAsrEngine.transcribe(appContext, tinyLangCode, pcm)
                        }
                        pro.opencode.mobile.data.VoiceProviders.DEEPSEEK -> {
                            val wav = pro.opencode.mobile.data.AudioDecoder.decodeToWav16k(audioPath)
                                ?: throw IOException("Не удалось подготовить аудио для DeepSeek")
                            if (wav.bytes.size > pro.opencode.mobile.data.DEEPSEEK_ASR_MAX_BYTES)
                                throw IOException("Запись больше 8 МБ — сократите её")
                            api.transcribeDeepSeek(deepseekApiKey, wav.bytes)
                        }
                        pro.opencode.mobile.data.VoiceProviders.GOOGLE -> {
                            val wav = pro.opencode.mobile.data.AudioDecoder.decodeToWav16k(audioPath)
                                ?: throw IOException("Не удалось подготовить аудио для Google Speech")
                            api.transcribeGoogle(googleApiKey, googleSpeechLanguage, wav.bytes, wav.sampleRate)
                        }
                        pro.opencode.mobile.data.VoiceProviders.KIE -> {
                            val wav = pro.opencode.mobile.data.AudioDecoder.decodeToWav16k(audioPath)
                                ?: throw IOException("Не удалось подготовить аудио для KIE")
                            api.transcribeKie(kieKey, kieModel, wav.bytes)
                        }
                        else -> {
                            val bytes = java.io.File(audioPath).readBytes()
                            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                            api.transcribe(model!!, b64, mime)
                        }
                    }
                }
                if (text.isBlank()) notice = "Речь не распознана"
                onResult(text.ifBlank { null })
            } catch (e: Exception) {
                val raw = e.message ?: ""
                notice = when {
                    provider == pro.opencode.mobile.data.VoiceProviders.OPENCODE &&
                        (raw.contains("transcription", true) || raw.contains("audio input", true)) ->
                        "Нужна модель с поддержкой расшифровки речи (сейчас выбрана обычная чат-модель)"
                    else -> raw.ifBlank { "Не удалось распознать речь" }
                }
                onResult(null)
            } finally {
                transcribing = false
                runCatching { java.io.File(audioPath).delete() }
            }
        }
    }

    // ---- drafts ------------------------------------------------------------

    private val draftJobs = HashMap<String, Job>()
    private val pendingDrafts = HashMap<String, String>()

    fun draftFor(sessionId: String): String =
        if (pendingDrafts.containsKey(sessionId)) pendingDrafts[sessionId].orEmpty() else settings.draft(sessionId)

    /** Updates the in-memory draft immediately; the SharedPreferences write is debounced. */
    fun saveDraft(sessionId: String, text: String) {
        if (sessionId.isBlank()) return
        pendingDrafts[sessionId] = text
        draftJobs.remove(sessionId)?.cancel()
        draftJobs[sessionId] = viewModelScope.launch {
            delay(300)
            draftJobs.remove(sessionId)
            flushDraftNow(sessionId)
        }
    }

    private fun flushDraftNow(sessionId: String) {
        val text = pendingDrafts.remove(sessionId) ?: return
        settings.setDraft(sessionId, text)
    }

    /** Writes any pending draft of [sessionId] to preferences right away. */
    fun flushDraft(sessionId: String) {
        if (sessionId.isBlank()) return
        draftJobs.remove(sessionId)?.cancel()
        flushDraftNow(sessionId)
    }

    fun flushDrafts() {
        for (id in pendingDrafts.keys.toList()) flushDraft(id)
    }

    // ---- settings-backed additions -----------------------------------------

    fun changeNotificationsEnabled(v: Boolean) {
        notificationsEnabled = v
        settings.notificationsEnabled = v
    }

    fun changeBackgroundWorkMinutes(v: Int) {
        backgroundWorkMinutes = v
        settings.backgroundWorkMinutes = v
    }

    fun changeBackgroundSyncChat(v: Boolean) {
        backgroundSyncChat = v
        settings.backgroundSyncChat = v
    }

    fun changeHideEmptyProjects(v: Boolean) {
        hideEmptyProjects = v
        settings.hideEmptyProjects = v
    }

    fun changeAutoArchiveDays(days: Int) {
        val n = if (days in SettingsStore.AUTO_ARCHIVE_DAY_OPTIONS) days else 0
        autoArchiveDays = n
        settings.autoArchiveDays = n
        if (n > 0) autoArchiveOldSessions()
    }

    fun toggleFavoriteProject(id: String) {
        favoriteProjects = if (favoriteProjects.contains(id)) favoriteProjects - id else favoriteProjects + id
        settings.favoriteProjects = favoriteProjects
    }

    /** Hide/show a project in the Projects tab without touching its sessions or folder. */
    fun toggleProjectHidden(id: String) {
        if (id.isBlank()) return
        hiddenProjects = if (id in hiddenProjects) hiddenProjects - id else hiddenProjects + id
        settings.hiddenProjects = hiddenProjects
    }

    /** Remove a project from the app and delete all its root sessions (and subagent trees) on the server. */
    fun deleteProject(project: ProjectInfo) {
        val pid = project.id
        if (pid.isBlank()) return
        viewModelScope.launch {
            val ids = LinkedHashSet<String>()
            sessions.forEach { if (it.projectID == pid) ids.add(it.id) }
            // Fetch every root session of this project from the server too; validate projectID
            // in case the server ignores the project filter.
            runCatching {
                var cursor: String? = null
                var pages = 0
                do {
                    val page = withContext(Dispatchers.IO) {
                        api.listSessions(limit = 200, parentID = "null", project = pid, cursor = cursor, order = "desc")
                    }
                    page.data.forEach { s -> if (s.projectID == pid) ids.add(s.id) }
                    cursor = page.nextCursor
                    pages++
                } while (cursor != null && pages < 25)
            }
            val deleted = ArrayList<String>()
            var failed = 0
            for (sid in ids) {
                val ok = withContext(Dispatchers.IO) { runCatching { api.deleteSession(sid) }.isSuccess }
                if (ok) deleted.add(sid) else failed++
            }
            val deletedSet = deleted.toSet()
            if (deletedSet.isNotEmpty()) {
                if (currentSessionId in deletedSet) closeChat()
                sessions = sessions.filter { it.id !in deletedSet }
                deletedSet.forEach { sid ->
                    purgeSessionCacheTree(sid)
                    settings.removeSessionMcpNames(sid)
                    settings.removeChatScroll(sid)
                }
                persistSessionsCache()
            }
            removedProjects = removedProjects + pid
            settings.removedProjects = removedProjects
            if (pid in hiddenProjects) {
                hiddenProjects = hiddenProjects - pid
                settings.hiddenProjects = hiddenProjects
            }
            if (pid in favoriteProjects) {
                favoriteProjects = favoriteProjects - pid
                settings.favoriteProjects = favoriteProjects
            }
            if (projectFilter == pid) projectFilter = null
            scheduleSessionsRefresh(400)
            notice = when {
                ids.isEmpty() -> "Проект удалён из приложения"
                failed == 0 -> "Проект удалён · сессий: ${deleted.size}"
                else -> "Проект скрыт · не удалось удалить сессий: $failed"
            }
        }
    }

    fun setAppForeground(v: Boolean) {
        val was = appInForeground
        appInForeground = v
        foregroundFlag = v
        if (!v) {
            flushDrafts()
            // Nothing UI-driven should keep hitting the network or recomposing while hidden.
            sessionsRefreshJob?.cancel()
            resyncJob?.cancel()
            mcpPollJob?.cancel()
            backgroundCatchupJob?.cancel()
            clearPendingDeltas()
            streamIndex.clear()
            // Idle in background: close SSE so server heartbeats don't wake the radio.
            // If a session is still running we keep SSE to deliver finish/permission/form notifications.
            if (activeSessions.isEmpty()) {
                ssePaused = true
                sseJob?.cancel()
                sseJob = null
            }
            pauseTerminalSockets()
        }
        if (v && !was && configured) {
            backgroundCatchupJob?.cancel()
            if (ssePaused || sseJob?.isActive != true) startSse()
            resumeShellOutputPolling()
            scheduleResync()
            scheduleGatewayProbe(700, force = true)
            resumeActiveTerminal()
        }
    }

    /**
     * In background keep the connection only while some session is actually running.
     * Once everything is idle the SSE stream is closed (no heartbeat traffic) and reopened
     * together with a full resync when the app returns to the foreground.
     */
    private fun pauseSseIfIdleInBackground() {
        if (appInForeground || ssePaused || activeSessions.isNotEmpty()) return
        ssePaused = true
        viewModelScope.launch {
            delay(300)
            if (!appInForeground && activeSessions.isEmpty()) {
                sseJob?.cancel()
                sseJob = null
            }
        }
    }

    fun isModelHidden(model: ModelInfo): Boolean = model.key in hiddenModels

    // Explicit expand/collapse choices for chat blocks survive lazy-list recycling,
    // scrolling and switching between sessions; only the user collapses them back.
    private val chatExpanded = mutableStateMapOf<String, Boolean>()
    private var chatCollapseAll by mutableStateOf(false)
    private val dismissedInlineErrors = mutableStateMapOf<String, Boolean>()

    fun inlineErrorVisible(key: String): Boolean = dismissedInlineErrors[key] != true

    fun dismissInlineError(key: String) {
        dismissedInlineErrors[key] = true
    }

    fun isChatNodeExpanded(key: String, default: Boolean = false): Boolean =
        chatExpanded[key] ?: if (chatCollapseAll) false else default

    fun toggleChatNodeExpanded(key: String, default: Boolean = false) {
        chatExpanded[key] = !(chatExpanded[key] ?: if (chatCollapseAll) false else default)
    }

    /** Collapse every expanded tool, reasoning block, turn group and notice in the chat. */
    fun collapseAllChatNodes() {
        chatExpanded.clear()
        chatCollapseAll = true
    }

    /** Models offered in model pickers (respects the user's hidden list). */
    fun pickerModels(): List<ModelInfo> = visibleModels(models, hiddenModels)

    fun setModelHidden(providerID: String, modelID: String, hidden: Boolean) {
        val key = "$providerID/$modelID"
        hiddenModels = if (hidden) hiddenModels + key else hiddenModels - key
        settings.hiddenModels = hiddenModels
        if (hidden && lastModel?.providerID == providerID && lastModel?.id == modelID) {
            lastModel = null
            lastModelChangedSinceLoad = true
            settings.lastModel = null
        }
    }

    private fun parentOf(sessionId: String): String? =
        sessionParents[sessionId]?.takeIf { it.isNotBlank() }
            ?: sessions.firstOrNull { it.id == sessionId }?.parentID?.takeIf { it.isNotBlank() }
            ?: currentSession?.takeIf { it.id == sessionId }?.parentID?.takeIf { it.isNotBlank() }

    private fun rootOf(sessionId: String): String {
        parentOf(sessionId)?.let { rememberSessionParent(sessionId, it) }
        return sessionTreeRoot(sessionId, sessionParents)
    }

    /** Cancel a pending finish notification and forget the finished outcome for a new work cycle. */
    private fun onExecutionStarted(sessionId: String) {
        if (sessionId.isBlank()) return
        val root = rootOf(sessionId)
        finishNotifyJobs.remove(root)?.cancel()
        if (root == sessionId) rootFinishOutcome.remove(root)
    }

    /**
     * Called on execution.succeeded/failed. Only the root session posts the "Готово" notification,
     * and only after the whole subagent tree is idle for a short quiet period: a mid-turn reply
     * (e.g. while subagents are still working and will wake the parent later) is not final.
     */
    private fun onExecutionFinished(sessionId: String, failed: Boolean, errorText: String? = null) {
        if (sessionId.isBlank()) return
        val knownRoot = run {
            val hasKnown = sessions.any { it.id == sessionId } || currentSession?.id == sessionId ||
                parentOf(sessionId) != null
            if (hasKnown) rootOf(sessionId) else null
        }
        if (knownRoot != null) {
            recordRootOutcome(knownRoot, sessionId, failed, errorText)
            scheduleFinishNotification(knownRoot)
            return
        }
        viewModelScope.launch {
            val fetched = withContext(Dispatchers.IO) { runCatching { api.getSession(sessionId) }.getOrNull() }
            val parent = fetched?.parentID?.takeIf { it.isNotBlank() }
            if (parent != null) rememberSessionParent(sessionId, parent)
            val root = if (parent != null) sessionTreeRoot(sessionId, sessionParents) else sessionId
            recordRootOutcome(root, sessionId, failed, errorText)
            scheduleFinishNotification(root)
        }
    }

    private fun recordRootOutcome(rootId: String, sourceId: String, failed: Boolean, errorText: String?) {
        if (sourceId == rootId) {
            rootFinishOutcome[rootId] = failed to errorText
        } else if (!rootFinishOutcome.containsKey(rootId)) {
            // A child finished while the root had not reported its own outcome for this cycle.
            rootFinishOutcome[rootId] = false to null
        }
    }

    private fun scheduleFinishNotification(rootId: String, delayMs: Long = 2500L) {
        if (!notificationsEnabled || rootId.isBlank()) return
        finishNotifyJobs.remove(rootId)?.cancel()
        val job = viewModelScope.launch {
            delay(delayMs)
            finishNotifyJobs.remove(rootId)
            if (!notificationsEnabled) return@launch
            // While any session of the tree is active, work is not finished yet: the parent
            // will be woken by its subagents, and the next finish event reschedules this check.
            if (sessionTreeHasActive(rootId, activeSessions, sessionParents)) return@launch
            if (sessionTreeHasActive(rootId, shellActiveSessions, sessionParents)) return@launch
            val outcome = rootFinishOutcome.remove(rootId) ?: (false to null)
            notifyRootFinished(rootId, outcome.first, outcome.second)
        }
        finishNotifyJobs[rootId] = job
    }

    /** Post the final notification for [rootId] unless the user is looking at its chat. */
    private fun notifyRootFinished(rootId: String, failed: Boolean, errorText: String?) {
        if (!notificationsEnabled || rootId.isBlank()) return
        if (rootId in subagentSessionIds) return
        if (appInForeground) {
            val viewing = currentSessionId?.let { sessionTreeRoot(it, sessionParents) == rootId } == true
            if (viewing) return
        }
        val known = sessions.firstOrNull { it.id == rootId } ?: currentSession?.takeIf { it.id == rootId }
        if (known != null) {
            if (known.parentID != null) {
                subagentSessionIds += rootId
                return
            }
            showFinishedNotification(known, failed, errorText)
            return
        }
        viewModelScope.launch {
            val fetched = withContext(Dispatchers.IO) { runCatching { api.getSession(rootId) }.getOrNull() }
            if (fetched == null) return@launch
            if (fetched.parentID != null) {
                subagentSessionIds += rootId
                return@launch
            }
            if (!notificationsEnabled) return@launch
            if (appInForeground) {
                val viewing = currentSessionId?.let { sessionTreeRoot(it, sessionParents) == rootId } == true
                if (viewing) return@launch
            }
            if (sessionTreeHasActive(rootId, activeSessions, sessionParents)) return@launch
            showFinishedNotification(fetched, failed, errorText, rootId)
        }
    }

    private fun showFinishedNotification(
        session: SessionInfo?,
        failed: Boolean,
        errorText: String?,
        sessionId: String = session?.id.orEmpty(),
    ) {
        val sessionTitle = session?.displayTitle ?: "Сессия"
        val project = session?.let { projectNameFor(it) }?.takeIf { it.isNotBlank() }
        val title = buildString {
            append(if (failed) "Ошибка" else "Готово")
            if (project != null) append(" · $project")
        }
        val text = if (failed) {
            if (errorText.isNullOrBlank()) "«$sessionTitle» — выполнение завершилось ошибкой"
            else "«$sessionTitle»: $errorText"
        } else {
            "«$sessionTitle» — бот закончил работу"
        }
        val tag = (if (failed) "session_fail_" else "session_done_") + sessionId
        pro.opencode.mobile.util.Notifier.show(appContext, title, text, tag, sessionId.takeIf { it.isNotBlank() })
    }

    /** Post a system notification when the app is in the background (or another chat is open). */
    private fun notifyBackground(title: String, text: String, tag: String, sessionId: String? = null) {
        if (!notificationsEnabled) return
        if (appInForeground && (sessionId == null || currentSessionId == sessionId)) return
        pro.opencode.mobile.util.Notifier.show(appContext, title, text, tag, sessionId)
    }

    /** Search cached session transcripts for [query] (case-insensitive); newest hits first. */
    suspend fun searchMessages(query: String): List<MessageSearchHit> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        val out = ArrayList<MessageSearchHit>()
        val titles = sessions.associate { it.id to it.displayTitle }
        for (key in cache.keys("messages:")) {
            val sid = key.removePrefix("messages:")
            val raw = cache.get(key) ?: continue
            val msgs = runCatching { parseMessages(JSONArray(raw)) }.getOrNull() ?: continue
            val title = titles[sid] ?: (currentSession?.takeIf { it.id == sid }?.displayTitle) ?: sid
            for (m in msgs) {
                val body = when {
                    m.text.isNotBlank() -> m.text
                    m.content.isNotEmpty() -> m.content.joinToString("\n") { p ->
                        when (p) {
                            is ContentPart.Text -> p.text
                            is ContentPart.Reasoning -> p.text
                            is ContentPart.Tool -> p.output
                        }
                    }
                    else -> ""
                }
                val idx = body.indexOf(q, ignoreCase = true)
                if (idx < 0) continue
                val start = (idx - 40).coerceAtLeast(0)
                val end = (idx + q.length + 80).coerceAtMost(body.length)
                val snippet = body.substring(start, end).replace(Regex("\\s+"), " ").trim()
                out.add(MessageSearchHit(sid, title, m.id, snippet, m.created))
                break // one hit per message
            }
        }
        out.sortedByDescending { it.created }.take(40)
    }

    private fun startSse() {
        sseJob?.cancel()
        ssePaused = false
        sseJob = viewModelScope.launch {
            var backoff = 800L
            while (isActive && configured) {
                try {
                    var received = false
                    api.events(
                        typeFilter = { type -> foregroundFlag || isBackgroundEssential(type) },
                        sessionFilter = { type, sid ->
                            !isChatOnlySseType(type) || sid.isNullOrBlank() || sid == sseCurrentSessionId
                        },
                    ).collect { event ->
                        if (!received) {
                            received = true
                            backoff = 800L
                        }
                        onEvent(event)
                    }
                } catch (e: Exception) {
                    if (!isActive) break
                    if (connection == ConnState.ONLINE) connection = ConnState.CONNECTING
                    scheduleGatewayProbe(1200, force = false)
                }
                if (!isActive || !configured) break
                // In the background retry gently: no point waking the radio every second.
                val wait = if (foregroundFlag) backoff else maxOf(backoff, 15_000L)
                delay(wait)
                backoff = if (foregroundFlag) {
                    (backoff * 2).coerceAtMost(8_000L)
                } else {
                    (backoff * 2).coerceAtMost(300_000L)
                }
            }
        }
    }

    // =======================================================================
    // Loading lists
    // =======================================================================

    fun refreshAll() {
        if (!configured) return
        viewModelScope.launch {
            dataRefreshing = true
            try {
                refreshSessionsInternal()
                val dir = pickDefaultDir()
                if (dir.isNotBlank()) ensureContext(dir, force = true)
            } catch (e: Exception) {
                onNetworkError(e)
            } finally {
                dataRefreshing = false
            }
        }
    }

    private fun pickDefaultDir(): String {
        settings.lastDirectory.takeIf { it.isNotBlank() }?.let { return it }
        val active = projects.maxByOrNull { maxOf(it.active, it.updated) }
        return active?.canonical ?: sessions.firstOrNull()?.locationDir ?: ""
    }

    private suspend fun refreshSessionsInternal(light: Boolean = false) {
        val fallbackActive = activeSessions
        val fallbackProjects = projects
        val (page, active, projs) = coroutineScope {
            val pageDeferred = async(Dispatchers.IO) {
                api.listSessions(limit = 200, parentID = "null", order = "desc")
            }
            val activeDeferred = async(Dispatchers.IO) {
                runCatching { api.getActiveSessions() }.getOrDefault(fallbackActive)
            }
            val projectsDeferred = if (light) null else async(Dispatchers.IO) {
                runCatching { api.listProjects() }.getOrDefault(fallbackProjects)
            }
            Triple(pageDeferred.await(), activeDeferred.await(), projectsDeferred?.await() ?: fallbackProjects)
        }
        val root = page.data.filter { it.parentID == null }
        // Resolve active session ids that are not root rows (running subagent children) to their
        // parent, so the root session is still shown as working while its subagents run.
        val rootIds = root.mapTo(HashSet()) { it.id }
        val knownActive = active + shellActiveSessions
        val unknownActive = knownActive.filter { it !in rootIds && it !in sessionParents && it !in sessionParentChecked }
        if (unknownActive.isNotEmpty()) {
            val discovered = HashMap<String, String?>()
            withContext(Dispatchers.IO) {
                unknownActive.forEach { id ->
                    val s = runCatching { api.getSession(id) }.getOrNull()
                    if (s != null) discovered[id] = s.parentID
                }
            }
            val discoveredParents = discovered.mapNotNull { (id, pid) -> if (!pid.isNullOrBlank()) id to pid else null }.toMap()
            if (discoveredParents.isNotEmpty()) {
                val changed = discoveredParents.filter { (id, pid) -> sessionParents[id] != pid }
                if (changed.isNotEmpty()) sessionParents = sessionParents + changed
                subagentSessionIds += discoveredParents.keys
            }
            sessionParentChecked += discovered.keys
        }
        sessions = root
        projects = projs
        if (activeSessions != active) activeSessions = active
        markNetworkLoaded("sessions", "active")
        if (!light) markNetworkLoaded("projects")
        purgeArchivedSessionsCache()
        persistSessionsCache()
        withContext(Dispatchers.IO) {
            cache.put("projects", projs.projectsToJson())
            cache.put("active", JSONArray(active.toList()).toString())
        }
        currentSession?.let { cur -> sessions.firstOrNull { it.id == cur.id }?.let { currentSession = it } }
        if (connection != ConnState.ONLINE) connection = ConnState.ONLINE
        // The open chat in the foreground counts as read: mark its latest idle turn viewed.
        if (appInForeground && !overviewOpen) {
            currentSessionId?.let { sid ->
                sessions.firstOrNull { it.id == sid }?.takeIf { it.hasUnreadReply }?.let { cur ->
                    markSessionViewed(sid, cur.idle)
                }
            }
        }
        // Scheduled SSE-driven refreshes are light; only explicit/full refreshes auto-archive.
        if (!light) autoArchiveOldSessions()
    }

    /**
     * Archives (on the server) root sessions untouched longer than the configured
     * auto-archive threshold. Pinned, running and the currently open session are kept.
     */
    private fun autoArchiveOldSessions() {
        val days = autoArchiveDays
        if (days <= 0 || !appInForeground || !configured) return
        if (autoArchiveJob?.isActive == true) return
        val targets = sessionsToAutoArchive(
            sessions = sessions,
            pinnedIds = pinned,
            activeIds = activeRootSessions,
            now = System.currentTimeMillis(),
            days = days,
            keepSessionId = currentSessionId,
        )
        if (targets.isEmpty()) return
        autoArchiveJob = viewModelScope.launch {
            var archived = 0
            for (s in targets) {
                val ok = runCatching {
                    withContext(Dispatchers.IO) { api.updateSession(s.id, archived = true) }
                }.isSuccess
                if (ok) {
                    val now = System.currentTimeMillis()
                    sessions = sessions.map { if (it.id == s.id) it.copy(archived = now) else it }
                    purgeSessionCacheTree(s.id)
                    archived++
                }
            }
            if (archived > 0) {
                persistSessionsCache()
                notice = "В архив отправлено: $archived"
            }
        }
    }

    fun refreshSessionsOnly() {
        if (!configured) return
        viewModelScope.launch {
            try {
                refreshSessionsInternal()
            } catch (e: Exception) {
                onNetworkError(e)
            }
        }
    }

    /**
     * Debounced light refresh of the session list. Local connections get a short coalescing
     * window; remote/tunnel connections are throttled harder and never fetch the project list
     * here (projects change rarely — full [refreshAll] handles them).
     */
    private fun scheduleSessionsRefresh(delayMs: Long = 700) {
        sessionsRefreshJob?.cancel()
        if (!appInForeground || !configured) return
        val effectiveDelay = if (networkRemote) maxOf(delayMs, 1200L) else delayMs
        sessionsRefreshJob = viewModelScope.launch {
            delay(effectiveDelay)
            if (!configured || !appInForeground) return@launch
            launchLightSessionsRefresh()
        }
    }

    private fun launchLightSessionsRefresh() {
        if (sessionsRefreshRunJob?.isActive == true) {
            sessionsRefreshQueued = true
            return
        }
        sessionsRefreshRunJob = viewModelScope.launch {
            do {
                sessionsRefreshQueued = false
                runCatching { refreshSessionsInternal(light = true) }.onFailure { onNetworkError(it) }
                if (sessionsRefreshQueued) delay(if (networkRemote) 1200L else 350L)
            } while (sessionsRefreshQueued && configured && appInForeground)
        }
    }

    /**
     * One coalesced catch-up fetch after a session finishes while the app is in background
     * (only when "Обновлять чат в фоне" is enabled). Deltas are never processed in background,
     * so this replaces dozens of per-event requests with a single light refresh.
     */
    private fun scheduleBackgroundCatchup() {
        if (appInForeground || !configured || !backgroundSyncChat) return
        if (backgroundCatchupJob?.isActive == true) return
        backgroundCatchupJob = viewModelScope.launch {
            delay(3000)
            if (appInForeground || !configured) return@launch
            runCatching { refreshSessionsInternal(light = true) }.onFailure { onNetworkError(it) }
            val id = currentSessionId ?: return@launch
            if (!appInForeground) {
                runCatching { refreshMessagesInternal(id) }.onFailure { onNetworkError(it) }
                runCatching { loadUsageInternal(id) }
            }
        }
    }

    private fun scheduleResync() {
        resyncJob?.cancel()
        if (!appInForeground) return
        resyncJob = viewModelScope.launch {
            delay(350)
            if (!configured || !appInForeground) return@launch
            runCatching { refreshSessionsInternal() }.onFailure { onNetworkError(it) }
            val id = currentSessionId ?: return@launch
            runCatching {
                refreshMessagesInternal(id)
                if (currentSessionId != id) return@launch
                loadUsageInternal(id)
                if (currentSessionId != id) return@launch
                val dir = currentSession?.locationDir ?: ""
                val perms = withContext(Dispatchers.IO) { api.listPermissions(dir.ifBlank { null }) }
                if (currentSessionId == id) permissions = perms.filter { it.sessionID == id }
                refreshFormsAndInbox(id)
            }
        }
    }

    /** Reload pending agent forms and the inbox queue of the open session. */
    /** True when the session (or an ancestor) has auto-approve enabled. */
    fun isAutoApproveFor(sessionId: String): Boolean {
        var cur: String? = sessionId
        val seen = HashSet<String>()
        while (cur != null && seen.add(cur)) {
            val auto = sessions.firstOrNull { it.id == cur }?.autoApprove
                ?: currentSession?.takeIf { it.id == cur }?.autoApprove
            if (auto == true) return true
            cur = sessionParents[cur]
        }
        return false
    }

    /** True when the session (or an ancestor) answers agent questions automatically. */
    fun sessionAutoAnswersForms(sessionId: String): Boolean {
        if (!isAutoApproveFor(sessionId)) return false
        var cur: String? = sessionId
        val seen = HashSet<String>()
        while (cur != null && seen.add(cur)) {
            if (cur in autoAnswerForms) return true
            cur = sessionParents[cur]
        }
        return false
    }

    fun setAutoAnswerForms(id: String, enabled: Boolean) {
        autoAnswerForms = if (enabled) autoAnswerForms + id else autoAnswerForms - id
        settings.autoAnswerForms = autoAnswerForms
        if (enabled) {
            forms.filter { it.sessionID == id || isAutoApproveFor(it.sessionID) && sessionAutoAnswersForms(it.sessionID) }
                .forEach { form -> autoFormAnswer(form)?.let { autoReplyForm(form, it) } }
        }
    }

    private val autoReplyingForms = HashSet<String>()

    private fun autoReplyForm(form: FormInfo, answer: JSONObject) {
        if (!autoReplyingForms.add(form.id)) return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { api.replyForm(form.sessionID, form.id, answer) }
                forms = forms.filter { it.id != form.id }
            } catch (e: Exception) {
                if (form.sessionID == currentSessionId && forms.none { it.id == form.id }) forms = forms + form
                notice = e.message ?: "Не удалось ответить на вопрос автоматически"
            } finally {
                autoReplyingForms.remove(form.id)
            }
        }
    }

    private fun autoReplyFormIfEnabled(form: FormInfo): Boolean {
        if (!sessionAutoAnswersForms(form.sessionID)) return false
        val answer = autoFormAnswer(form) ?: return false
        autoReplyForm(form, answer)
        return true
    }

    private suspend fun refreshFormsAndInbox(id: String) {
        val (f, ib) = coroutineScope {
            val forms = async(Dispatchers.IO) { runCatching { api.listForms(id) }.getOrNull() }
            val inbox = async(Dispatchers.IO) { runCatching { api.listInbox(id) }.getOrNull() }
            forms.await() to inbox.await()
        }
        if (currentSessionId == id) {
            if (f != null) {
                val manual = ArrayList<FormInfo>()
                for (form in f) {
                    if (!autoReplyFormIfEnabled(form)) manual.add(form)
                }
                forms = manual
            }
            if (ib != null) inbox = ib
        }
    }

    private fun onNetworkError(e: Throwable) {
        if (e is IOException || e is ApiException) {
            if (connection == ConnState.ONLINE) {
                connection = ConnState.OFFLINE
                connectionError = e.message
                scheduleGatewayProbe(600, force = false)
            }
        }
    }

    fun ensureContext(dir: String, force: Boolean = false) {
        // Display plugins are enabled per project and live only on the phone.
        refreshPluginsFor(dir, currentSession?.projectID)
        if (!force) {
            if (lastContextDir == dir && models.isNotEmpty()) return
            if (contextLoadingDir == dir && contextLoadJob?.isActive == true) return
        }
        contextLoadJob?.cancel()
        lastContextDir = dir
        val keyDir = dir.ifBlank { "default" }
        val generation = ++contextLoadGeneration
        contextLoadingDir = dir
        contextLoadJob = viewModelScope.launch {
            try {
                if (!force) {
                    val cached = withContext(Dispatchers.IO) {
                        CachedContext(
                            models = cache.get("models:$keyDir")?.takeIf { it.isNotBlank() }?.let { parseCachedModels(it) },
                            agents = cache.get("agents:$keyDir")?.takeIf { it.isNotBlank() }?.let { parseCachedAgents(it) },
                            skills = cache.get("skills:$keyDir")?.takeIf { it.isNotBlank() }?.let { parseCachedSkills(it) },
                            commands = cache.get("commands:$keyDir")?.takeIf { it.isNotBlank() }?.let { parseCachedCommands(it) },
                        )
                    }
                    if (lastContextDir != dir) return@launch
                    cached.models?.let { models = it }
                    cached.agents?.let { agents = it }
                    cached.skills?.let { skills = it }
                    cached.commands?.let { commands = it }
                }
                val targetDir = dir.ifBlank { null }
                val providers = runCatching {
                    withContext(Dispatchers.IO) { api.listProviders() }
                }.getOrDefault(emptyMap()).takeIf { it.isNotEmpty() }
                // Every parallel request handles its own network failure: an uncaught async
                // failure cancels the parent job and crashes the app when offline.
                val mDeferred = async(Dispatchers.IO) {
                    runCatching { api.listModels(targetDir, providers = providers) }.getOrNull()
                }
                val aDeferred = async(Dispatchers.IO) {
                    runCatching { api.listAgents(targetDir) }.getOrNull()
                }
                val dDeferred = async(Dispatchers.IO) {
                    runCatching { api.getDefaultModel(targetDir, providers = providers) }.getOrNull()
                }
                val skDeferred = async(Dispatchers.IO) {
                    runCatching { api.listSkills(targetDir) }.getOrNull()
                }
                val cmDeferred = async(Dispatchers.IO) {
                    runCatching { api.listCommands(targetDir) }.getOrNull()
                }
                val m = mDeferred.await()
                val a = aDeferred.await()
                val d = dDeferred.await()
                val sk = skDeferred.await()
                val cm = cmDeferred.await()
                if (lastContextDir != dir) return@launch
                if (m != null) {
                    models = m
                    markNetworkLoaded("models")
                }
                if (a != null) {
                    agents = a
                    markNetworkLoaded("agents")
                }
                if (sk != null) { skills = sk; markNetworkLoaded("skills") }
                if (cm != null) { commands = cm; markNetworkLoaded("commands") }
                if (d != null) { defaultModel = d; markNetworkLoaded("defaultModel") }
                if (m != null && a != null) modelsDir = dir
                if (m != null || a != null || sk != null || cm != null || d != null) {
                    withContext(Dispatchers.IO) {
                        runCatching {
                            m?.let { cache.put("models:$keyDir", it.modelsToJson()) }
                            a?.let { cache.put("agents:$keyDir", it.agentsToJson()) }
                            sk?.let { cache.put("skills:$keyDir", it.skillsToJson()) }
                            cm?.let { cache.put("commands:$keyDir", it.commandsToJson()) }
                            d?.let { cache.put("default_model:$keyDir", it.toJson().toString()) }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            } finally {
                if (generation == contextLoadGeneration) contextLoadingDir = null
            }
        }
    }

    /** Refreshes only the skill list for [dir] (on skill.updated) without reloading the whole context. */
    private fun refreshSkillsFor(dir: String) {
        val keyDir = dir.ifBlank { "default" }
        val targetDir = dir.ifBlank { null }
        viewModelScope.launch {
            val list = runCatching {
                withContext(Dispatchers.IO) { api.listSkills(targetDir) }
            }.getOrNull() ?: return@launch
            if (lastContextDir != dir) return@launch
            skills = list
            markNetworkLoaded("skills")
            withContext(Dispatchers.IO) {
                runCatching { cache.put("skills:$keyDir", list.skillsToJson()) }
            }
        }
    }

    /** Refreshes only the command list for [dir] (on command.updated). */
    private fun refreshCommandsFor(dir: String) {
        val keyDir = dir.ifBlank { "default" }
        val targetDir = dir.ifBlank { null }
        viewModelScope.launch {
            val list = runCatching {
                withContext(Dispatchers.IO) { api.listCommands(targetDir) }
            }.getOrNull() ?: return@launch
            if (lastContextDir != dir) return@launch
            commands = list
            markNetworkLoaded("commands")
            withContext(Dispatchers.IO) {
                runCatching { cache.put("commands:$keyDir", list.commandsToJson()) }
            }
        }
    }

    // =======================================================================
    // Display plugins (phone-only): installed globally in the app, enabled per project
    // =======================================================================

    private fun projectKey(dir: String, projectID: String?): String =
        projectID?.takeIf { it.isNotBlank() } ?: "dir:${dir.replace('\\', '/').trimEnd('/').lowercase()}"

    private fun refreshPluginsFor(dir: String, projectID: String?) {
        val key = projectKey(dir, projectID)
        pluginsProjectKey = key
        val enabled = settings.pluginsEnabled(key)
        val next = installedPlugins.filter { it.id in enabled }
        if (next != plugins) plugins = next
    }

    /** Recompute enabled plugins after install/remove/toggle (uses the last opened project). */
    private fun reapplyPlugins() {
        val key = pluginsProjectKey
        if (key.isEmpty()) return
        val enabled = settings.pluginsEnabled(key)
        plugins = installedPlugins.filter { it.id in enabled }
    }

    /** Enabled plugin ids for one project (key = projectID, or "dir:<directory>" when no project). */
    fun enabledPluginsFor(key: String): Set<String> = settings.pluginsEnabled(key)

    /**
     * Install (or replace) a plugin from JSON into the app (globally, for all projects).
     * When [enableForProjectKey] is given, the plugin is also enabled for that project.
     * Returns an error message or null on success.
     */
    fun installPluginFor(enableForProjectKey: String?, json: String): String? {
        return try {
            val plugin = pluginStore.install(json)
            installedPlugins = pluginStore.list()
            if (!enableForProjectKey.isNullOrBlank()) {
                settings.setPluginsEnabled(enableForProjectKey, settings.pluginsEnabled(enableForProjectKey) + plugin.id)
            }
            if (enableForProjectKey == pluginsProjectKey) reapplyPlugins()
            null
        } catch (e: Exception) {
            e.message ?: "Не удалось установить плагин"
        }
    }

    /** Enable or disable an installed plugin for one specific project. */
    fun setPluginEnabledFor(projectKey: String, id: String, enabled: Boolean) {
        if (projectKey.isBlank()) return
        val cur = settings.pluginsEnabled(projectKey)
        settings.setPluginsEnabled(projectKey, if (enabled) cur + id else cur - id)
        if (projectKey == pluginsProjectKey) reapplyPlugins()
    }

    /** Remove an installed plugin from the phone (it disappears from every project). */
    fun removePlugin(id: String) {
        pluginStore.remove(id)
        installedPlugins = pluginStore.list()
        settings.removePluginFromAllProjects(id)
        reapplyPlugins()
    }

    // ---- plugin catalog (Settings → Плагины) -------------------------------
    private var catalogFetchJob: Job? = null

    /** Fetch plugins from every configured source in parallel (cancels a previous refresh). */
    fun refreshPluginCatalog() {
        catalogFetchJob?.cancel()
        val sources = pluginSources
        if (sources.isEmpty()) {
            catalogPlugins = emptyList()
            catalogErrors = emptyMap()
            catalogLoading = false
            return
        }
        catalogLoading = true
        catalogFetchJob = viewModelScope.launch {
            val results = sources.map { src ->
                async { src to runCatching { pluginHub.fetch(src) } }
            }.awaitAll()
            catalogPlugins = results.flatMap { it.second.getOrNull().orEmpty() }
            catalogErrors = results.mapNotNull { (src, res) ->
                res.exceptionOrNull()?.let { src.id to (it.message ?: "Ошибка загрузки") }
            }.toMap()
            catalogLoading = false
        }
    }

    /** Add a catalog source (GitHub repo/folder or direct JSON URL). Returns an error message or null. */
    fun addPluginSource(url: String, name: String): String? {
        val norm = normalizePluginSourceUrl(url)
        if (norm.isEmpty()) return "Укажите URL источника"
        if (resolvePluginSource(norm) == null) return "Некорректный URL: нужен адрес репозитория GitHub или ссылка на JSON"
        if (pluginSources.any { normalizePluginSourceUrl(it.url).equals(norm, ignoreCase = true) }) {
            return "Этот источник уже добавлен"
        }
        val label = name.trim().ifBlank { defaultSourceName(norm) }
        val id = "src-" + Integer.toHexString(norm.lowercase().hashCode()) + "-" + System.currentTimeMillis().toString(36).takeLast(4)
        val next = pluginSources + PluginSource(id, label, norm)
        pluginSources = next
        settings.pluginSources = next
        refreshPluginCatalog()
        return null
    }

    /** Rename a source and/or change its URL. Returns an error message or null. */
    fun updatePluginSource(id: String, name: String, url: String): String? {
        val cur = pluginSources.firstOrNull { it.id == id } ?: return "Источник не найден"
        val norm = normalizePluginSourceUrl(url)
        if (norm.isEmpty()) return "Укажите URL источника"
        if (resolvePluginSource(norm) == null) return "Некорректный URL: нужен адрес репозитория GitHub или ссылка на JSON"
        if (pluginSources.any { it.id != id && normalizePluginSourceUrl(it.url).equals(norm, ignoreCase = true) }) {
            return "Такой источник уже есть"
        }
        val label = name.trim().ifBlank { defaultSourceName(norm) }
        val updated = cur.copy(name = label, url = norm)
        val next = pluginSources.map { if (it.id == id) updated else it }
        pluginSources = next
        settings.pluginSources = next
        catalogPlugins = catalogPlugins.map { if (it.sourceId == id) it.copy(sourceName = label) else it }
        if (norm != normalizePluginSourceUrl(cur.url)) refreshPluginCatalog()
        return null
    }

    /** Remove a source; already installed plugins stay on the phone. */
    fun removePluginSource(id: String) {
        val next = pluginSources.filterNot { it.id == id }
        pluginSources = next
        settings.pluginSources = next
        catalogPlugins = catalogPlugins.filterNot { it.sourceId == id }
        catalogErrors = catalogErrors - id
    }

    /** Assign a custom display name to a plugin (empty resets to the name from JSON). */
    fun setPluginAlias(id: String, alias: String) {
        val a = alias.trim().take(60)
        val next = pluginAliases.toMutableMap()
        if (a.isEmpty()) next.remove(id) else next[id] = a
        pluginAliases = next
        settings.pluginAliases = next
    }

    /** Install (or replace) a catalog plugin; the user-assigned alias becomes its `name`. */
    fun installCatalogPlugin(item: CatalogPlugin): String? {
        val alias = pluginAliases[item.plugin.id].orEmpty()
        val json = applyPluginAlias(item.rawJson, alias)
        return installPluginFor(null, json)
    }

    /** True when the installed copy differs from the catalog version (an update is available). */
    fun catalogNeedsUpdate(item: CatalogPlugin): Boolean {
        val raw = pluginStore.raw(item.plugin.id) ?: return false
        val desired = applyPluginAlias(item.rawJson, pluginAliases[item.plugin.id].orEmpty())
        return !runCatching { jsonEquivalent(JSONObject(raw), JSONObject(desired)) }.getOrDefault(raw.trim() != desired.trim())
    }

    // =======================================================================
    // Session actions
    // =======================================================================

    /** Parent sessions to return to when the user backs out of a subagent chat. */
    private var sessionBackStack: List<String> = emptyList()

    fun openSession(id: String) {
        overviewOpen = false
        if (currentSessionId == id) return
        sessionBackStack = emptyList()
        openSessionInternal(id, null)
    }

    // ---- "Обзор обновлений": only unread replies ---------------------------

    /**
     * Marks [id]'s idle transition (the latest finished reply) as viewed, both locally
     * and on the server so the unread item disappears from the overview.
     */
    fun markSessionViewed(id: String, idle: Long? = null) {
        val s = sessions.firstOrNull { it.id == id } ?: currentSession?.takeIf { it.id == id } ?: return
        val targetIdle = idle ?: s.idle ?: return
        if (targetIdle <= (s.viewed ?: 0L)) return
        val viewed = maxOf(s.viewed ?: 0L, targetIdle)
        sessions = sessions.map { if (it.id == id) it.copy(viewed = viewed) else it }
        if (currentSession?.id == id) currentSession = currentSession?.copy(viewed = viewed)
        persistSessionsCache()
        if (!configured) return
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { api.viewSession(id, targetIdle) } }
        }
    }

    fun openOverview() {
        overviewOpen = true
        if (configured) refreshSessionsOnly()
        refreshOverview()
    }

    fun closeOverview() {
        overviewOpen = false
    }

    /** Loads/refreshes last-message previews for unread sessions. */
    fun refreshOverview(force: Boolean = false) {
        if (!configured) return
        if (overviewJob?.isActive == true) return
        overviewJob = viewModelScope.launch {
            overviewLoading = true
            try {
                loadOverviewPreviews(force)
            } finally {
                overviewLoading = false
            }
        }
    }

    private fun cachedOverviewPreview(id: String): Pair<Long, String>? =
        cache.get("overview_preview:$id")?.let { raw ->
            runCatching {
                val o = JSONObject(raw)
                o.optLong("updated") to o.optString("text")
            }.getOrNull()
        }

    private suspend fun loadOverviewPreviews(force: Boolean) {
        val targets = unreadOverviewSessions(sessions, activeRootSessions)
        val targetIds = targets.map { it.id }.toSet()
        val (result, stale) = withContext(Dispatchers.IO) {
            val cachedResult = HashMap<String, String>()
            val staleList = ArrayList<SessionInfo>()
            for (s in targets) {
                val cached = cachedOverviewPreview(s.id)
                if (!force && cached != null && cached.first == s.updated) {
                    cachedResult[s.id] = cached.second
                } else {
                    staleList.add(s)
                }
            }
            cachedResult to staleList
        }
        for (s in stale) overviewPreviews[s.id]?.let { result[s.id] = it }
        overviewPreviews = result
        if (stale.isEmpty() || connection != ConnState.ONLINE) return
        val sem = Semaphore(4)
        val fetched = coroutineScope {
            stale.map { s ->
                async(Dispatchers.IO) {
                    sem.withPermit {
                        val page = runCatching { api.getMessages(s.id, limit = 20, order = "desc") }.getOrNull()
                            ?: return@withPermit null
                        Triple(s.id, s.updated, overviewPreviewFromRaw(page.data))
                    }
                }
            }.awaitAll()
        }
        val fetchedItems = fetched.filterNotNull()
        val archivedIds = fetchedItems.map { it.first }.filter { isSessionArchivedForCache(it) }.toSet()
        val merged = HashMap(result)
        val bytes = withContext(Dispatchers.IO) {
            for ((id, updated, text) in fetchedItems) {
                if (id !in archivedIds) {
                    cache.put("overview_preview:$id", JSONObject().put("updated", updated).put("text", text).toString())
                }
                merged[id] = text
            }
            cache.approximateBytes()
        }
        overviewPreviews = merged.filterKeys { it in targetIds }
        cacheBytes = bytes
    }

    /**
     * Opens a subagent's child session in the same chat screen; Back returns to the parent.
     * The child is resolved against the server first (some old subagent tool calls carry a
     * stale or deleted sessionID), with a fallback lookup among the parent's children.
     */
    fun openSubagentSession(id: String, hint: SessionInfo? = null) {
        val clean = id.trim()
        if (clean.isEmpty() || currentSessionId == clean) return
        val parentAtClick = currentSession
        viewModelScope.launch {
            val fresh = withContext(Dispatchers.IO) { runCatching { api.getSession(clean) }.getOrNull() }
            var target: SessionInfo? = fresh
            if (target == null) {
                val parentId = hint?.parentID ?: parentAtClick?.id
                if (!parentId.isNullOrBlank()) {
                    val children = withContext(Dispatchers.IO) {
                        runCatching { api.listSessions(parentID = parentId, limit = 200) }.getOrNull()?.data.orEmpty()
                    }
                    target = children.firstOrNull { it.id == clean }
                        ?: hint?.let { h ->
                            val wanted = h.title.trim()
                            children.firstOrNull { c ->
                                wanted.isNotBlank() && (c.title.equals(wanted, true) || c.title.contains(wanted.take(24), true))
                            } ?: children.firstOrNull { c -> wanted.isNotBlank() && c.agent == h.agent && c.title.contains(wanted.take(12), true) }
                        }
                }
            }
            if (target == null) {
                notice = "Сессия субагента не найдена на сервере (ID: ${clean.take(24)}…). Возможно, она была удалена."
                return@launch
            }
            if (currentSessionId == target.id) return@launch
            rememberSessionParent(target.id, target.parentID)
            // Subagent child sessions are opened in-place only: they must never be added to the
            // root sessions list, otherwise they show up as project sessions and vanish together
            // when the parent session is deleted (the server removes the whole subagent tree).
            currentSessionId?.let { if (it != target.id) sessionBackStack = sessionBackStack + it }
            openSessionInternal(target.id, target)
        }
    }

    /**
     * Opens the child session of a finished subagent report. Used when the report has no usable
     * session id in its tag/metadata: looks the child up among the parent's subagent sessions by
     * description/title and agent.
     */
    fun openSubagentResult(result: pro.opencode.mobile.ui.BackgroundResult, parent: SessionInfo?) {
        val parentId = parent?.id ?: currentSession?.id
        val base = parent ?: currentSession
        viewModelScope.launch {
            val children = if (!parentId.isNullOrBlank()) {
                withContext(Dispatchers.IO) {
                    runCatching { api.listSessions(limit = 200, parentID = parentId) }.getOrNull()?.data.orEmpty()
                }
            } else emptyList()
            children.forEach { rememberSessionParent(it.id, it.parentID) }
            val wanted = result.description?.trim().orEmpty()
            val agent = result.agent?.trim().orEmpty()
            fun norm(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
            val nw = norm(wanted)
            val candidates = children.filter { agent.isBlank() || it.agent?.equals(agent, true) == true }
            val found = candidates.firstOrNull { nw.isNotEmpty() && norm(it.title) == nw }
                ?: candidates.firstOrNull { nw.length >= 6 && norm(it.title).contains(nw) }
                ?: candidates.firstOrNull { nw.length >= 10 && norm(it.title).contains(nw.take(20)) }
                ?: candidates.filter {
                    nw.length >= 6 && norm(it.title).let { t -> t.isNotEmpty() && (t.contains(nw.take(6)) || nw.contains(t.take(12))) }
                }.maxByOrNull { it.updated }
                ?: candidates.singleOrNull()
            if (found == null) {
                notice = "Не удалось найти сессию субагента: в результате нет ID, и среди дочерних сессий совпадений нет"
                return@launch
            }
            val hint = base?.copy(
                id = found.id,
                title = found.title.ifBlank {
                    result.description?.takeIf { it.isNotBlank() }
                        ?: result.agent?.let { "$it: субагент" }
                        ?: "Субагент"
                },
                parentID = parentId ?: found.parentID,
                agent = result.agent ?: found.agent,
            )
            openSubagentSession(found.id, hint)
        }
    }

    private fun openSessionInternal(id: String, hint: SessionInfo?) {
        overviewOpen = false
        stopAllShellOutputPolling()
        applyCurrentSessionId(id)
        if (transcriptCacheState?.sessionId != id) transcriptCacheState = null
        chatError = null
        runError = null
        permissions = emptyList()
        forms = emptyList()
        inbox = emptyList()
        usage = null
        streamIndex.clear()
        clearPendingDeltas()
        cancelChatReconciles()
        val s = hint ?: sessions.firstOrNull { it.id == id }
        currentSession = s
        if (s != null && s.hasUnreadReply) markSessionViewed(id, s.idle)
        if (s != null && settings.sessionMcpNames(id) != null) {
            val mcpTargetDir = s.locationDir
            viewModelScope.launch {
                reconcileSessionMcpInternal(id, mcpTargetDir)
                if (currentSessionId == id && mcpSessionId == id) refreshMcp()
            }
        }
        // Show cached transcript immediately (including any older pages loaded before);
        // the network refresh below merges fresh pages into the same history.
        messages = emptyList()
        hasMoreOlder = false
        olderCursor = null
        messagesLoading = true
        sending = false
        val archived = s?.isArchived == true
        viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) {
                if (archived) {
                    cache.remove("messages:$id")
                    cache.remove("messages_meta:$id")
                    CachedHistory(emptyList(), null, false)
                } else {
                    val raw = cache.get("messages:$id") ?: return@withContext CachedHistory(emptyList(), null, false)
                    val list = runCatching {
                        val arr = JSONArray(raw)
                        (0 until arr.length()).mapNotNull { idx ->
                            val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                            MessageMedia.sanitizeMessage(o)
                            parseMessage(o)
                        }
                    }.getOrDefault(emptyList())
                    val meta = readHistoryMeta(id)
                    CachedHistory(list, meta?.first, meta?.second ?: false)
                }
            }
            if (currentSessionId == id && messages.isEmpty() && cached.messages.isNotEmpty()) {
                messages = cached.messages
                olderCursor = cached.next
                hasMoreOlder = cached.hasMore && cached.next != null
                reconcileShellMessages(id, cached.messages, s?.locationDir.orEmpty())
                resumeShellOutputPolling()
                messagesLoading = false
            }
        }
        val dir = s?.locationDir ?: ""
        if (dir.isNotBlank()) ensureContext(dir)
        // Opening a chat fires independent requests in parallel: session meta, transcript
        // pages, usage, permissions and forms/inbox; total latency = the slowest one, not the sum.
        viewModelScope.launch {
            supervisorScope {
                launch {
                    runCatching {
                        val fresh = withContext(Dispatchers.IO) { api.getSession(id) }
                        if (currentSessionId == id) {
                            currentSession = fresh
                            if (fresh.locationDir.isNotBlank() && fresh.locationDir != dir) ensureContext(fresh.locationDir)
                            updateSessionInfo(id) { fresh }
                            if (fresh.hasUnreadReply && !overviewOpen) markSessionViewed(id, fresh.idle)
                        }
                    }.onFailure { onNetworkError(it) }
                }
                launch {
                    try {
                        refreshMessagesInternal(id)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (currentSessionId == id) {
                            messagesLoading = false
                            // A cached transcript is already on screen: offline/failed refresh is
                            // not an error state, just keep showing the cache.
                            chatError = if (messages.isEmpty()) e.message ?: "Не удалось загрузить сообщения" else null
                        }
                        onNetworkError(e)
                    }
                }
                launch {
                    runCatching { loadUsageInternal(id) }.onFailure { onNetworkError(it) }
                }
                launch {
                    runCatching {
                        val perms = withContext(Dispatchers.IO) { api.listPermissions(dir.ifBlank { null }) }
                        if (currentSessionId == id) permissions = perms.filter { it.sessionID == id }
                    }
                }
                launch { refreshFormsAndInbox(id) }
            }
        }
    }

    fun closeChat() {
        flushDrafts()
        val prev = sessionBackStack.lastOrNull()
        if (prev != null) {
            sessionBackStack = sessionBackStack.dropLast(1)
            openSessionInternal(prev, null)
            return
        }
        stopAllShellOutputPolling()
        applyCurrentSessionId(null)
        currentSession = null
        messages = emptyList()
        transcriptCacheState = null
        permissions = emptyList()
        forms = emptyList()
        inbox = emptyList()
        usage = null
        chatError = null
        runError = null
        streamIndex.clear()
        clearPendingDeltas()
        cancelChatReconciles()
    }

    /**
     * Fetches enough newest-first pages to cover at least [targetUserMessages] user turns
     * (and everything between them), starting from [startCursor].
     * Returns raw messages in newest-first order plus the cursor for the next older page.
     */
    private suspend fun fetchRecentMessages(
        id: String,
        startCursor: String?,
        targetUserMessages: Int = 10,
        maxPages: Int = 12,
    ): Pair<List<JSONObject>, String?> {
        val raw = ArrayList<JSONObject>()
        var cursor = startCursor
        var users = 0
        var pages = 0
        var next: String? = null
        var totalChars = 0
        do {
            val page = withContext(Dispatchers.IO) {
                api.getMessages(id, limit = HISTORY_PAGE_LIMIT, cursor = cursor, order = "desc")
            }
            raw.addAll(page.data)
            users += page.data.count {
                it.optString("type") == "user" &&
                    !it.optString("text").trimStart().startsWith("<background-result")
            }
            next = page.nextCursor
            cursor = next
            pages++
            totalChars += page.approxChars
        } while (cursor != null && users < targetUserMessages && pages < maxPages &&
            totalChars < HISTORY_MAX_TOTAL_CHARS)
        return raw to next
    }

    private fun readHistoryMeta(id: String): Pair<String?, Boolean>? {
        val raw = cache.get("messages_meta:$id") ?: return null
        return runCatching {
            val o = JSONObject(raw)
            val next = o.optString("next").takeIf { it.isNotBlank() && it != "null" }
            next to o.optBoolean("hasMore", next != null)
        }.getOrNull()
    }

    private fun writeHistoryMeta(id: String, next: String?, hasMore: Boolean) {
        runCatching {
            cache.put(
                "messages_meta:$id",
                JSONObject().put("next", next.orEmpty()).put("hasMore", hasMore && next != null).toString(),
            )
        }
    }

    private fun rawObjects(raw: String?): List<JSONObject> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
        }.getOrDefault(emptyList())
    }

    /** Cheap raw-JSON fingerprint (hash + length) used to reuse parsed messages and skip cache writes. */
    private fun rawFingerprint(o: JSONObject): Long {
        val raw = o.toString()
        val h = raw.hashCode().toLong() and 0xFFFF_FFFFL
        return (h shl 32) or (raw.length.toLong() and 0xFFFF_FFFFL)
    }

    private fun cachedRawEntry(o: JSONObject): CachedRawMessage =
        CachedRawMessage(o, o.optString("id"), rawFingerprint(o))

    private fun parseCachedRawEntries(raw: String?): List<CachedRawMessage> =
        rawObjects(raw).map {
            MessageMedia.sanitizeMessage(it)
            cachedRawEntry(it)
        }

    private fun sameRawMessages(a: List<CachedRawMessage>, b: List<CachedRawMessage>): Boolean {
        if (a.size != b.size) return false
        for (i in a.indices) {
            if (a[i].id != b[i].id || a[i].fingerprint != b[i].fingerprint) return false
        }
        return true
    }

    private fun streamingMessageIds(): Set<String> {
        if (streamIndex.isEmpty() && pendingDeltaBuffers.isEmpty()) return emptySet()
        val ids = HashSet<String>()
        for (key in streamIndex.keys) ids.add(key.substringBefore('|'))
        for (key in pendingDeltaBuffers.keys) {
            if (key.startsWith("p|")) {
                val parts = key.split('|', limit = 4)
                if (parts.size >= 4) ids.add(parts[1])
            } else if (key.startsWith("t|")) {
                val parts = key.split('|', limit = 3)
                if (parts.size >= 3) ids.add(parts[1])
            }
        }
        return ids
    }

    /** True while a message still shows live streaming UI state (message/part/tool). */
    private fun hasPendingStreaming(m: UiMessage): Boolean =
        m.streaming || m.content.any {
            (it is ContentPart.Text && it.streaming) ||
                (it is ContentPart.Reasoning && it.streaming) ||
                (it is ContentPart.Tool && (it.status == "streaming" || it.status == "running"))
        }

    /** Carries local/SSE-only metrics over a freshly parsed server message. */
    private fun mergeLocalMessageState(fresh: UiMessage, prev: UiMessage?): UiMessage {
        if (prev == null) return fresh
        var out = fresh
        if (out.firstTokenAt == null && prev.firstTokenAt != null) out = out.copy(firstTokenAt = prev.firstTokenAt)
        if (out.streamedAt == null && prev.streamedAt != null) out = out.copy(streamedAt = prev.streamedAt)
        if (out.completedAt == null && prev.completedAt != null) out = out.copy(completedAt = prev.completedAt)
        if (out.durationMs == null && prev.durationMs != null) out = out.copy(durationMs = prev.durationMs)
        if (out.tokens == null && prev.tokens != null) out = out.copy(tokens = prev.tokens)
        if (out.cost == null && prev.cost != null) out = out.copy(cost = prev.cost)
        if (out.finish == null && prev.finish != null) out = out.copy(finish = prev.finish)
        return out
    }

    /** Closes text/reasoning/tool streaming markers of every assistant step except [activeMsgId]. */
    private fun finalizeStepsBefore(activeMsgId: String) {
        val now = System.currentTimeMillis()
        var changed = false
        val copy = messages.toMutableList()
        for (i in copy.indices) {
            val m = copy[i]
            if (m.type != "assistant" || m.id == activeMsgId || !hasPendingStreaming(m)) continue
            val completed = m.completedAt ?: now
            copy[i] = m.copy(
                streaming = false,
                completedAt = completed,
                durationMs = if (m.created > 0) (completed - m.created).coerceAtLeast(0) else m.durationMs,
                content = m.content.map { p ->
                    when (p) {
                        is ContentPart.Text -> if (p.streaming) p.copy(streaming = false) else p
                        is ContentPart.Reasoning -> if (p.streaming) p.copy(streaming = false) else p
                        is ContentPart.Tool -> if (p.status == "streaming" || p.status == "running") {
                            p.copy(status = "completed", completed = p.completed ?: completed)
                        } else {
                            p
                        }
                        else -> p
                    }
                },
            )
            resetStreamState(m.id)
            changed = true
        }
        if (changed) messages = copy
    }

    /** Clears streaming flags/part markers when the session is no longer running. */
    private fun finalizeStreamingMessages(list: List<UiMessage>): List<UiMessage> {
        var changed = false
        val now = System.currentTimeMillis()
        val out = ArrayList<UiMessage>(list.size)
        for (m in list) {
            val needsCleanup = m.type == "assistant" && hasPendingStreaming(m)
            if (!needsCleanup) {
                out.add(m)
                continue
            }
            changed = true
            val completed = m.completedAt ?: now
            out.add(
                m.copy(
                    streaming = false,
                    completedAt = completed,
                    durationMs = if (m.created > 0) (completed - m.created).coerceAtLeast(0) else m.durationMs,
                    content = m.content.map { p ->
                        when (p) {
                            is ContentPart.Text -> if (p.streaming) p.copy(streaming = false) else p
                            is ContentPart.Reasoning -> if (p.streaming) p.copy(streaming = false) else p
                            is ContentPart.Tool -> if (p.status == "streaming" || p.status == "running") p.copy(status = "completed") else p
                            else -> p
                        }
                    },
                )
            )
        }
        return if (changed) out else list
    }

    private fun resetStreamState(msgId: String) {
        streamIndex.keys.removeAll { it.startsWith("$msgId|") }
        streamBuffers.keys.removeAll { it.startsWith("$msgId|") }
        pendingDeltaBuffers.keys.removeAll { it.startsWith("p|$msgId|") || it.startsWith("t|$msgId|") }
        pendingToolPatches.keys.removeAll { it.msgId == msgId }
        streamingMsgIds.remove(msgId)
    }

    /** True when [msgId] has any live local streaming bookkeeping (parts, buffers or pending deltas). */
    private fun hasStreamState(msgId: String): Boolean {
        if (msgId in streamingMsgIds) return true
        val prefix = "$msgId|"
        if (streamIndex.keys.any { it.startsWith(prefix) }) return true
        if (streamBuffers.keys.any { it.startsWith(prefix) }) return true
        if (pendingDeltaBuffers.keys.any { it.startsWith("p|$msgId|") }) return true
        return false
    }

    /**
     * Merges a fresh server copy of an actively streaming assistant message into the local
     * streaming state: fresh raw text is combined with local/pending tails without duplicating
     * deltas, streaming flags stay live, and consumed pending deltas are removed.
     */
    private fun mergeStreamingMessage(server: UiMessage, local: UiMessage, msgId: String): UiMessage {
        val pendingPrefix = "p|$msgId|"
        val pendingByKey = HashMap<String, String>()
        val pendingKeys = pendingDeltaBuffers.keys.filter { it.startsWith(pendingPrefix) }
        for (key in pendingKeys) {
            val parts = key.split('|', limit = 4)
            if (parts.size == 4) {
                val rest = "$msgId|${parts[2]}|${parts[3]}"
                pendingByKey[rest] = pendingDeltaBuffers.remove(key)?.toString().orEmpty()
            } else {
                pendingDeltaBuffers.remove(key)
            }
        }
        // Flushed text buffers are rebuilt from the merged part text on the next delta.
        streamBuffers.keys.removeAll { it.startsWith("$msgId|") }

        val serverTexts = server.content.filterIsInstance<ContentPart.Text>()
        val serverReasonings = server.content.filterIsInstance<ContentPart.Reasoning>()
        val serverTools = server.content.filterIsInstance<ContentPart.Tool>()
        val serverToolsByCallId = HashMap<String, ContentPart.Tool>()
        for (t in serverTools) if (t.callId.isNotEmpty()) serverToolsByCallId.putIfAbsent(t.callId, t)
        val localToolIds = local.content.filterIsInstance<ContentPart.Tool>().mapTo(HashSet()) { it.callId }
        val knownToolIds = localToolIds + serverToolsByCallId.keys
        // Unflushed tool patches/text-input deltas of this message: apply them to the local tool
        // state before merging so they are not replayed twice after reconcile.
        val pendingToolPatchesByCall = HashMap<String, PendingToolPatch>()
        val patchKeys = pendingToolPatches.keys.filter { it.msgId == msgId && it.callId in knownToolIds }
        for (key in patchKeys) pendingToolPatches.remove(key)?.let { pendingToolPatchesByCall[key.callId] = it }
        val pendingToolInputByCall = HashMap<String, String>()
        val toolInputKeys = pendingDeltaBuffers.keys.filter { key ->
            key.startsWith("t|$msgId|") && key.removePrefix("t|$msgId|") in knownToolIds
        }
        for (key in toolInputKeys) {
            val sb = pendingDeltaBuffers.remove(key) ?: continue
            val callId = key.removePrefix("t|$msgId|")
            if (callId.isNotEmpty()) {
                pendingToolInputByCall[callId] = (pendingToolInputByCall[callId] ?: "") + sb.toString()
            }
        }

        val merged = ArrayList<ContentPart>(maxOf(local.content.size, server.content.size))
        var textOrdinal = 0
        var reasoningOrdinal = 0
        val usedServerToolIds = HashSet<String>()

        fun keyOf(kind: String, ordinal: Int) = "$msgId|$kind|$ordinal"

        for (p in local.content) {
            when (p) {
                is ContentPart.Text -> {
                    val ordinal = textOrdinal++
                    val pending = pendingByKey.remove(keyOf("text", ordinal)).orEmpty()
                    val serverPart = serverTexts.getOrNull(ordinal)
                    val text = mergeStreamText(serverPart?.text ?: "", p.text, pending)
                    merged.add(p.copy(text = text))
                }
                is ContentPart.Reasoning -> {
                    val ordinal = reasoningOrdinal++
                    val pending = pendingByKey.remove(keyOf("reasoning", ordinal)).orEmpty()
                    val serverPart = serverReasonings.getOrNull(ordinal)
                    val text = mergeStreamText(serverPart?.text ?: "", p.text, pending)
                    merged.add(p.copy(text = text, seconds = p.seconds ?: serverPart?.seconds))
                }
                is ContentPart.Tool -> {
                    var localTool = applyPendingToolPatch(p, pendingToolPatchesByCall.remove(p.callId))
                    pendingToolInputByCall.remove(p.callId)?.let { delta ->
                        if (delta.isNotEmpty()) localTool = localTool.copy(inputText = localTool.inputText + delta)
                    }
                    val serverTool = if (p.callId.isNotEmpty()) serverToolsByCallId[p.callId] else null
                    if (serverTool != null) {
                        usedServerToolIds.add(p.callId)
                        merged.add(mergeStreamingTool(localTool, serverTool))
                    } else {
                        merged.add(localTool)
                    }
                }
                else -> merged.add(p)
            }
        }
        for (i in textOrdinal until serverTexts.size) {
            val sp = serverTexts[i]
            val pending = pendingByKey.remove(keyOf("text", i)).orEmpty()
            val text = mergeStreamText(sp.text, "", pending)
            merged.add(sp.copy(text = text, streaming = false))
        }
        for (i in reasoningOrdinal until serverReasonings.size) {
            val sp = serverReasonings[i]
            val pending = pendingByKey.remove(keyOf("reasoning", i)).orEmpty()
            val text = mergeStreamText(sp.text, "", pending)
            merged.add(sp.copy(text = text, streaming = false))
        }
        for (t in serverTools) {
            if (t.callId in usedServerToolIds) continue
            usedServerToolIds.add(t.callId)
            var mergedTool = applyPendingToolPatch(t, pendingToolPatchesByCall.remove(t.callId))
            pendingToolInputByCall.remove(t.callId)?.let { delta ->
                if (delta.isNotEmpty()) mergedTool = mergedTool.copy(inputText = mergedTool.inputText + delta)
            }
            merged.add(mergedTool)
        }
        if (pendingByKey.isNotEmpty()) {
            val leftovers = pendingByKey.entries.sortedWith(
                compareBy(
                    { it.key.substringAfter("$msgId|").substringBefore('|') },
                    { it.key.substringAfterLast('|').toIntOrNull() ?: 0 },
                )
            )
            for ((key, delta) in leftovers) {
                if (delta.isEmpty()) continue
                val kind = key.removePrefix("$msgId|").substringBefore('|')
                when (kind) {
                    "text" -> {
                        merged.add(ContentPart.Text(delta, streaming = true))
                        streamIndex[key] = merged.lastIndex
                        streamBuffers.remove(key)
                        streamingMsgIds.add(msgId)
                    }
                    "reasoning" -> {
                        merged.add(ContentPart.Reasoning(delta, streaming = true))
                        streamIndex[key] = merged.lastIndex
                        streamBuffers.remove(key)
                        streamingMsgIds.add(msgId)
                    }
                }
            }
        }
        return mergeLocalMessageState(server, local).copy(content = merged, streaming = true)
    }

    private fun isTerminalToolStatus(status: String): Boolean =
        status == "completed" || status == "error" || status == "failed" || status == "success"

    private fun pickLongerToolText(local: String, server: String): String = when {
        server.isEmpty() -> local
        local.isEmpty() -> server
        server == local -> server
        server.startsWith(local) -> server
        local.startsWith(server) -> local
        server.contains(local) -> server
        local.contains(server) -> local
        else -> if (server.length >= local.length) server else local
    }

    private fun applyPendingToolPatch(t: ContentPart.Tool, patch: PendingToolPatch?): ContentPart.Tool {
        if (patch == null) return t
        var out = t
        if (patch.hasMetadata && patch.metadata != null) out = out.copy(metadata = patch.metadata)
        if (patch.hasOutput && patch.output.isNotEmpty() &&
            (out.status == "running" || out.status == "streaming")
        ) {
            out = out.copy(output = patch.output)
        }
        return out
    }

    /**
     * Merges a fresh server tool part into the local one: server terminal status and newer
     * output/metadata/input/files win over stale local running/streaming state, while locally
     * streamed input/output not yet reflected by the server is preserved without duplication.
     */
    private fun mergeStreamingTool(local: ContentPart.Tool, server: ContentPart.Tool): ContentPart.Tool {
        val serverTerminal = isTerminalToolStatus(server.status)
        val localTerminal = isTerminalToolStatus(local.status)
        val status = when {
            serverTerminal -> server.status
            localTerminal -> local.status
            server.status.isNotBlank() && server.status != "streaming" -> server.status
            else -> local.status
        }
        val output = pickLongerToolText(local.output, server.output)
        val inputText = pickLongerToolText(local.inputText, server.inputText)
        val input = when {
            server.input != null && local.input != null ->
                if (server.input.toString().length >= local.input.toString().length) server.input else local.input
            server.input != null && (serverTerminal || local.input == null) -> server.input
            else -> local.input
        }
        val metadata = when {
            server.metadata != null && (local.metadata == null || serverTerminal) -> server.metadata
            local.metadata != null -> local.metadata
            else -> server.metadata
        }
        val files = when {
            server.files.isNotEmpty() && (local.files.isEmpty() || serverTerminal) -> server.files
            local.files.isNotEmpty() -> local.files
            else -> server.files
        }
        val images = when {
            server.images.isNotEmpty() && (local.images.isEmpty() || serverTerminal) -> server.images
            local.images.isNotEmpty() -> local.images
            else -> server.images
        }
        val error = when {
            serverTerminal && (server.status == "completed" || server.status == "success") -> null
            serverTerminal -> server.error ?: local.error
            else -> local.error ?: server.error
        }
        return local.copy(
            name = server.name.ifBlank { local.name },
            status = status,
            input = input,
            inputText = inputText,
            output = output,
            error = error,
            metadata = metadata,
            files = files,
            images = images,
            created = if (local.created > 0) local.created else server.created,
            ran = local.ran ?: server.ran,
            completed = when {
                serverTerminal -> server.completed ?: local.completed ?: System.currentTimeMillis()
                local.completed != null -> local.completed
                else -> server.completed
            },
        )
    }

    /** Combines server text, already shown local text and unflushed pending deltas without overlap. */
    private fun mergeStreamText(serverText: String, localText: String, pending: String): String {
        val localFull = localText + pending
        return when {
            serverText.isEmpty() -> localFull
            localFull.isEmpty() -> serverText
            serverText.startsWith(localFull) -> serverText
            localFull.startsWith(serverText) -> localFull
            serverText.contains(localFull) -> serverText
            localFull.contains(serverText) -> localFull
            else -> {
                var common = 0
                val lim = minOf(serverText.length, localFull.length)
                while (common < lim && serverText[common] == localFull[common]) common++
                if (localFull.length - common >= serverText.length - common) localFull else serverText
            }
        }
    }

    private fun sameAttachmentSet(a: List<AttachmentInfo>, b: List<AttachmentInfo>): Boolean {
        if (a.size != b.size) return false
        for (i in a.indices) {
            val x = a[i]
            val y = b[i]
            if (x.name != null && y.name != null && x.name != y.name) return false
            if (!x.mime.isNullOrBlank() && !y.mime.isNullOrBlank() &&
                !x.mime.equals(y.mime, ignoreCase = true)
            ) return false
        }
        return true
    }

    /** Re-maps text/reasoning part keys of [msgId] to their ordinals in the replaced content. */
    private fun remapStreamState(msgId: String, m: UiMessage) {
        val prefix = "$msgId|"
        val keys = streamIndex.keys.filter { it.startsWith(prefix) }
        for (key in keys) {
            val rest = key.removePrefix(prefix)
            val kind = rest.substringBefore('|')
            val ordinal = rest.substringAfter('|', "").toIntOrNull()
            var idx = -1
            if (ordinal != null) {
                var seen = 0
                for (i in m.content.indices) {
                    val p = m.content[i]
                    val match = when (kind) {
                        "text" -> p is ContentPart.Text
                        "reasoning" -> p is ContentPart.Reasoning
                        else -> false
                    }
                    if (match) {
                        if (seen == ordinal) {
                            idx = i
                            break
                        }
                        seen++
                    }
                }
            }
            if (idx >= 0) {
                streamIndex[key] = idx
                streamBuffers.remove(key)
            } else {
                streamIndex.remove(key)
                streamBuffers.remove(key)
            }
        }
    }

    private suspend fun refreshMessagesInternal(id: String) {
        val (raw, next) = fetchRecentMessages(id, startCursor = null, targetUserMessages = 10)
        if (currentSessionId != id) return
        val archived = isSessionArchivedForCache(id) || currentSession?.isArchived == true
        val previousMessages = messages
        val previousById = HashMap<String, UiMessage>(previousMessages.size)
        for (m in previousMessages) previousById[m.id] = m
        val streamReuseAllowed = id in activeSessions
        val cachedState = transcriptCacheState?.takeIf { it.sessionId == id }
        val page = withContext(Dispatchers.IO) {
            val freshAsc = raw.reversed()
            // Move embedded base64 pictures/PDFs out of JSON before caching or keeping in memory.
            freshAsc.forEach { MessageMedia.sanitizeMessage(it) }
            val freshEntries = freshAsc.map { cachedRawEntry(it) }
            var finalEntries: List<CachedRawMessage> = freshEntries
            var finalNext = next
            var finalHasMore = next != null
            var bytes: Long? = null
            var newState: TranscriptCacheState? = null
            var existingEntries: List<CachedRawMessage> = emptyList()
            if (archived) {
                // Archived chats are loaded from the server only and never grow the cache again.
                existingEntries = cachedState?.messages ?: emptyList()
                cache.remove("messages:$id")
                cache.remove("messages_meta:$id")
                bytes = cache.approximateBytes()
                newState = TranscriptCacheState(id, finalEntries, finalNext, finalHasMore && finalNext != null)
            } else {
                // Keep older pages already cached before the fresh recent window.
                val existingMeta: Pair<String?, Boolean>?
                if (cachedState != null) {
                    existingEntries = cachedState.messages
                    existingMeta = cachedState.next to cachedState.hasMore
                } else {
                    existingEntries = parseCachedRawEntries(cache.get("messages:$id"))
                    existingMeta = readHistoryMeta(id)
                }
                val freshFirstId = freshEntries.firstOrNull()?.id
                val idx = if (freshFirstId.isNullOrBlank()) -1 else existingEntries.indexOfFirst { it.id == freshFirstId }
                if (idx > 0) {
                    finalEntries = existingEntries.subList(0, idx) + freshEntries
                    if (existingMeta != null) {
                        finalNext = existingMeta.first
                        finalHasMore = existingMeta.second && existingMeta.first != null
                    }
                }
                val sameContent = sameRawMessages(existingEntries, finalEntries)
                var changed = false
                if (!sameContent) {
                    val arr = JSONArray()
                    finalEntries.forEach { arr.put(it.obj) }
                    cache.put("messages:$id", arr.toString())
                    changed = true
                }
                val metaHasMore = finalHasMore && finalNext != null
                if (existingMeta?.first != finalNext || existingMeta?.second != metaHasMore) {
                    writeHistoryMeta(id, finalNext, finalHasMore)
                    changed = true
                }
                if (changed) bytes = cache.approximateBytes()
                newState = TranscriptCacheState(
                    sessionId = id,
                    messages = if (!changed && existingEntries.isNotEmpty()) existingEntries else finalEntries,
                    next = finalNext,
                    hasMore = metaHasMore,
                )
            }
            // Reuse previously parsed instances when the raw JSON is unchanged; parse only changed messages.
            val prevFpById = HashMap<String, Long>(existingEntries.size)
            for (e in existingEntries) if (e.id.isNotBlank()) prevFpById[e.id] = e.fingerprint
            val parsed = ArrayList<UiMessage>(finalEntries.size)
            var sameInstances = previousMessages.size == finalEntries.size
            for (i in finalEntries.indices) {
                val entry = finalEntries[i]
                val prev = if (entry.id.isNotBlank()) previousById[entry.id] else null
                val prevFp = if (entry.id.isNotBlank()) prevFpById[entry.id] else null
                // Reuse the parsed instance only when the raw JSON is unchanged AND it carries no
                // stale local streaming state (a finished session may have been left streaming
                // after a background finish). Local timing/token metrics are carried over below.
                val canReuse = prev != null && prevFp != null && prevFp == entry.fingerprint &&
                    (!hasPendingStreaming(prev) || streamReuseAllowed)
                val msg = if (canReuse) prev else mergeLocalMessageState(parseMessage(entry.obj), prev)
                parsed.add(msg)
                if (sameInstances && previousMessages[i] !== msg) sameInstances = false
            }
            val stable = if (sameInstances) previousMessages else parsed
            HistoryPage(stable, finalNext, finalHasMore, bytes, newState)
        }
        if (currentSessionId != id) return
        val history = page
        transcriptCacheState = history.cacheState
        // A finished session should have all queued deltas applied before its streaming
        // bookkeeping is finalized and dropped.
        if (id !in activeSessions) flushPendingDeltasNow()
        // Merge messages that changed on main while the IO refresh was in flight: preserve local
        // and SSE updates, keep messages that appeared only on main (local_..., new assistant)
        // and never resurrect entries removed locally by reset/edit.
        val current = messages
        val currentById = HashMap<String, UiMessage>(current.size)
        for (m in current) currentById[m.id] = m
        val emitted = HashSet<String>(history.messages.size + current.size)
        val out = ArrayList<UiMessage>(history.messages.size + current.size)
        for (h in history.messages) {
            val cur = currentById[h.id]
            val prev = previousById[h.id]
            if (cur == null) {
                if (prev != null) continue
                out.add(h)
                emitted.add(h.id)
                continue
            }
            val activeStream = cur.type == "assistant" && id in activeSessions &&
                (hasStreamState(h.id) || cur.streaming)
            val kept = when {
                cur !== prev -> cur
                activeStream && h !== cur -> mergeStreamingMessage(h, cur, h.id)
                hasPendingStreaming(cur) && !streamReuseAllowed -> mergeLocalMessageState(h, cur)
                else -> h
            }
            out.add(kept)
            emitted.add(h.id)
        }
        val merged: List<UiMessage> = if (current.all { it.id in emitted }) out else {
            val outIndex = HashMap<String, Int>(out.size)
            out.forEachIndexed { idx, m -> outIndex[m.id] = idx }
            val currentIndexById = HashMap<String, Int>(current.size)
            for (i in current.indices) currentIndexById[current[i].id] = i
            val historyIndexById = HashMap<String, Int>(history.messages.size)
            for (i in history.messages.indices) {
                val hid = history.messages[i].id
                if (hid.isNotBlank()) historyIndexById.putIfAbsent(hid, i)
            }
            val insertsAfter = HashMap<Int, MutableList<UiMessage>>()
            val claimedServerMessages = HashSet<String>()
            var lastKnown = -1
            for (m in current) {
                val idx = outIndex[m.id]
                if (idx != null) {
                    lastKnown = idx
                    continue
                }
                // A sent local user message is replaced by the matching new server message once it
                // appears in history (failed ones keep their inline НЕ ОТПРАВЛЕНО state). Matching
                // is one-to-one and repeats on every reconcile: all server user messages are
                // considered, including ones already known from previousById.
                if (m.id.startsWith("local_") && m.localError == null && m.type == "user") {
                    val mIdx = currentIndexById[m.id] ?: -1
                    // Older history pages are those before the last message shared with `current`
                    // that sits BEFORE this local bubble (messages after it, like a streaming
                    // assistant reply, must not hide a fresh server echo of this local message).
                    var boundHistoryIdx = -1
                    if (mIdx > 0) {
                        for (i in mIdx - 1 downTo 0) {
                            val sharedIdx = historyIndexById[current[i].id]
                            if (sharedIdx != null) {
                                boundHistoryIdx = sharedIdx
                                break
                            }
                        }
                    }
                    val hasTime = m.created > 0
                    var best: UiMessage? = null
                    var bestDist = Long.MAX_VALUE
                    history.messages.forEachIndexed { hIdx, h ->
                        if (h.type != "user" || h.id in claimedServerMessages || h.id == m.id) return@forEachIndexed
                        if (h.text != m.text || !sameAttachmentSet(h.files, m.files)) return@forEachIndexed
                        val hCurIdx = currentIndexById[h.id]
                        // Removed locally or older server row placed before this local bubble.
                        if (hCurIdx == null && h.id in previousById) return@forEachIndexed
                        if (hCurIdx != null && mIdx >= 0 && hCurIdx <= mIdx) return@forEachIndexed
                        // Older history pages ahead of the shared rows preceding this local bubble.
                        if (hCurIdx == null && hIdx <= boundHistoryIdx) return@forEachIndexed
                        val brandNew = hCurIdx == null && h.id !in previousById
                        // Brand-new recent echoes tolerate clock skew; known rows use a symmetric window.
                        if (!brandNew && hasTime && h.created > 0 &&
                            kotlin.math.abs(h.created - m.created) > 300_000L
                        ) return@forEachIndexed
                        val dist = if (hasTime && h.created > 0) kotlin.math.abs(h.created - m.created) else Long.MAX_VALUE
                        if (best == null || dist < bestDist) {
                            best = h
                            bestDist = dist
                        }
                    }
                    if (best != null) {
                        claimedServerMessages.add(best.id)
                        continue
                    }
                }
                insertsAfter.getOrPut(lastKnown) { ArrayList() }.add(m)
            }
            val withLocal = ArrayList<UiMessage>(out.size + current.size - emitted.size)
            insertsAfter[-1]?.let { withLocal.addAll(it) }
            for (i in out.indices) {
                withLocal.add(out[i])
                insertsAfter[i]?.let { withLocal.addAll(it) }
            }
            withLocal
        }
        val stableRaw = when {
            merged.size == current.size && merged.indices.all { merged[it] === current[it] } -> current
            merged.size == history.messages.size && merged.indices.all { merged[it] === history.messages[it] } -> history.messages
            else -> merged
        }
        // When the session is no longer running, never keep a stale local streaming flag.
        val stable = if (id in activeSessions) stableRaw else finalizeStreamingMessages(stableRaw)
        val unchanged = stable === messages && messages.isNotEmpty()
        if (!unchanged) {
            messages = stable
            reconcileShellMessages(id, stable, currentSession?.locationDir.orEmpty())
            resumeShellOutputPolling()
            // Keep stream part indices and buffered deltas while the stream is active; only
            // send/reset state for messages that disappeared or when the session finished.
            val stableById = HashMap<String, UiMessage>(stable.size)
            for (m in stable) stableById[m.id] = m
            if (id !in activeSessions) {
                streamingMsgIds.clear()
                streamIndex.clear()
                clearPendingDeltas()
            } else {
                val streamIds = HashSet<String>(streamingMessageIds())
                streamIds.addAll(streamingMsgIds)
                for (m in previousMessages) if (m.streaming) streamIds.add(m.id)
                for (m in current) if (m.streaming) streamIds.add(m.id)
                for (msgId in streamIds) {
                    val sm = stableById[msgId]
                    if (sm == null) {
                        resetStreamState(msgId)
                        continue
                    }
                    val source = currentById[msgId] ?: previousById[msgId]
                    if (source != null && source !== sm) {
                        // Reconcile replaced the streaming message object (fresh raw/merged):
                        // recalculate part indices against the new content, keep buffers intact.
                        remapStreamState(msgId, sm)
                    }
                }
            }
        }
        // Latest pages are requested newest-first, so older messages are behind cursor.next.
        hasMoreOlder = history.hasMore
        olderCursor = history.next.takeIf { history.hasMore }
        messagesLoading = false
        chatError = null
        history.cacheBytes?.let { cacheBytes = it }
    }

    fun loadOlder() {
        val id = currentSessionId ?: return
        val cursor = olderCursor ?: return
        if (loadingOlder) return
        loadingOlder = true
        viewModelScope.launch {
            try {
                val (raw, next) = fetchRecentMessages(id, startCursor = cursor, targetUserMessages = 10)
                if (currentSessionId != id) return@launch
                val currentMessages = messages
                val knownIds = currentMessages.mapTo(HashSet()) { it.id }
                val olderAsc = raw.reversed().filter { it.optString("id") !in knownIds }
                val archived = isSessionArchivedForCache(id) || currentSession?.isArchived == true
                val result = withContext(Dispatchers.IO) {
                    olderAsc.forEach { MessageMedia.sanitizeMessage(it) }
                    val parsed = olderAsc.map { parseMessage(it) }
                    if (!archived && olderAsc.isNotEmpty()) {
                        val existingRaw = rawObjects(cache.get("messages:$id"))
                        existingRaw.forEach { MessageMedia.sanitizeMessage(it) }
                        val existingIds = existingRaw.mapTo(HashSet()) { it.optString("id") }
                        val arr = JSONArray()
                        olderAsc.filter { it.optString("id") !in existingIds }.forEach { arr.put(it) }
                        existingRaw.forEach { arr.put(it) }
                        cache.put("messages:$id", arr.toString())
                        writeHistoryMeta(id, next, next != null)
                    } else if (!archived && olderAsc.isEmpty()) {
                        writeHistoryMeta(id, next, next != null)
                    }
                    parsed to cache.approximateBytes()
                }
                if (currentSessionId != id) return@launch
                if (transcriptCacheState?.sessionId == id) transcriptCacheState = null
                if (result.first.isNotEmpty()) messages = result.first + messages
                reconcileShellMessages(id, messages, currentSession?.locationDir.orEmpty())
                olderCursor = next
                hasMoreOlder = next != null
                cacheBytes = result.second
            } catch (e: Exception) {
                notice = e.message ?: "Не удалось загрузить историю"
            } finally {
                loadingOlder = false
            }
        }
    }

    private suspend fun loadUsageInternal(id: String) {
        val u = withContext(Dispatchers.IO) { api.getUsage(id) }
        if (currentSessionId == id) usage = u
    }

    fun refreshCurrentChat() {
        val id = currentSessionId ?: return
        viewModelScope.launch {
            try {
                refreshMessagesInternal(id)
                loadUsageInternal(id)
            } catch (e: Exception) {
                chatError = e.message
                onNetworkError(e)
            }
        }
    }

    /** Default agent for a new chat: the one chosen in Settings, otherwise build / first primary. */
    fun defaultAgentId(): String? {
        val primary = agents.filter { it.isPrimary && !it.hidden }
        val preferred = settings.defaultAgentId
        if (preferred.isNotBlank()) primary.firstOrNull { it.id == preferred }?.let { return it.id }
        return primary.firstOrNull { it.id == "build" }?.id ?: primary.firstOrNull()?.id
    }

    fun changeDefaultAgent(agentId: String) {
        settings.defaultAgentId = agentId
        notice = "Агент по умолчанию: " + agentName(agentId)
    }

    /** Creates a session right away (project "+") without asking for a project or agent. */
    fun createSessionQuick(dir: String, onDone: (Boolean) -> Unit = {}) {
        createSession(dir, defaultAgentId(), null, onDone)
    }

    /** Remember the last model used on this server and persist it for future new chats. */
    private fun rememberModel(model: ModelRef?) {
        if (model == null || model.id.isBlank() || model.providerID.isBlank()) return
        if (lastModel == model) return
        lastModel = model
        lastModelChangedSinceLoad = true
        settings.lastModel = model
    }

    fun createSession(dir: String, agent: String?, model: ModelRef?, onDone: (Boolean) -> Unit = {}) {
        if (dir.isBlank()) {
            notice = "Сначала выберите проект"
            onDone(false)
            return
        }
        val effectiveModel = model ?: lastModel
        viewModelScope.launch {
            try {
                val s = withContext(Dispatchers.IO) { api.createSession(dir, agent, effectiveModel) }
                sessions = listOf(s) + sessions.filter { it.id != s.id }
                persistSessionsCache()
                settings.lastDirectory = dir
                rememberModel(effectiveModel ?: s.model)
                sessionBackStack = emptyList()
                applyCurrentSessionId(s.id)
                currentSession = s
                messages = emptyList()
                transcriptCacheState = null
                permissions = emptyList()
                forms = emptyList()
                inbox = emptyList()
                usage = null
                chatError = null
                runError = null
                sending = false
                messagesLoading = false
                hasMoreOlder = false
                olderCursor = null
                streamIndex.clear()
                clearPendingDeltas()
                ensureContext(dir)
                onDone(true)
            } catch (e: Exception) {
                notice = e.message ?: "Не удалось создать сессию"
                onDone(false)
            }
        }
    }

    fun renameSession(id: String, title: String) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { api.updateSession(id, title = title) }
                sessions = sessions.map { if (it.id == id) it.copy(title = title) else it }
                if (currentSession?.id == id) currentSession = currentSession?.copy(title = title)
                persistSessionsCache()
            } catch (e: Exception) {
                notice = e.message ?: "Не удалось переименовать"
            }
        }
    }

    /**
     * Ask the server's default model for a short title for [sessionId], based on the conversation
     * (loaded messages when available, otherwise the last page fetched from the server).
     */
    suspend fun suggestTitle(sessionId: String): String? {
        val msgs: List<UiMessage> = if (currentSessionId == sessionId && messages.isNotEmpty()) {
            messages
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    api.getMessages(sessionId, limit = 40, order = "desc").data.reversed().map {
                        MessageMedia.sanitizeMessage(it)
                        parseMessage(it)
                    }
                }.getOrDefault(emptyList())
            }
        }
        val userTexts = msgs.filter { it.type == "user" }.map { it.text }
        val assistantTexts = msgs.filter { it.type == "assistant" }.flatMap { m ->
            val parts = m.content.filterIsInstance<ContentPart.Text>().map { it.text }
            if (parts.isNotEmpty()) parts else listOf(m.text)
        }
        if (userTexts.none { it.isNotBlank() } && assistantTexts.none { it.isNotBlank() }) return null
        val prompt = pro.opencode.mobile.data.TitleGen.buildPrompt(userTexts, assistantTexts)
        val raw = withContext(Dispatchers.IO) { api.generateText(prompt) }
        return pro.opencode.mobile.data.TitleGen.cleanTitle(raw).ifBlank { null }
    }

    /** Session-level "accept decisions automatically": allow all tool permissions for this session only. */
    fun setAutoApprove(id: String, enabled: Boolean) {
        val prev = sessions.firstOrNull { it.id == id }?.autoApprove
        sessions = sessions.map { if (it.id == id) it.copy(autoApprove = enabled) else it }
        if (currentSession?.id == id) currentSession = currentSession?.copy(autoApprove = enabled)
        persistSessionsCache()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { api.updateSession(id, autoApprove = enabled) }
                if (enabled) {
                    // Nothing left to ask in this session; the server will auto-allow new requests.
                    permissions = permissions.filter { it.sessionID != id }
                } else {
                    // The questions checkbox is shown only under the tool-permission switch.
                    setAutoAnswerForms(id, false)
                }
                scheduleSessionsRefresh(250)
            } catch (e: Exception) {
                sessions = sessions.map { if (it.id == id) it.copy(autoApprove = prev ?: false) else it }
                if (currentSession?.id == id) currentSession = currentSession?.copy(autoApprove = prev ?: false)
                persistSessionsCache()
                notice = e.message ?: "Не удалось изменить авто-решения"
            }
        }
    }

    fun setArchived(id: String, archived: Boolean) {
        val now = System.currentTimeMillis()
        sessions = sessions.map { if (it.id == id) it.copy(archived = if (archived) now else null) else it }
        if (archived) purgeSessionCacheTree(id)
        persistSessionsCache()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { api.updateSession(id, archived = archived) }
                scheduleSessionsRefresh(300)
            } catch (e: Exception) {
                notice = e.message ?: "Не удалось изменить архив"
                scheduleSessionsRefresh(100)
            }
        }
    }

    fun deleteSession(id: String) {
        val backup = sessions
        sessions = sessions.filter { it.id != id }
        persistSessionsCache()
        if (transcriptCacheState?.sessionId == id) transcriptCacheState = null
        settings.removeSessionMcpNames(id)
        settings.removeChatScroll(id)
        if (currentSessionId == id) closeChat()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    cache.remove("messages:$id")
                    cache.remove("messages_meta:$id")
                    cache.remove("overview_preview:$id")
                    cache.remove("subagent_stats:$id")
                }
                withContext(Dispatchers.IO) { api.deleteSession(id) }
            } catch (e: Exception) {
                sessions = backup
                persistSessionsCache()
                notice = e.message ?: "Не удалось удалить сессию"
            }
        }
    }

    fun forkSession(id: String) {
        viewModelScope.launch {
            try {
                val s = withContext(Dispatchers.IO) { api.forkSession(id) }
                sessions = listOf(s) + sessions
                persistSessionsCache()
                openSession(s.id)
                notice = "Создано ответвление сессии"
            } catch (e: Exception) {
                notice = e.message ?: "Не удалось создать ответвление"
            }
        }
    }

    fun compactSession(id: String) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { api.compactSession(id) }
                notice = "Сжатие сессии запущено"
            } catch (e: Exception) {
                notice = e.message ?: "Не удалось сжать сессию"
            }
        }
    }

    // ---- cost estimation ---------------------------------------------------

    /**
     * Cost of one assistant/compaction message: the server-reported cost when present,
     * otherwise an estimate from tokens × model prices (subscription providers report 0).
     */
    fun messageCost(msg: UiMessage, fallbackModel: ModelRef? = null): Double {
        val actual = msg.cost ?: 0.0
        if (actual > 0.0) return actual
        return estimateCost(msg.tokens, modelInfo(msg.model ?: fallbackModel) ?: defaultModel)
    }

    /** Total session cost with the same fallback based on the session's accumulated tokens. */
    fun sessionCost(session: SessionInfo): Double {
        if (session.cost > 0.0) return session.cost
        val model = modelInfo(session.model) ?: defaultModel
        return estimateCost(session.tokens, model)
    }

    fun togglePin(id: String) {
        pinned = if (pinned.contains(id)) pinned - id else pinned + id
        settings.pinned = pinned
    }

    fun toggleFavoriteModel(providerID: String, modelID: String) {
        val key = "$providerID/$modelID"
        favorites = if (favorites.contains(key)) favorites - key else favorites + key
        settings.favorites = favorites
    }

    fun toggleProjectCollapsed(projectId: String) {
        collapsedProjects = if (collapsedProjects.contains(projectId)) collapsedProjects - projectId else collapsedProjects + projectId
        settings.collapsedProjects = collapsedProjects
    }

    fun setModelForCurrent(model: ModelRef) {
        val id = currentSessionId ?: return
        val prev = currentSession?.model
        currentSession = currentSession?.copy(model = model)
        sessions = sessions.map { if (it.id == id) it.copy(model = model) else it }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { api.setModel(id, model) }
                rememberModel(model)
                persistSessionsCache()
            } catch (e: Exception) {
                currentSession = currentSession?.copy(model = prev)
                sessions = sessions.map { if (it.id == id) it.copy(model = prev) else it }
                notice = e.message ?: "Не удалось сменить модель"
            }
        }
    }

    fun setAgentForCurrent(agentId: String) {
        val id = currentSessionId ?: return
        val prev = currentSession?.agent
        currentSession = currentSession?.copy(agent = agentId)
        sessions = sessions.map { if (it.id == id) it.copy(agent = agentId) else it }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { api.setAgent(id, agentId) }
                persistSessionsCache()
            } catch (e: Exception) {
                currentSession = currentSession?.copy(agent = prev)
                notice = e.message ?: "Не удалось сменить агента"
            }
        }
    }

    // =======================================================================
    // Sending / interrupting
    // =======================================================================

    fun sendMessage(text: String, attachments: List<UiAttachment> = emptyList(), whileRunning: Boolean = false) {
        val id = currentSessionId ?: return
        if (text.isBlank() && attachments.isEmpty()) return
        if (sending) return
        val usedModel = currentSession?.model
        val steering = whileRunning || isSessionActive(id)
        val now = System.currentTimeMillis()
        val local = UiMessage(
            id = "local_${now}",
            type = "user",
            created = now,
            text = text,
            files = attachments.map { pro.opencode.mobile.data.AttachmentInfo(it.name, it.mime, it.base64, null) },
        )
        // A correction sent mid-run goes straight to the server as a steer message and shows up
        // in the inbox block until delivered; the transcript reconciles it when it lands.
        if (!steering) messages = messages + local
        runError = null
        chatError = null
        sending = true
        viewModelScope.launch {
            try {
                val trimmed = text.trim()
                val cmdMatch = if (attachments.isEmpty()) Regex("^/([A-Za-z0-9_.:-]+)(?:\\s+([\\s\\S]*))?$").matchEntire(trimmed) else null
                val command = cmdMatch?.let { m -> commands.firstOrNull { it.name == m.groupValues[1] } }
                if (command != null) {
                    // Built-in / plugin command: run it through the dedicated endpoint, not as plain text.
                    val args = cmdMatch.groupValues[2].trim()
                    withContext(Dispatchers.IO) { api.runCommand(id, command.name, args) }
                } else {
                    val files = attachments.map { a ->
                        JSONObject().apply {
                            put("uri", "data:${a.mime};base64,${a.base64}")
                            put("name", a.name)
                        }
                    }
                    // @skill and @subagent mentions: record them as attachments with their offsets.
                    val skillAtts = ArrayList<JSONObject>()
                    val agentAtts = ArrayList<JSONObject>()
                    Regex("@([\\p{L}\\p{N}_.-]+)").findAll(text).forEach { m ->
                        val token = m.groupValues[1]
                        val mention = JSONObject()
                            .put("start", m.range.first)
                            .put("end", m.range.last + 1)
                            .put("text", m.value)
                        val skill = skills.firstOrNull { it.id == token || it.name == token }
                        if (skill != null) {
                            skillAtts.add(JSONObject().put("id", skill.id).put("mention", mention))
                        } else {
                            val ag = agents.firstOrNull { it.id == token && !it.hidden }
                            if (ag != null) agentAtts.add(JSONObject().put("name", ag.id).put("mention", mention))
                        }
                    }
                    withContext(Dispatchers.IO) {
                        api.sendPrompt(
                            id, text, files,
                            delivery = if (steering) "steer" else null,
                            agents = agentAtts, skills = skillAtts,
                        )
                    }
                }
                sending = false
                rememberModel(usedModel)
                if (id !in activeSessions) activeSessions = activeSessions + id
                scheduleSessionsRefresh(1200)
                if (steering) {
                    refreshFormsAndInbox(id)
                    scheduleChatReconcile(id, 350)
                }
            } catch (e: Exception) {
                // Keep the failed message in the transcript with an inline error and a retry button.
                sending = false
                val err = e.message ?: "Не удалось отправить сообщение"
                if (steering) {
                    notice = err
                } else {
                    messages = messages.map { if (it.id == local.id) it.copy(localError = err) else it }
                }
            }
        }
    }

    /** Switch to a saved server profile (re-tests the saved URL/password and reconnects). */
    fun switchProfile(id: String) {
        val p = serverProfiles.firstOrNull { it.id == id } ?: return
        val prevConnection = connection
        connection = ConnState.CONNECTING
        connectionError = null
        viewModelScope.launch {
            val res = testConnection(p.url, p.password)
            res.onSuccess { info -> activateProfile(p, info) }
            res.onFailure {
                connection = prevConnection
                notice = "Профиль «${p.name}»: " + (it.message ?: "сервер недоступен")
            }
        }
    }

    fun deleteProfile(id: String) {
        val wasActive = activeProfileId == id
        serverProfiles = serverProfiles.filter { it.id != id }
        settings.serverProfiles = serverProfiles
        if (wasActive) {
            activeProfileId = ""
            settings.activeProfileId = ""
            val next = serverProfiles.firstOrNull()
            if (next != null) switchProfile(next.id) else disconnectServer()
        }
    }

    /** Remove a failed local message from the transcript. */
    fun dismissFailedMessage(localId: String) {
        messages = messages.filter { it.id != localId }
    }

    /** Resend a failed local message (text + its attachments). */
    fun retryMessage(msg: UiMessage) {
        if (msg.localError == null) return
        val atts = msg.files.mapNotNull(::uiAttachmentFromInfo)
        messages = messages.filter { it.id != msg.id }
        sendMessage(msg.text, atts)
    }

    fun stopCurrent() {
        val id = currentSessionId ?: return
        viewModelScope.launch {
            try {
                val interrupted = withContext(Dispatchers.IO) { api.interrupt(id) }
                if (!interrupted) {
                    notice = "Сервер не подтвердил остановку"
                    scheduleSessionsRefresh(300)
                    scheduleChatReconcile(id, 150)
                    return@launch
                }
                if (id in activeSessions) activeSessions = activeSessions - id
                scheduleSessionsRefresh(300)
                // A prompt queued while the agent was busy must not stay stuck after stopping:
                // switching pending user items to "steer" wakes the session execution again.
                delay(250)
                val waiting = withContext(Dispatchers.IO) {
                    runCatching { api.listInbox(id) }.getOrNull().orEmpty()
                }.filter { it.type == "user" }
                if (waiting.isNotEmpty()) {
                    for (item in waiting) {
                        runCatching { withContext(Dispatchers.IO) { api.setInboxDelivery(id, item.id, "steer") } }
                    }
                    if (currentSessionId == id) {
                        val ids = waiting.map { it.id }.toSet()
                        inbox = inbox.map { if (it.id in ids) it.copy(delivery = "steer") else it }
                    }
                    delay(350)
                    if (currentSessionId == id) {
                        refreshFormsAndInbox(id)
                        scheduleChatReconcile(id, 250)
                        scheduleSessionsRefresh(300)
                    }
                }
            } catch (e: Exception) {
                notice = e.message ?: "Не удалось остановить"
            }
        }
    }

    fun replyPermission(request: PermissionRequestInfo, decision: String) {
        permissions = permissions.filter { it.id != request.id }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { api.replyPermission(request.sessionID, request.id, decision) }
            } catch (e: Exception) {
                notice = e.message ?: "Не удалось отправить разрешение"
            }
        }
    }

    // =======================================================================
    // MCP
    // =======================================================================

    /** Opens the MCP sheet for a concrete chat/session, scoped to its project directory. */
    fun openSessionMcp(session: SessionInfo) {
        val dir = session.locationDir
        val sid = session.id
        mcpSessionId = sid
        if (dir != mcpDir) {
            mcpDir = dir
            mcpServers = emptyList()
            viewModelScope.launch {
                val cached = withContext(Dispatchers.IO) {
                    cache.get("mcp:${dir.ifBlank { "default" }}")?.let { parseCachedMcp(it) }
                }
                if (mcpDir == dir && mcpServers.isEmpty()) mcpServers = cached ?: emptyList()
            }
        }
        mcpError = null
        viewModelScope.launch {
            reconcileSessionMcpInternal(sid, dir)
            if (currentSessionId == sid && mcpSessionId == sid) refreshMcp()
        }
    }

    fun closeMcp() {
        mcpSessionId = ""
    }

    fun refreshMcp() {
        val dir = mcpDir
        viewModelScope.launch {
            mcpLoading = true
            mcpError = null
            try {
                val list = withContext(Dispatchers.IO) { api.listMcp(dir.ifBlank { null }) }
                if (mcpDir == dir) {
                    mcpServers = list
                    val json = list.mcpToJson()
                    withContext(Dispatchers.IO) {
                        runCatching { cache.put("mcp:${dir.ifBlank { "default" }}", json) }
                    }
                }
            } catch (e: Exception) {
                if (mcpDir == dir) mcpError = e.message ?: "Не удалось загрузить MCP"
            } finally {
                if (mcpDir == dir) mcpLoading = false
            }
        }
    }

    private fun connectedMcpNames(list: List<McpServer>): Set<String> =
        list.filter { it.status == "connected" || it.status == "pending" }.map { it.name }.toSet()

    /**
     * Applies a session's saved MCP set to the server runtime for its project directory.
     * Sessions without a saved set leave the server's current state untouched.
     */
    private suspend fun reconcileSessionMcpInternal(sessionId: String, dir: String) {
        val saved = settings.sessionMcpNames(sessionId) ?: return
        val list = runCatching {
            withContext(Dispatchers.IO) { api.listMcp(dir.ifBlank { null }) }
        }.getOrNull() ?: return
        for (s in list) {
            if (currentSessionId != sessionId) return
            val want = s.name in saved
            val isOn = s.status == "connected" || s.status == "pending"
            runCatching {
                if (want && !isOn) {
                    withContext(Dispatchers.IO) { api.mcpConnect(s.name, dir.ifBlank { null }) }
                } else if (!want && isOn) {
                    withContext(Dispatchers.IO) { api.mcpDisconnect(s.name, dir.ifBlank { null }) }
                }
            }
        }
    }

    private fun updateSessionMcpSet(sessionId: String, transform: (Set<String>) -> Set<String>) {
        if (sessionId.isBlank()) return
        val current = settings.sessionMcpNames(sessionId) ?: connectedMcpNames(mcpServers)
        settings.setSessionMcpNames(sessionId, transform(current))
    }

    fun toggleMcp(server: McpServer, enable: Boolean) {
        val dir = mcpDir
        val sid = mcpSessionId
        val name = server.name
        updateSessionMcpSet(sid) { if (enable) it + name else it - name }
        mcpBusy = mcpBusy + name
        mcpError = null
        mcpServers = mcpServers.map {
            if (it.name == name) it.copy(status = "pending", error = null) else it
        }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (enable) api.mcpConnect(name, dir.ifBlank { null }) else api.mcpDisconnect(name, dir.ifBlank { null })
                }
                // The server connects/disconnects asynchronously; poll a few times to reflect the final state.
                for (delayMs in listOf(350L, 900L, 1800L, 3000L)) {
                    delay(delayMs)
                    val list = runCatching { withContext(Dispatchers.IO) { api.listMcp(dir.ifBlank { null }) } }.getOrNull() ?: continue
                    if (mcpDir == dir) {
                        mcpServers = list
                        val json = list.mcpToJson()
                        withContext(Dispatchers.IO) {
                            runCatching { cache.put("mcp:${dir.ifBlank { "default" }}", json) }
                        }
                    }
                    val cur = list.firstOrNull { it.name == name }
                    if (cur != null && cur.status != "pending") break
                }
            } catch (e: Exception) {
                mcpError = e.message ?: "Ошибка переключения MCP"
                runCatching {
                    val list = withContext(Dispatchers.IO) { api.listMcp(dir.ifBlank { null }) }
                    if (mcpDir == dir) mcpServers = list
                }
            } finally {
                mcpBusy = mcpBusy - name
            }
        }
    }

    fun addMcpServer(name: String, config: JSONObject) {
        val dir = mcpDir
        val sid = mcpSessionId
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { api.mcpAdd(name, config, dir.ifBlank { null }) }
                updateSessionMcpSet(sid) { it + name }
                notice = "MCP-сервер «$name» добавлен"
                refreshMcp()
            } catch (e: Exception) {
                mcpError = e.message ?: "Не удалось добавить MCP-сервер"
            }
        }
    }

    fun removeMcpServer(server: McpServer) {
        val dir = mcpDir
        val sid = mcpSessionId
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { api.mcpRemove(server.name, dir.ifBlank { null }) }
                if (sid.isNotBlank()) {
                    settings.sessionMcpNames(sid)?.let { saved ->
                        settings.setSessionMcpNames(sid, saved - server.name)
                    }
                }
                mcpServers = mcpServers.filter { it.name != server.name }
                val json = mcpServers.mcpToJson()
                withContext(Dispatchers.IO) {
                    runCatching { cache.put("mcp:${dir.ifBlank { "default" }}", json) }
                }
                notice = "MCP-сервер «${server.name}» удалён из конфигурации"
            } catch (e: Exception) {
                mcpError = e.message ?: "Не удалось удалить MCP-сервер"
            }
        }
    }

    // =======================================================================
    // Chat images (user attachments are decoded in the UI; assistant markdown
    // images and local files are loaded here, through the PC relay when local)
    // =======================================================================

    /**
     * True when the server is reached through a public address (tunnel / internet) rather than a
     * local/private one. Remote mode saves traffic: sent photos are re-encoded and viewed images
     * are compressed on the PC before transfer; in local mode everything goes without re-encoding.
     */
    private var networkRemoteUrl: String? = null
    private var networkRemoteCached = false
    val networkRemote: Boolean
        get() {
            val url = settings.serverUrl
            if (url != networkRemoteUrl) {
                networkRemoteUrl = url
                networkRemoteCached = LocalSites.isRemoteServer(url)
            }
            return networkRemoteCached
        }

    /** Byte-budget LRU: keeps recently viewed images warm without clearing all on overflow. */
    val imageCache = object : LruCache<String, Bitmap>(20 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    /** In-flight image loads keyed like [imageCacheKey]: identical concurrent requests share one PC relay call. */
    private val imageLoadLock = Any()
    private val imageLoads = HashMap<String, kotlinx.coroutines.Deferred<Bitmap?>>()
    /** Failed image loads are remembered briefly so scrolling a row back does not retry the network. */
    private val failedImages = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val imageHttp: okhttp3.OkHttpClient = okhttp3.OkHttpClient.Builder()
        .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(25, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    private fun imageCacheKey(src: String, full: Boolean): String {
        val prefix = if (full) "full|" else "preview|"
        // Data URLs can be megabytes; hash them instead of copying the whole string into a key.
        return if (src.length > 512) {
            prefix + src.length + ":" + src.hashCode()
        } else {
            prefix + src
        }
    }

    fun cachedImage(src: String, full: Boolean = false): Bitmap? = imageCache.get(imageCacheKey(src, full))

    private fun directHttpBytes(url: String): ByteArray {
        val req = okhttp3.Request.Builder().url(url).header("User-Agent", "Mozilla/5.0 OCV2/2.0").build()
        return imageHttp.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.bytes() ?: ByteArray(0) else ByteArray(0) }
    }

    /**
     * Load an image for chat. [full] = false gives a preview: on a remote connection it is
     * compressed on the PC first (less mobile traffic). [full] = true is used by the fullscreen
     * viewer and always fetches the original quality.
     */
    suspend fun loadImage(src: String, full: Boolean = false): Bitmap? {
        val s = src.trim()
        if (s.isEmpty()) return null
        val key = imageCacheKey(s, full)
        imageCache.get(key)?.let { return it }
        val now = System.currentTimeMillis()
        failedImages[key]?.let { until ->
            if (now < until) return null
            failedImages.remove(key)
        }
        val remote = networkRemote
        val compressPreview = remote && !full
        val deferred = synchronized(imageLoadLock) {
            imageCache.get(key)?.let { return it }
            failedImages[key]?.let { until -> if (System.currentTimeMillis() < until) return null }
            imageLoads[key] ?: viewModelScope.async(Dispatchers.IO) {
                try {
                    if (!isActive) return@async null
                    val bmp = runCatching {
                        val bytes: ByteArray = when {
                            LocalMedia.isRef(s) -> LocalMedia.readBytes(s) ?: ByteArray(0)
                            s.startsWith("data:image", true) -> {
                                val b64 = s.substringAfter("base64,", "")
                                if (b64.isBlank()) ByteArray(0) else Base64.decode(b64, Base64.DEFAULT)
                            }
                            s.startsWith("http://", true) || s.startsWith("https://", true) -> {
                                if (localSitesRelay && LocalSites.shouldRelay(s)) {
                                    // Local site on the PC: the phone cannot reach it directly.
                                    if (compressPreview) {
                                        relay.fetchImageCompressed(s)?.takeIf { it.isNotEmpty() }
                                            ?: relay.fetch(s, "GET", emptyMap()).body
                                    } else {
                                        relay.fetch(s, "GET", emptyMap()).body
                                    }
                                } else if (compressPreview) {
                                    // Remote phone preview: let the PC download and downscale the picture.
                                    relay.fetchImageCompressed(s)?.takeIf { it.isNotEmpty() } ?: directHttpBytes(s)
                                } else {
                                    // Local network or fullscreen view: full quality straight from the source.
                                    directHttpBytes(s)
                                }
                            }
                            else -> {
                                val path = s.removePrefix("file:///").removePrefix("file://")
                                if (path.isBlank()) ByteArray(0)
                                else if (compressPreview) {
                                    relay.readImageFileCompressed(path)?.takeIf { it.isNotEmpty() } ?: relay.readFile(path)
                                } else {
                                    relay.readFile(path)
                                }
                            }
                        }
                        if (!isActive) return@async null
                        if (bytes.isEmpty()) return@runCatching null
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                        val cap = when {
                            full -> 4096
                            else -> 1280
                        }
                        var sample = 1
                        while (bounds.outWidth / sample > cap || bounds.outHeight / sample > cap) sample *= 2
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                    }.getOrNull()
                    if (bmp != null) {
                        failedImages.remove(key)
                        // Huge fullscreen bitmaps would blow the cache budget; keep previews only.
                        if (bmp.byteCount <= 8 * 1024 * 1024) imageCache.put(key, bmp)
                    } else {
                        failedImages[key] = System.currentTimeMillis() + 60_000L
                    }
                    bmp
                } finally {
                    synchronized(imageLoadLock) { imageLoads.remove(key) }
                }
            }.also { imageLoads[key] = it }
        }
        return deferred.await()
    }

    // =======================================================================
    // Settings actions
    // =======================================================================

    fun changeThemeMode(mode: String) {
        themeMode = mode
        settings.themeMode = mode
    }

    fun changeAccentKey(key: String) {
        val normalized = if (key in AccentKeys) key else "amber"
        accentKey = normalized
        settings.accentKey = normalized
    }

    fun changeCustomAccent(hex: String) {
        val normalized = normalizeAccentHex(hex) ?: return
        customAccent = normalized
        settings.customAccent = normalized
    }

    fun changeShowReasoning(v: Boolean) {
        showReasoning = v
        settings.showReasoning = v
    }

    fun changeAutoExpandTools(v: Boolean) {
        autoExpandTools = v
        settings.autoExpandTools = v
    }

    fun changeBuiltinBrowser(v: Boolean) {
        builtinBrowser = v
        settings.builtinBrowser = v
    }

    fun changeLocalSitesRelay(v: Boolean) {
        localSitesRelay = v
        settings.localSitesRelay = v
    }

    fun changeSendOnEnter(v: Boolean) {
        sendOnEnter = v
        settings.sendOnEnter = v
    }

    fun changeVoiceInputEnabled(v: Boolean) {
        voiceInputEnabled = v
        settings.voiceInputEnabled = v
    }

    fun changeReasoningMetric(v: String) {
        val normalized = if (v == "tokens") "tokens" else "chars"
        reasoningMetric = normalized
        settings.reasoningMetric = normalized
    }

    private fun voiceModelsDir(): String? =
        currentSession?.locationDir?.ifBlank { null } ?: settings.lastDirectory.ifBlank { null }

    private fun voiceModelName(ref: ModelRef?, extra: List<ModelInfo>): String {
        if (ref == null) return ""
        val found = (extra + models).firstOrNull { it.modelID == ref.id && it.providerID == ref.providerID }
        return found?.name ?: ref.id
    }

    private fun usableVoiceModels(list: List<ModelInfo>): List<ModelInfo> =
        list.filter { it.enabled && it.status != "deprecated" }

    private var voicePricesLoaded = false

    private fun ensureVoicePrices() {
        if (voicePricesLoaded) return
        voicePricesLoaded = true
        viewModelScope.launch {
            val doc = api.fetchVoicePriceDoc() ?: return@launch
            val parsed = pro.opencode.mobile.data.parseVoicePrices(doc)
            if (parsed.isNotEmpty()) voicePrices = parsed
        }
    }

    /** Loads transcription-capable models (GET /api/model?types=transcription) for the settings picker. */
    fun loadTranscriptionModels() {
        if (transcriptionModelsLoading) return
        transcriptionModelsLoading = true
        transcriptionModelsError = null
        ensureVoicePrices()
        viewModelScope.launch {
            try {
                val list = api.listModels(
                    voiceModelsDir(),
                    listOf(pro.opencode.mobile.data.VOICE_MODEL_TYPE_TRANSCRIPTION),
                )
                transcriptionModels = usableVoiceModels(list)
                // Keep a previously picked model selectable even if the server no longer lists it.
                pro.opencode.mobile.data.parseVoiceModelKey(voiceModel)?.let { ref ->
                    if (transcriptionModels.none { it.modelID == ref.id && it.providerID == ref.providerID }) {
                        transcriptionModels = transcriptionModels + ModelInfo(
                            id = ref.id, modelID = ref.id, providerID = ref.providerID,
                            providerName = ref.providerID, name = ref.id, variants = emptyList(),
                            defaultVariant = null, enabled = true, status = "active",
                            contextLimit = 0, inputLimit = 0, outputLimit = 0, costIn = 0.0, costOut = 0.0,
                            inputModalities = listOf("audio"),
                        )
                    }
                }
            } catch (e: Exception) {
                transcriptionModelsError = e.message ?: "Не удалось загрузить модели"
            } finally {
                transcriptionModelsLoading = false
            }
        }
    }

    /** Loads speech (TTS) models (GET /api/model?types=speech) for the settings picker. */
    fun loadSpeechModels() {
        if (speechModelsLoading) return
        speechModelsLoading = true
        speechModelsError = null
        ensureVoicePrices()
        viewModelScope.launch {
            try {
                val list = api.listModels(
                    voiceModelsDir(),
                    listOf(pro.opencode.mobile.data.VOICE_MODEL_TYPE_SPEECH),
                )
                speechModels = usableVoiceModels(list)
                pro.opencode.mobile.data.parseVoiceModelKey(ttsModel)?.let { ref ->
                    if (speechModels.none { it.modelID == ref.id && it.providerID == ref.providerID }) {
                        speechModels = speechModels + ModelInfo(
                            id = ref.id, modelID = ref.id, providerID = ref.providerID,
                            providerName = ref.providerID, name = ref.id, variants = emptyList(),
                            defaultVariant = null, enabled = true, status = "active",
                            contextLimit = 0, inputLimit = 0, outputLimit = 0, costIn = 0.0, costOut = 0.0,
                            inputModalities = emptyList(),
                        )
                    }
                }
            } catch (e: Exception) {
                speechModelsError = e.message ?: "Не удалось загрузить модели"
            } finally {
                speechModelsLoading = false
            }
        }
    }

    /** Saved voice model or the first server-provided one; remembers an automatic pick. */
    private suspend fun resolveServerVoiceModel(selected: ModelRef?, types: List<String>, isTts: Boolean): ModelRef? {
        if (selected != null) return selected
        val list = usableVoiceModels(runCatching { api.listModels(voiceModelsDir(), types) }.getOrDefault(emptyList()))
        val picked = list.firstOrNull() ?: return null
        val key = pro.opencode.mobile.data.voiceModelKey(picked.ref)
        if (isTts) {
            ttsModel = key
            settings.ttsModel = key
            speechModels = list
        } else {
            voiceModel = key
            settings.voiceModel = key
            transcriptionModels = list
        }
        return picked.ref
    }

    private fun supportedKieTtsModels(list: List<KieVoiceModel>): List<KieVoiceModel> =
        list.filter { pro.opencode.mobile.data.isSupportedKieTtsModel(it.model) }

    /** Loads KIE speech-to-text models from the KIE catalog for the API key being configured. */
    fun loadKieTranscriptionModels(apiKey: String) {
        val key = apiKey.trim()
        if (key.isBlank() || kieTranscriptionModelsLoading) return
        kieTranscriptionModelsLoading = true
        kieTranscriptionModelsError = null
        viewModelScope.launch {
            try {
                kieTranscriptionModels = api.listKieModels(key, "Speech to Text")
            } catch (e: Exception) {
                kieTranscriptionModelsError = e.message ?: "Не удалось загрузить модели KIE"
            } finally {
                kieTranscriptionModelsLoading = false
            }
        }
    }

    /** Loads KIE text-to-speech models from the KIE catalog, keeping models with plain-text input. */
    fun loadKieSpeechModels(apiKey: String) {
        val key = apiKey.trim()
        if (key.isBlank() || kieSpeechModelsLoading) return
        kieSpeechModelsLoading = true
        kieSpeechModelsError = null
        viewModelScope.launch {
            try {
                kieSpeechModels = supportedKieTtsModels(api.listKieModels(key, "Text to Speech"))
            } catch (e: Exception) {
                kieSpeechModelsError = e.message ?: "Не удалось загрузить модели KIE"
            } finally {
                kieSpeechModelsLoading = false
            }
        }
    }

    /** Saves the speech-to-text provider choice, models, keys and Google/tinyasr language in one step. */
    fun saveVoiceSettings(
        provider: String,
        deepseekKey: String,
        googleKey: String,
        googleLanguage: String,
        modelKey: String,
        kieKey: String,
        kieModel: String,
        tinyAsrLang: String = tinyAsrLanguage,
    ) {
        val p = pro.opencode.mobile.data.VoiceProviders.normalize(provider)
        voiceProvider = p
        settings.voiceProvider = p
        val tl = pro.opencode.mobile.data.TinyAsrCatalog.normalizeLanguage(tinyAsrLang)
        tinyAsrLanguage = tl
        settings.tinyAsrLanguage = tl
        voiceModel = modelKey.trim()
        settings.voiceModel = voiceModel
        deepseekApiKey = deepseekKey.trim()
        settings.deepseekApiKey = deepseekApiKey
        googleApiKey = googleKey.trim()
        settings.googleApiKey = googleApiKey
        googleSpeechLanguage = googleLanguage.trim().ifBlank { "ru-RU" }
        settings.googleSpeechLanguage = googleSpeechLanguage
        kieApiKey = kieKey.trim()
        settings.kieApiKey = kieApiKey
        kieVoiceModel = kieModel.trim()
        settings.kieVoiceModel = kieVoiceModel
    }

    /** Downloads the VAD, paragraph model and tinyasr language model for [language] on the IO thread. */
    fun downloadTinyAsrModel(language: String) {
        if (tinyAsrDownloading) return
        val lang = pro.opencode.mobile.data.TinyAsrCatalog.language(language)
        tinyAsrDownloading = true
        tinyAsrProgress = 0f
        tinyAsrError = null
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    pro.opencode.mobile.data.TinyAsrStore.download(appContext, lang.code) { p ->
                        viewModelScope.launch { tinyAsrProgress = p }
                    }
                }
                tinyAsrDownloadedModels = tinyAsrDownloadedModels + lang.modelId
                tinyAsrError = null
                notice = "Модель tinyasr «${lang.title}» готова"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message ?: "Не удалось скачать модель tinyasr"
                tinyAsrError = msg
                notice = msg
            } finally {
                tinyAsrDownloading = false
            }
        }
    }

    /** Saves the text-to-speech provider, models, DeepSeek voice and shared provider keys. */
    fun saveTtsSettings(
        provider: String,
        voice: String,
        deepseekKey: String,
        modelKey: String,
        kieKey: String,
        kieModel: String,
    ) {
        val p = pro.opencode.mobile.data.TtsProviders.normalize(provider)
        ttsProvider = p
        settings.ttsProvider = p
        val v = pro.opencode.mobile.data.DeepSeekTtsVoices.normalize(voice)
        ttsVoice = v
        settings.ttsVoice = v
        ttsModel = modelKey.trim()
        settings.ttsModel = ttsModel
        deepseekApiKey = deepseekKey.trim()
        settings.deepseekApiKey = deepseekApiKey
        kieApiKey = kieKey.trim()
        settings.kieApiKey = kieApiKey
        kieTtsModel = kieModel.trim()
        settings.kieTtsModel = kieTtsModel
    }

    fun clearCache() {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                cache.clear()
                LocalMedia.clear()
                cache.approximateBytes()
            }
            overviewPreviews = emptyMap()
            cacheBytes = bytes
            notice = "Кэш очищен"
        }
    }

    // =======================================================================
    // Helpers for UI
    // =======================================================================

    private var modelIndexSource: List<ModelInfo>? = null
    private var modelIndexByKey: Map<String, ModelInfo> = emptyMap()
    private var modelIndexById: Map<String, ModelInfo> = emptyMap()
    private var agentIndexSource: List<AgentInfo>? = null
    private var agentIndexById: Map<String, AgentInfo> = emptyMap()
    private var projectIndexSource: List<ProjectInfo>? = null
    private var projectIndexById: Map<String, ProjectInfo> = emptyMap()

    private fun modelInfoLookup(ref: ModelRef): ModelInfo? {
        val list = models
        if (list !== modelIndexSource) {
            modelIndexSource = list
            val byKey = HashMap<String, ModelInfo>(list.size * 2)
            val byId = HashMap<String, ModelInfo>(list.size * 2)
            for (m in list) {
                byKey["${m.providerID}/${m.modelID}"] = m
                byId.putIfAbsent(m.modelID, m)
            }
            modelIndexByKey = byKey
            modelIndexById = byId
        }
        return modelIndexByKey["${ref.providerID}/${ref.id}"] ?: modelIndexById[ref.id]
    }

    fun modelName(ref: ModelRef?): String {
        if (ref == null) return "Модель не выбрана"
        return modelInfoLookup(ref)?.name ?: ref.id
    }

    fun modelProvider(ref: ModelRef?): String {
        if (ref == null) return ""
        return modelInfoLookup(ref)?.providerName ?: ref.providerID
    }

    fun modelInfo(ref: ModelRef?): ModelInfo? {
        if (ref == null) return null
        return modelInfoLookup(ref)
    }

    fun agentName(id: String?): String {
        if (id == null) return "Агент"
        val list = agents
        if (list !== agentIndexSource) {
            agentIndexSource = list
            agentIndexById = list.associateBy { it.id }
        }
        return agentIndexById[id]?.name ?: id
    }

    fun projectFor(session: SessionInfo): ProjectInfo? {
        val list = projects
        if (list !== projectIndexSource) {
            projectIndexSource = list
            projectIndexById = list.associateBy { it.id }
        }
        return projectIndexById[session.projectID]
    }

    fun projectNameFor(session: SessionInfo): String {
        projectFor(session)?.name?.let { return it }
        return session.locationDir.trimEnd('\\', '/').substringAfterLast('\\').substringAfterLast('/').ifBlank { "Без проекта" }
    }

    // =======================================================================
    // SSE events
    // =======================================================================

    private fun onEvent(e: JSONObject) {
        val type = e.optString("type")
        val data = e.optJSONObject("data") ?: JSONObject()
        // In the background the SSE reader already filters to notification-critical types.
        // Safeguard for a foreground/background race: never run UI sync work for other events.
        if (!appInForeground && !isBackgroundEssential(type)) return
        // Any session.* event may carry the child/parent ids; skip the high-frequency chat stream
        // events (their parent is already known and they arrive dozens of times per second).
        if (type.startsWith("session.") && !isChatOnlySseType(type)) {
            runCatching { recordParentFromData(data) }
        }
        when (type) {
            "server.connected" -> {
                connection = ConnState.ONLINE
                connectionError = null
                if (appInForeground) scheduleResync() else scheduleBackgroundCatchup()
            }
            "session.created", "session.forked" -> {
                val sid = data.optString("sessionID").ifBlank { data.optString("id") }
                val nested = data.optJSONObject("session")
                val parent = data.optString("parentID").ifBlank { nested?.optString("parentID").orEmpty() }
                val childId = sid.ifBlank { nested?.optString("id").orEmpty() }
                if (parent.isNotBlank() && childId.isNotBlank()) subagentSessionIds += childId
                scheduleSessionsRefresh(250)
            }
            "skill.updated" -> {
                val dir = currentSession?.locationDir
                if (!dir.isNullOrBlank()) refreshSkillsFor(dir)
            }
            "command.updated" -> {
                val dir = currentSession?.locationDir
                if (!dir.isNullOrBlank()) refreshCommandsFor(dir)
            }
            "session.renamed" -> {
                val id = data.optString("sessionID")
                val title = data.optString("title")
                if (updateSessionInfo(id) { it.copy(title = title) }) persistSessionsCache()
            }
            "session.deleted" -> {
                val id = data.optString("sessionID")
                val before = sessions.size
                sessions = sessions.filter { it.id != id }
                if (sessions.size != before) persistSessionsCache()
                if (currentSessionId == id) closeChat()
            }
            "session.archived" -> {
                val id = data.optString("sessionID").ifBlank { data.optString("id") }
                if (id.isNotBlank()) {
                    val now = System.currentTimeMillis()
                    updateSessionInfo(id) { it.copy(archived = now) }
                    purgeSessionCacheTree(id)
                }
                scheduleSessionsRefresh(300)
            }
            "session.unarchived", "session.moved" -> scheduleSessionsRefresh(300)
            "session.model.selected" -> {
                val id = data.optString("sessionID")
                val model = ModelRef.parse(data.optJSONObject("model"))
                if (model != null) updateSessionInfo(id) { it.copy(model = model) }
            }
            "session.agent.selected" -> {
                val id = data.optString("sessionID")
                val agent = data.optString("agent")
                updateSessionInfo(id) { it.copy(agent = agent) }
            }
            "session.usage.updated" -> {
                val id = data.optString("sessionID")
                val tokens = TokenUsage.parse(data.optJSONObject("tokens"))
                val cost = data.optDouble("cost", 0.0)
                updateSessionInfo(id) { it.copy(tokens = tokens, cost = cost) }
            }
            "session.status" -> {
                val id = data.optString("sessionID")
                val st = data.optJSONObject("status")?.optString("type") ?: "idle"
                if (st == "idle") {
                    if (id in activeSessions) activeSessions = activeSessions - id
                } else {
                    if (id !in activeSessions) activeSessions = activeSessions + id
                    onExecutionStarted(id)
                }
                pauseSseIfIdleInBackground()
            }
            "session.shell.started" -> {
                val sid = data.optString("sessionID")
                onShellStarted(sid, data.optJSONObject("shell"))
                if (sid == currentSessionId) scheduleChatReconcile(sid, 150)
                if (appInForeground) scheduleSessionsRefresh(300)
            }
            "session.shell.ended" -> {
                val sid = data.optString("sessionID")
                val shellId = data.optJSONObject("shell")?.optString("id").orEmpty()
                onShellEnded(sid, shellId)
                if (sid == currentSessionId) scheduleChatReconcile(sid, 150)
                if (appInForeground) scheduleSessionsRefresh(300)
            }
            "shell.exited", "shell.deleted" -> {
                val shellId = data.optString("id").ifBlank { data.optJSONObject("info")?.optString("id").orEmpty() }
                val sid = removeRunningShellById(shellId)
                if (sid != null && sid == currentSessionId) scheduleChatReconcile(sid, 200)
                if (appInForeground) scheduleSessionsRefresh(300)
            }
            "session.execution.started" -> {
                val id = data.optString("sessionID")
                if (id !in activeSessions) activeSessions = activeSessions + id
                onExecutionStarted(id)
                if (currentSessionId == id) runError = null
                if (appInForeground) scheduleSessionsRefresh(500)
            }
            "session.execution.succeeded" -> {
                val sid = data.optString("sessionID")
                val parent = data.optString("parentID")
                if (parent.isNotBlank()) rememberSessionParent(sid, parent)
                finishExecution(sid)
                onExecutionFinished(sid, failed = false)
            }
            "session.execution.failed" -> {
                val id = data.optString("sessionID")
                val parent = data.optString("parentID")
                if (parent.isNotBlank()) rememberSessionParent(id, parent)
                val msg = data.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: data.optJSONObject("error")?.optString("type") ?: "Выполнение завершилось с ошибкой"
                if (currentSessionId == id) runError = msg
                finishExecution(id)
                onExecutionFinished(id, failed = true, errorText = msg)
            }
            "session.execution.interrupted" -> {
                finishExecution(data.optString("sessionID"))
            }
            "session.idle" -> finishExecution(data.optString("sessionID"))
            "session.step.started" -> {
                val sid = data.optString("sessionID")
                if (sid !in activeSessions) activeSessions = activeSessions + sid
                onExecutionStarted(sid)
                if (sid == currentSessionId) {
                    val msgId = data.optString("assistantMessageID")
                    // A new step starts only after all previous tools finished: close any stale
                    // streaming/running markers left by missed or dropped SSE completion events.
                    finalizeStepsBefore(msgId)
                    ensureAssistant(
                        msgId = msgId,
                        agent = data.optString("agent").takeIf { it.isNotBlank() },
                        model = ModelRef.parse(data.optJSONObject("model")),
                        started = data.optLong("started", System.currentTimeMillis()),
                    )
                }
            }
            "session.step.first-token" -> if (data.optString("sessionID") == currentSessionId) {
                val msgId = data.optString("assistantMessageID")
                val at = e.optLong("created", System.currentTimeMillis())
                updateMessage(msgId) { m -> if (m.firstTokenAt == null) m.copy(firstTokenAt = at) else m }
            }
            "session.step.ended" -> if (data.optString("sessionID") == currentSessionId) {
                flushPendingDeltasNow()
                val msgId = data.optString("assistantMessageID")
                val tokens = data.optJSONObject("tokens")?.let(TokenUsage::parse)
                val cost = if (data.has("cost")) data.optDouble("cost", 0.0) else null
                val finish = data.optString("finish").takeIf { it.isNotBlank() }
                val endedAt = e.optLong("created", System.currentTimeMillis())
                updateMessage(msgId) { m ->
                    val completed = m.completedAt ?: endedAt
                    m.copy(
                        tokens = tokens ?: m.tokens,
                        cost = cost ?: m.cost,
                        finish = finish ?: m.finish,
                        completedAt = completed,
                        durationMs = if (m.created > 0) (completed - m.created).coerceAtLeast(0) else m.durationMs,
                        content = m.content.map { p ->
                            when (p) {
                                is ContentPart.Text -> if (p.streaming) p.copy(streaming = false) else p
                                is ContentPart.Reasoning -> if (p.streaming) p.copy(streaming = false) else p
                                else -> p
                            }
                        },
                    )
                }
            }
            "session.text.started" -> if (data.optString("sessionID") == currentSessionId) {
                startPart(data.optString("assistantMessageID"), "text", data.optInt("ordinal", 0))
            }
            "session.text.delta" -> if (data.optString("sessionID") == currentSessionId) {
                queuePartDelta(data.optString("assistantMessageID"), "text", data.optInt("ordinal", 0), data.optString("delta"))
            }
            "session.text.ended" -> if (data.optString("sessionID") == currentSessionId) {
                endPart(data.optString("assistantMessageID"), "text", data.optInt("ordinal", 0), data.optString("text"))
            }
            "session.reasoning.started" -> if (data.optString("sessionID") == currentSessionId) {
                startPart(data.optString("assistantMessageID"), "reasoning", data.optInt("ordinal", 0))
            }
            "session.reasoning.delta" -> if (data.optString("sessionID") == currentSessionId) {
                queuePartDelta(data.optString("assistantMessageID"), "reasoning", data.optInt("ordinal", 0), data.optString("delta"))
            }
            "session.reasoning.ended" -> if (data.optString("sessionID") == currentSessionId) {
                endPart(data.optString("assistantMessageID"), "reasoning", data.optInt("ordinal", 0), data.optString("text"))
            }
            "session.tool.input.started" -> if (data.optString("sessionID") == currentSessionId) {
                startTool(data.optString("assistantMessageID"), data.optString("id"), data.optString("name"))
            }
            "session.tool.input.delta" -> if (data.optString("sessionID") == currentSessionId) {
                queueToolInputDelta(data.optString("assistantMessageID"), data.optString("id"), data.optString("delta"))
            }
            "session.tool.input.ended" -> if (data.optString("sessionID") == currentSessionId) {
                endToolInput(data.optString("assistantMessageID"), data.optString("id"), data.optString("text"))
            }
            "session.tool.called" -> if (data.optString("sessionID") == currentSessionId) {
                toolCalled(
                    data.optString("assistantMessageID"), data.optString("id"),
                    data.optJSONObject("input"), data.optBoolean("executed", false),
                )
            }
            "session.tool.progress" -> if (data.optString("sessionID") == currentSessionId) {
                val msgId = data.optString("assistantMessageID")
                val callId = data.optString("id")
                val metadata = data.optJSONObject("metadata")
                queueToolMetadata(msgId, callId, metadata)
                val shellId = metadata?.optString("shellID")?.takeIf { it.isNotBlank() && it != "null" }
                if (shellId != null) {
                    val sid = currentSessionId ?: ""
                    val dir = resolveSessionDir(sid)
                    ensureShellOutputPolling(msgId, callId, shellId, dir)
                    val toolNow = currentTool(msgId, callId)
                    val entry = RunningShell(
                        sessionId = sid,
                        shellId = shellId,
                        command = toolNow?.input?.optString("command").orEmpty().ifBlank { toolNow?.inputText.orEmpty() },
                        started = toolNow?.ran ?: toolNow?.created?.takeIf { it > 0 } ?: System.currentTimeMillis(),
                        cwd = dir,
                    )
                    upsertRunningShell(entry)
                    ensureBackgroundShellTracking(entry)
                }
            }
            "session.tool.success" -> if (data.optString("sessionID") == currentSessionId) {
                val sid = data.optString("sessionID")
                val msgId = data.optString("assistantMessageID")
                val callId = data.optString("id")
                val metadata = data.optJSONObject("metadata")
                val content = data.optJSONArray("content")
                viewModelScope.launch {
                    val prepared = withContext(Dispatchers.IO) {
                        toolContentText(content) to FileDiff.listFromMetadata(metadata)
                    }
                    if (currentSessionId != sid) return@launch
                    toolFinished(
                        msgId, callId, "completed",
                        output = prepared.first,
                        error = null, metadata = metadata, files = prepared.second,
                    )
                }
            }
            "session.tool.failed" -> if (data.optString("sessionID") == currentSessionId) {
                val sid = data.optString("sessionID")
                val msgId = data.optString("assistantMessageID")
                val callId = data.optString("id")
                val metadata = data.optJSONObject("metadata")
                val content = data.optJSONArray("content")
                val err = data.optJSONObject("error")
                val errorMsg = err?.optString("message") ?: err?.optString("type") ?: "Ошибка инструмента"
                viewModelScope.launch {
                    val prepared = withContext(Dispatchers.IO) {
                        toolContentText(content) to FileDiff.listFromMetadata(metadata)
                    }
                    if (currentSessionId != sid) return@launch
                    toolFinished(
                        msgId, callId, "error",
                        output = prepared.first,
                        error = errorMsg, metadata = metadata, files = prepared.second,
                    )
                }
            }
            "session.retry.scheduled" -> if (data.optString("sessionID") == currentSessionId) {
                val msg = data.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                if (msg != null) runError = "Повтор после ошибки: $msg"
            }
            "session.compaction.started" -> if (data.optString("sessionID") == currentSessionId) {
                scheduleChatReconcile(data.optString("sessionID"), 100)
            }
            "session.compaction.ended", "session.compaction.failed" -> {
                val sid = data.optString("sessionID")
                if (sid == currentSessionId) scheduleChatReconcile(sid, 200)
                scheduleSessionsRefresh(400)
            }
            "session.inbox.delivered", "session.inbox.cancelled", "session.message.content.updated" -> {
                val sid = data.optString("sessionID")
                if (sid == currentSessionId) {
                    scheduleChatReconcile(sid, 150)
                    viewModelScope.launch { refreshFormsAndInbox(sid) }
                }
            }
            "session.inbox.enqueued" -> {
                val sid = data.optString("sessionID")
                if (sid == currentSessionId) {
                    scheduleChatReconcile(sid, 150)
                    viewModelScope.launch { refreshFormsAndInbox(sid) }
                }
                scheduleSessionsRefresh(500)
            }
            "permission.asked" -> {
                val req = PermissionRequestInfo.parse(data)
                if (req.sessionID == currentSessionId && permissions.none { it.id == req.id }) {
                    permissions = permissions + req
                }
                val title = sessions.firstOrNull { it.id == req.sessionID }?.displayTitle ?: "Сессия"
                notifyBackground("Запрос разрешения", "$title: ${req.action}", "perm_${req.id}", req.sessionID)
            }
            "permission.replied" -> {
                val rid = data.optString("requestID")
                permissions = permissions.filter { it.id != rid }
            }
            "form.created" -> {
                val form = data.optJSONObject("form")?.let(::parseFormInfo)
                if (form != null) {
                    if (autoReplyFormIfEnabled(form)) return
                    if (form.sessionID == currentSessionId && forms.none { it.id == form.id }) forms = forms + form
                    val title = sessions.firstOrNull { it.id == form.sessionID }?.displayTitle ?: "Сессия"
                    notifyBackground("Вопрос агента", "$title: ${form.title}", "form_${form.id}", form.sessionID)
                }
            }
            "form.replied", "form.cancelled" -> {
                val fid = data.optString("id")
                forms = forms.filter { it.id != fid }
            }
            "mcp.status.changed" -> if (mcpSessionId.isNotBlank() && mcpSessionId == currentSessionId) {
                mcpPollJob?.cancel()
                mcpPollJob = viewModelScope.launch {
                    delay(250)
                    val dir = mcpDir
                    val list = runCatching { withContext(Dispatchers.IO) { api.listMcp(dir.ifBlank { null }) } }.getOrNull()
                    if (list != null && mcpDir == dir && mcpSessionId.isNotBlank()) {
                        mcpServers = list
                        val json = list.mcpToJson()
                        withContext(Dispatchers.IO) { cache.put("mcp:${dir.ifBlank { "default" }}", json) }
                    }
                }
            }
            else -> if (type.startsWith("session.")) scheduleSessionsRefresh(900)
        }
    }

    private fun isBackgroundEssential(type: String): Boolean = when (type) {
        "server.connected",
        "session.execution.started", "session.execution.succeeded", "session.execution.failed",
        "session.execution.interrupted", "session.idle", "session.status",
        "session.shell.started", "session.shell.ended", "shell.exited", "shell.deleted",
        "permission.asked", "permission.requested", "permission.replied",
        "form.created", "form.replied", "form.cancelled",
        -> true
        else -> false
    }

    /** Events that only the currently open chat consumes; other sessions' copies are dropped in the IO reader. */
    private fun isChatOnlySseType(type: String): Boolean = when (type) {
        "session.step.first-token", "session.step.ended",
        "session.text.started", "session.text.delta", "session.text.ended",
        "session.reasoning.started", "session.reasoning.delta", "session.reasoning.ended",
        "session.tool.input.started", "session.tool.input.delta", "session.tool.input.ended",
        "session.tool.called", "session.tool.progress", "session.tool.success", "session.tool.failed",
        "session.retry.scheduled", "session.compaction.started",
        "session.inbox.delivered", "session.inbox.cancelled", "session.message.content.updated",
        -> true
        else -> false
    }

    private fun finishExecution(id: String) {
        if (id.isBlank()) return
        flushPendingDeltasNow()
        if (id in activeSessions) activeSessions = activeSessions - id
        if (currentSessionId == id) stopAllShellOutputPolling()
        if (currentSessionId == id) {
            // Clean streaming markers even in background: a later foreground resync must not
            // keep reusing a stale streaming=true message.
            messages = finalizeStreamingMessages(messages)
            // Streamed messages are now finalized: drop their stream indices/buffers.
            val liveStreamIds = HashSet<String>()
            for (m in messages) {
                if (hasPendingStreaming(m)) liveStreamIds.add(m.id)
            }
            streamingMsgIds.retainAll(liveStreamIds)
            streamIndex.keys.removeAll { it.substringBefore('|') !in liveStreamIds }
            streamBuffers.keys.removeAll { it.substringBefore('|') !in liveStreamIds }
            scheduleChatReconcile(id, 300)
        }
        if (!appInForeground) {
            // Keep battery cost to a single coalesced catch-up (or none) when hidden.
            scheduleBackgroundCatchup()
            pauseSseIfIdleInBackground()
            return
        }
        if (appInForeground) scheduleSessionsRefresh(500)
    }

    private val chatReconcileJobs = HashMap<String, Job>()

    private fun scheduleChatReconcile(id: String, delayMs: Long) {
        if (!appInForeground || id.isBlank()) return
        chatReconcileJobs.remove(id)?.cancel()
        val holder = arrayOfNulls<Job>(1)
        val job = viewModelScope.launch {
            try {
                delay(delayMs)
                if (currentSessionId != id || !appInForeground) return@launch
                runCatching {
                    refreshMessagesInternal(id)
                    loadUsageInternal(id)
                }
            } finally {
                if (chatReconcileJobs[id] === holder[0]) chatReconcileJobs.remove(id)
            }
        }
        holder[0] = job
        chatReconcileJobs[id] = job
    }

    private fun cancelChatReconciles() {
        chatReconcileJobs.values.forEach { it.cancel() }
        chatReconcileJobs.clear()
    }

    // ---- message mutation helpers (main thread) ---------------------------

    private fun updateMessage(id: String, transform: (UiMessage) -> UiMessage) {
        val idx = messageIndex(id)
        if (idx < 0) return
        val copy = messages.toMutableList()
        copy[idx] = transform(copy[idx])
        messages = copy
    }

    private fun ensureAssistant(msgId: String, agent: String?, model: ModelRef?, started: Long) {
        if (msgId.isBlank()) return
        streamingMsgIds.add(msgId)
        if (messageIndex(msgId) >= 0) {
            updateMessage(msgId) { it.copy(streaming = true) }
            return
        }
        messages = messages + UiMessage(
            id = msgId, type = "assistant", created = started,
            agent = agent, model = model, content = emptyList(), streaming = true,
        )
    }

    private fun startPart(msgId: String, kind: String, ordinal: Int) {
        ensureAssistant(msgId, currentSession?.agent, currentSession?.model, System.currentTimeMillis())
        val key = "$msgId|$kind|$ordinal"
        if (streamIndex.containsKey(key)) return
        val idx = messageIndex(msgId)
        if (idx < 0) return
        val m = messages[idx]
        val part: ContentPart = if (kind == "text") ContentPart.Text("", streaming = true) else ContentPart.Reasoning("", streaming = true)
        val newContent = m.content + part
        streamIndex[key] = newContent.lastIndex
        streamBuffers.remove(key)
        val copy = messages.toMutableList()
        copy[idx] = m.copy(content = newContent, streaming = true)
        messages = copy
    }

    /** Buffers a text/reasoning delta; the UI is updated at most ~30 times per second. */
    private fun queuePartDelta(msgId: String, kind: String, ordinal: Int, delta: String) {
        if (delta.isEmpty() || msgId.isBlank()) return
        enqueueDelta("p|$msgId|$kind|$ordinal", delta)
    }

    private fun queueToolInputDelta(msgId: String, callId: String, delta: String) {
        if (delta.isEmpty() || msgId.isBlank() || callId.isBlank()) return
        enqueueDelta("t|$msgId|$callId", delta)
    }

    private fun enqueueDelta(key: String, delta: String) {
        pendingDeltaBuffers.getOrPut(key) { StringBuilder() }.append(delta)
        scheduleDeltaFlush()
    }

    /** Coalesces `session.tool.progress` metadata for the next flush (latest wins per tool call). */
    private fun queueToolMetadata(msgId: String, callId: String, metadata: JSONObject?) {
        if (msgId.isBlank() || callId.isBlank() || metadata == null) return
        val patch = pendingToolPatches.getOrPut(ToolPatchKey(msgId, callId)) { PendingToolPatch() }
        patch.hasMetadata = true
        patch.metadata = metadata
        scheduleDeltaFlush()
    }

    /** Coalesces a running shell tool's output tail for the next flush. */
    private fun queueToolOutput(msgId: String, callId: String, output: String) {
        if (msgId.isBlank() || callId.isBlank()) return
        val patch = pendingToolPatches.getOrPut(ToolPatchKey(msgId, callId)) { PendingToolPatch() }
        patch.hasOutput = true
        patch.output = output
        scheduleDeltaFlush()
    }

    private fun scheduleDeltaFlush() {
        if (deltaFlushJob?.isActive != true) {
            deltaFlushJob = viewModelScope.launch {
                delay(50L)
                deltaFlushJob = null
                flushPendingDeltas()
            }
        }
    }

    private fun flushPendingDeltasNow() {
        deltaFlushJob?.cancel()
        deltaFlushJob = null
        flushPendingDeltas()
    }

    private fun clearPendingDeltas() {
        deltaFlushJob?.cancel()
        deltaFlushJob = null
        pendingDeltaBuffers.clear()
        pendingToolPatches.clear()
        streamBuffers.clear()
        streamingMsgIds.clear()
    }

    private fun messageIndex(id: String): Int {
        val list = messages
        if (messageIndexList !== list) {
            messageIndexById.clear()
            for (i in list.indices) messageIndexById[list[i].id] = i
            messageIndexList = list
        }
        return messageIndexById[id] ?: -1
    }

    /** Applies all buffered deltas and tool patches with at most one `messages` state update per group. */
    private fun flushPendingDeltas() {
        if (pendingDeltaBuffers.isEmpty() && pendingToolPatches.isEmpty()) return
        val batch = ArrayList<Pair<String, StringBuilder>>(pendingDeltaBuffers.size)
        for ((k, sb) in pendingDeltaBuffers) batch.add(k to sb)
        pendingDeltaBuffers.clear()

        // Text / reasoning deltas, grouped per assistant message.
        val byMsg = LinkedHashMap<String, MutableList<Pair<String, StringBuilder>>>()
        for ((key, deltaSb) in batch) {
            if (!key.startsWith("p|")) continue
            val parts = key.split("|", limit = 4)
            if (parts.size < 4) continue
            val msgId = parts[1]
            val kind = parts[2]
            val ordinal = parts[3].toIntOrNull() ?: continue
            val streamKey = "$msgId|$kind|$ordinal"
            if (!streamIndex.containsKey(streamKey)) startPart(msgId, kind, ordinal)
            if (!streamIndex.containsKey(streamKey)) continue
            byMsg.getOrPut(msgId) { ArrayList() }.add(streamKey to deltaSb)
        }
        if (byMsg.isNotEmpty()) {
            val base = messages
            val idxById = HashMap<String, Int>(base.size)
            for (i in base.indices) idxById[base[i].id] = i
            val copy = base.toMutableList()
            var changed = false
            for ((msgId, additions) in byMsg) {
                val idx = idxById[msgId] ?: continue
                val m = copy[idx]
                var newContent: MutableList<ContentPart>? = null
                for ((streamKey, deltaSb) in additions) {
                    val partIdx = streamIndex[streamKey] ?: continue
                    if (partIdx !in m.content.indices) continue
                    val content = newContent ?: m.content.toMutableList().also { newContent = it }
                    val p = content[partIdx]
                    val oldText = when (p) {
                        is ContentPart.Text -> p.text
                        is ContentPart.Reasoning -> p.text
                        else -> continue
                    }
                    val buf = streamBuffers[streamKey]
                    if (buf == null || buf.length != oldText.length) {
                        val fresh = StringBuilder(oldText.length + deltaSb.length).append(oldText).append(deltaSb)
                        streamBuffers[streamKey] = fresh
                        val newText = fresh.toString()
                        content[partIdx] = when (p) {
                            is ContentPart.Text -> p.copy(text = newText, streaming = true)
                            is ContentPart.Reasoning -> p.copy(text = newText, streaming = true)
                            else -> p
                        }
                    } else {
                        buf.append(deltaSb)
                        val newText = buf.toString()
                        content[partIdx] = when (p) {
                            is ContentPart.Text -> p.copy(text = newText, streaming = true)
                            is ContentPart.Reasoning -> p.copy(text = newText, streaming = true)
                            else -> p
                        }
                    }
                    changed = true
                }
                val nc = newContent
                if (nc != null) copy[idx] = m.copy(content = nc, streaming = true)
            }
            if (changed) messages = copy
        }

        // Tool input streaming deltas.
        for ((key, deltaSb) in batch) {
            if (!key.startsWith("t|")) continue
            val parts = key.split("|", limit = 3)
            if (parts.size == 3) appendToolInput(parts[1], parts[2], deltaSb.toString())
        }

        // Coalesced tool metadata (progress events) and shell output tails, one copy per flush.
        if (pendingToolPatches.isNotEmpty()) {
            val patches = ArrayList<Pair<ToolPatchKey, PendingToolPatch>>(pendingToolPatches.size)
            for ((k, p) in pendingToolPatches) patches.add(k to p)
            pendingToolPatches.clear()
            val base = messages
            val idxById = HashMap<String, Int>(base.size)
            for (i in base.indices) idxById[base[i].id] = i
            val copy = base.toMutableList()
            var changed = false
            for ((key, patch) in patches) {
                val idx = idxById[key.msgId] ?: continue
                val m = copy[idx]
                val tIdx = findTool(m, key.callId)
                if (tIdx < 0) continue
                val t = m.content[tIdx] as ContentPart.Tool
                var nt = t
                if (patch.hasMetadata && patch.metadata != null) nt = nt.copy(metadata = patch.metadata)
                if (patch.hasOutput && (nt.status == "running" || nt.status == "streaming")) {
                    nt = nt.copy(output = patch.output)
                }
                if (nt == t) continue
                val newContent = m.content.toMutableList()
                newContent[tIdx] = nt
                copy[idx] = m.copy(content = newContent)
                changed = true
            }
            if (changed) messages = copy
        }
    }

    private fun endPart(msgId: String, kind: String, ordinal: Int, finalText: String) {
        flushPendingDeltasNow()
        val key = "$msgId|$kind|$ordinal"
        if (!streamIndex.containsKey(key)) startPart(msgId, kind, ordinal)
        val idx = messageIndex(msgId)
        if (idx < 0) return
        val m = messages[idx]
        val partIdx = streamIndex[key] ?: return
        if (partIdx !in m.content.indices) return
        val newContent = m.content.toMutableList()
        when (val p = newContent[partIdx]) {
            is ContentPart.Text -> newContent[partIdx] = p.copy(text = finalText.ifEmpty { p.text }, streaming = false)
            is ContentPart.Reasoning -> newContent[partIdx] = p.copy(text = finalText.ifEmpty { p.text }, streaming = false)
            else -> return
        }
        // The final text is authoritative; drop any buffered delta builder for this part.
        streamBuffers.remove(key)
        val copy = messages.toMutableList()
        copy[idx] = m.copy(content = newContent)
        messages = copy
    }

    private fun findTool(m: UiMessage, callId: String): Int =
        m.content.indexOfFirst { it is ContentPart.Tool && it.callId == callId }

    private fun startTool(msgId: String, callId: String, name: String) {
        if (callId.isBlank()) return
        ensureAssistant(msgId, currentSession?.agent, currentSession?.model, System.currentTimeMillis())
        val idx = messageIndex(msgId)
        if (idx < 0) return
        val m = messages[idx]
        if (findTool(m, callId) >= 0) return
        val newContent = m.content + ContentPart.Tool(
            callId = callId, name = name.ifBlank { "tool" }, status = "streaming",
            created = System.currentTimeMillis(),
        )
        val copy = messages.toMutableList()
        copy[idx] = m.copy(content = newContent, streaming = true)
        messages = copy
    }

    private fun appendToolInput(msgId: String, callId: String, delta: String) {
        if (delta.isEmpty()) return
        var idx = messageIndex(msgId)
        if (idx < 0) return
        var m = messages[idx]
        var tIdx = findTool(m, callId)
        if (tIdx < 0) {
            startTool(msgId, callId, "tool")
            idx = messageIndex(msgId)
            if (idx < 0) return
            m = messages[idx]
            tIdx = findTool(m, callId)
            if (tIdx < 0) return
        }
        val newContent = m.content.toMutableList()
        val t = newContent[tIdx] as ContentPart.Tool
        newContent[tIdx] = t.copy(inputText = t.inputText + delta)
        val copy = messages.toMutableList()
        copy[idx] = m.copy(content = newContent)
        messages = copy
    }

    private fun endToolInput(msgId: String, callId: String, text: String) {
        flushPendingDeltasNow()
        val idx = messageIndex(msgId)
        if (idx < 0) return
        val m = messages[idx]
        val tIdx = findTool(m, callId)
        if (tIdx < 0) {
            startTool(msgId, callId, "tool")
            endToolInput(msgId, callId, text)
            return
        }
        val parsed = runCatching { JSONObject(text) }.getOrNull()
        val newContent = m.content.toMutableList()
        val t = newContent[tIdx] as ContentPart.Tool
        newContent[tIdx] = t.copy(inputText = text, input = parsed ?: t.input)
        val copy = messages.toMutableList()
        copy[idx] = m.copy(content = newContent)
        messages = copy
    }

    private fun toolCalled(msgId: String, callId: String, input: JSONObject?, executed: Boolean) {
        if (callId.isBlank()) return
        ensureAssistant(msgId, currentSession?.agent, currentSession?.model, System.currentTimeMillis())
        val idx = messageIndex(msgId)
        if (idx < 0) return
        val m = messages[idx]
        val tIdx = findTool(m, callId)
        val newContent = m.content.toMutableList()
        if (tIdx < 0) {
            newContent.add(ContentPart.Tool(callId = callId, name = "tool", status = "running", input = input, inputText = input?.toString() ?: "", created = System.currentTimeMillis()))
        } else {
            val t = newContent[tIdx] as ContentPart.Tool
            newContent[tIdx] = t.copy(
                status = "running",
                input = input ?: t.input,
                inputText = input?.toString() ?: t.inputText,
                ran = System.currentTimeMillis(),
            )
        }
        val copy = messages.toMutableList()
        copy[idx] = m.copy(content = newContent, streaming = true)
        messages = copy
    }

    private fun updateTool(msgId: String, callId: String, transform: (ContentPart.Tool) -> ContentPart.Tool) {
        val idx = messageIndex(msgId)
        if (idx < 0) return
        val m = messages[idx]
        val tIdx = findTool(m, callId)
        if (tIdx < 0) return
        val newContent = m.content.toMutableList()
        newContent[tIdx] = transform(newContent[tIdx] as ContentPart.Tool)
        val copy = messages.toMutableList()
        copy[idx] = m.copy(content = newContent)
        messages = copy
    }

    private fun currentTool(msgId: String, callId: String): ContentPart.Tool? {
        val idx = messageIndex(msgId)
        if (idx < 0) return null
        val m = messages[idx]
        val tIdx = findTool(m, callId)
        return if (tIdx >= 0) m.content[tIdx] as? ContentPart.Tool else null
    }

    private fun isShellToolName(name: String): Boolean = name.equals("shell", ignoreCase = true) || name.equals("bash", ignoreCase = true)

    private fun shellIdOf(tool: ContentPart.Tool): String? {
        if (!isShellToolName(tool.name)) return null
        tool.metadata?.optString("shellID")?.takeIf { it.isNotBlank() && it != "null" }?.let { return it }
        return shellIdInText.find(tool.output)?.groupValues?.getOrNull(1)
    }

    /** Stop polling live shell output for every tracked tool (session switch/close/finish). */
    private fun stopAllShellOutputPolling() {
        shellOutputJobs.values.forEach { it.cancel() }
        shellOutputJobs.clear()
        shellOutputIds.clear()
    }

    private fun stopShellOutputPolling(callId: String) {
        shellOutputJobs.remove(callId)?.cancel()
        shellOutputIds.remove(callId)
    }

    /** Poll `/api/shell/{id}/output` for a running shell tool and stream its output into the card. */
    private fun ensureShellOutputPolling(msgId: String, callId: String, shellId: String, dir: String = "") {
        if (callId.isBlank() || shellId.isBlank() || !appInForeground) return
        if (shellOutputIds[callId] == shellId && shellOutputJobs[callId]?.isActive == true) return
        shellOutputJobs.remove(callId)?.cancel()
        shellOutputIds[callId] = shellId
        val queryDir = dir.ifBlank { resolveSessionDir(currentSessionId ?: "") }.ifBlank { null }
        shellOutputJobs[callId] = viewModelScope.launch {
            var failures = 0
            var byteCursor = 0L
            val outBuf = StringBuilder()
            while (isActive) {
                if (!appInForeground) {
                    delay(800)
                    continue
                }
                val tool = currentTool(msgId, callId)
                if (tool == null || (tool.status != "running" && tool.status != "streaming")) break
                val page = runCatching {
                    withContext(Dispatchers.IO) {
                        api.getShellOutput(shellId, cursor = byteCursor, limit = SHELL_POLL_LIMIT, dir = queryDir)
                    }
                }.getOrNull()
                if (page == null) {
                    failures++
                    if (failures >= 5) break
                    delay(700)
                    continue
                }
                failures = 0
                if (page.size < byteCursor) {
                    byteCursor = 0L
                    outBuf.setLength(0)
                    continue
                }
                if (page.cursor > byteCursor) byteCursor = page.cursor
                if (page.output.isNotEmpty()) {
                    outBuf.append(page.output)
                    if (outBuf.length > SHELL_TAIL_MAX) outBuf.delete(0, outBuf.length - SHELL_TAIL_MAX)
                    if (appInForeground) {
                        val tail = outBuf.toString()
                        if (shellOutputsMap[shellId] != tail) shellOutputsMap = shellOutputsMap + (shellId to tail)
                        // Avoid recomposing the whole chat when the output has not changed.
                        if (tail != tool.output) queueToolOutput(msgId, callId, tail)
                    }
                }
                delay(650)
            }
            if (shellOutputIds[callId] == shellId) {
                shellOutputJobs.remove(callId)
                shellOutputIds.remove(callId)
            }
        }
    }

    /** On opening/refreshing a chat, resume pollers for shell tools that are still running. */
    private fun resumeShellOutputPolling() {
        val dir = currentSession?.locationDir.orEmpty()
        val running = HashMap<String, Pair<String, String>>() // callId -> msgId to shellId
        messages.forEach { m ->
            if (m.type != "assistant") return@forEach
            m.content.forEach { p ->
                if (p is ContentPart.Tool && (p.status == "running" || p.status == "streaming")) {
                    shellIdOf(p)?.let { running[p.callId] = m.id to it }
                }
            }
        }
        val activeIds = running.keys
        shellOutputJobs.keys.filter { it !in activeIds }.forEach { stopShellOutputPolling(it) }
        if (!appInForeground) return
        running.forEach { (callId, pair) -> ensureShellOutputPolling(pair.first, callId, pair.second, dir) }
    }

    private fun toolFinished(
        msgId: String, callId: String, status: String,
        output: String, error: String?, metadata: JSONObject?, files: List<FileDiff>,
    ) {
        flushPendingDeltasNow()
        stopShellOutputPolling(callId)
        val idx = messageIndex(msgId)
        if (idx < 0) return
        val m = messages[idx]
        val tIdx = findTool(m, callId)
        val newContent = m.content.toMutableList()
        if (tIdx < 0) {
            newContent.add(
                ContentPart.Tool(
                    callId = callId, name = "tool", status = status, output = output, error = error,
                    metadata = metadata, files = files, created = System.currentTimeMillis(), completed = System.currentTimeMillis(),
                )
            )
        } else {
            val t = newContent[tIdx] as ContentPart.Tool
            newContent[tIdx] = t.copy(
                status = status,
                output = output.ifEmpty { t.output },
                error = error,
                metadata = metadata ?: t.metadata,
                files = if (files.isNotEmpty()) files else t.files,
                completed = System.currentTimeMillis(),
            )
        }
        val copy = messages.toMutableList()
        copy[idx] = m.copy(content = newContent)
        messages = copy
        val toolAfter = newContent.getOrNull(if (tIdx < 0) newContent.lastIndex else tIdx) as? ContentPart.Tool
        if (toolAfter != null && isShellToolName(toolAfter.name)) {
            val sid = currentSessionId
            val shellId = metadata?.optString("shellID")?.takeIf { it.isNotBlank() && it != "null" }
                ?: shellIdInText.find(output)?.groupValues?.getOrNull(1)
                ?: shellIdOf(toolAfter)
            val background = shellId != null && (
                output.contains("moved to the background", ignoreCase = true) ||
                    output.contains("You will be notified automatically", ignoreCase = true)
                )
            if (sid != null && shellId != null && background) {
                val dir = currentSession?.locationDir.orEmpty().ifBlank { resolveSessionDir(sid) }
                val entry = RunningShell(
                    sessionId = sid,
                    shellId = shellId,
                    command = toolAfter.input?.optString("command").orEmpty().ifBlank { toolAfter.inputText },
                    started = toolAfter.ran ?: toolAfter.created.takeIf { it > 0 } ?: System.currentTimeMillis(),
                    cwd = dir,
                )
                upsertRunningShell(entry)
                ensureBackgroundShellTracking(entry)
            } else if (sid != null && shellId != null) {
                removeRunningShell(sid, shellId)
            }
        }
    }
}

enum class ConnState { DISCONNECTED, CONNECTING, ONLINE, OFFLINE }

data class UiAttachment(val name: String, val mime: String, val base64: String)
