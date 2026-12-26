package pro.opencode.mobile

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import pro.opencode.mobile.ui.BrowserScreen
import pro.opencode.mobile.ui.BackgroundTerminalsBar
import pro.opencode.mobile.ui.ExplorerScreen
import pro.opencode.mobile.ui.TerminalScreen
import pro.opencode.mobile.ui.ChatScreen
import pro.opencode.mobile.ui.edgeSwipeBack
import pro.opencode.mobile.ui.LocalIsDark
import pro.opencode.mobile.ui.NewChatSheet
import pro.opencode.mobile.ui.OnboardingScreen
import pro.opencode.mobile.ui.OpenCodeTheme
import pro.opencode.mobile.ui.OverviewScreen
import pro.opencode.mobile.ui.ProjectsScreen
import pro.opencode.mobile.ui.SessionsScreen
import pro.opencode.mobile.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel get() = (application as App).viewModel

    override fun onStart() {
        super.onStart()
        pro.opencode.mobile.util.BackgroundService.stop(this)
        vm.setAppForeground(true)
    }

    override fun onPause() {
        super.onPause()
        if (vm.configured && vm.backgroundWorkMinutes != 0) {
            pro.opencode.mobile.util.BackgroundService.start(this, vm.backgroundWorkMinutes)
        }
    }

    override fun onStop() {
        vm.setAppForeground(false)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openSessionFromNotification(intent)
    }

    private fun openSessionFromNotification(intent: Intent?) {
        val sid = intent?.getStringExtra(pro.opencode.mobile.util.Notifier.EXTRA_SESSION_ID)
            ?.takeIf { it.isNotBlank() } ?: return
        intent.removeExtra(pro.opencode.mobile.util.Notifier.EXTRA_SESSION_ID)
        vm.openSession(sid)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Phones stay portrait; tablets/foldables may rotate freely (no letterboxing).
        val smallestWidthDp = resources.configuration.smallestScreenWidthDp
        if (smallestWidthDp < 600) {
            requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        openSessionFromNotification(intent)
        enableEdgeToEdge()
        if (android.os.Build.VERSION.SDK_INT >= 33 && vm.notificationsEnabled &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7301)
        }
        setContent {
            OpenCodeTheme(vm.themeMode, vm.accentKey, vm.customAccent) {
                val dark = LocalIsDark.current
                val view = LocalView.current
                SideEffect {
                    val window = (view.context as? Activity)?.window ?: return@SideEffect
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !dark
                    controller.isAppearanceLightNavigationBars = !dark
                }
                AppRoot(vm)
            }
        }
    }
}

@Composable
fun AppRoot(vm: AppViewModel) {
    val snackbarHostState = remember { SnackbarHostState() }
    val textMeasureExecutor = remember {
        java.util.concurrent.Executors.newSingleThreadExecutor { r ->
            Thread(r, "ocv2-text-prefetch").apply { isDaemon = true }
        }
    }
    DisposableEffect(Unit) {
        onDispose { textMeasureExecutor.shutdownNow() }
    }
    LaunchedEffect(vm.notice) {
        val n = vm.notice
        if (n != null) {
            snackbarHostState.showSnackbar(n)
            vm.dismissNotice()
        }
    }
    CompositionLocalProvider(
        androidx.compose.foundation.text.LocalBackgroundTextMeasurementExecutor provides textMeasureExecutor,
    ) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val width = maxWidth
        val activeTerminal = vm.activeTerminal
        when {
            !vm.configured -> OnboardingScreen(vm)
            vm.browserUrl != null -> Box(modifier = Modifier.fillMaxSize().edgeSwipeBack { vm.closeBrowser() }) {
                BrowserScreen(vm = vm, initialUrl = vm.browserUrl ?: "", onClose = { vm.closeBrowser() })
            }
            activeTerminal != null -> Box(modifier = Modifier.fillMaxSize().edgeSwipeBack { vm.minimizeTerminal() }) {
                TerminalScreen(
                    vm = vm,
                    session = activeTerminal,
                    onMinimize = { vm.minimizeTerminal() },
                    onStop = { vm.stopTerminal(activeTerminal) },
                )
            }
            vm.explorerDir != null -> Box(modifier = Modifier.fillMaxSize().edgeSwipeBack { vm.closeExplorer() }) {
                ExplorerScreen(vm = vm, rootDir = vm.explorerDir ?: "", onClose = { vm.closeExplorer() })
            }
            vm.overviewOpen -> Box(modifier = Modifier.fillMaxSize().edgeSwipeBack { vm.closeOverview() }) {
                OverviewScreen(vm = vm, onClose = { vm.closeOverview() })
            }
            // Tablet / foldable: navigation rail at >= 600dp, list + chat side by side at >= 720dp.
            width >= 720.dp -> WideRoot(vm, twoPane = true)
            width >= 600.dp -> WideRoot(vm, twoPane = false)
            vm.currentSessionId != null -> Box(modifier = Modifier.fillMaxSize().edgeSwipeBack { vm.closeChat() }) {
                ChatScreen(vm)
            }
            else -> MainTabs(vm)
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 84.dp, start = 12.dp, end = 12.dp),
        )
    }
    }
}

private data class TabItem(val key: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val Tabs = listOf(
    TabItem("chats", "Чаты", Icons.Rounded.ChatBubbleOutline, Icons.Rounded.ChatBubble),
    TabItem("projects", "Проекты", Icons.Rounded.FolderOpen, Icons.Rounded.FolderOpen),
    TabItem("settings", "Настройки", Icons.Rounded.Settings, Icons.Rounded.Settings),
)

@Composable
private fun TabContent(tab: String, vm: AppViewModel, onOpenChats: () -> Unit, onNewChat: (String?) -> Unit) {
    when (tab) {
        "chats" -> SessionsScreen(vm, onNewChat = onNewChat)
        "projects" -> ProjectsScreen(
            vm = vm,
            onOpenChats = onOpenChats,
            // "+" next to a project starts a session immediately with the default agent (Build).
            onNewChat = { dir -> vm.createSessionQuick(dir) },
        )
        "settings" -> SettingsScreen(vm)
    }
}

/** Phone layout: single pane + bottom navigation. */
@Composable
fun MainTabs(vm: AppViewModel) {
    var tab by rememberSaveable { mutableStateOf("chats") }
    var showNewChat by remember { mutableStateOf(false) }
    var newChatProjectId by remember { mutableStateOf<String?>(null) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .navigationBarsPadding()
            ) {
                if (vm.backgroundTerminals.isNotEmpty()) {
                    BackgroundTerminalsBar(vm, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(modifier = Modifier.fillMaxWidth().height(58.dp)) {
                    Tabs.forEach { t ->
                        val selected = tab == t.key
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable { tab = t.key },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(28.dp)
                                    .height(2.dp)
                                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                            )
                            Spacer(Modifier.height(9.dp))
                            Icon(
                                imageVector = if (selected) t.selectedIcon else t.icon,
                                contentDescription = t.label,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp),
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = t.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabContent(
                tab = tab,
                vm = vm,
                onOpenChats = { tab = "chats" },
                onNewChat = { id ->
                    if (!startNewChatInFilteredProject(vm, id)) {
                        newChatProjectId = id
                        showNewChat = true
                    }
                },
            )
        }
    }
    if (showNewChat) {
        NewChatSheet(vm, preselectProjectId = newChatProjectId, onDismiss = { showNewChat = false })
    }
}

/**
 * When a project filter is active, "Новый чат" starts a chat in that project right away,
 * without a project picker. Returns false if the id does not resolve to a project directory.
 */
private fun startNewChatInFilteredProject(vm: AppViewModel, projectId: String?): Boolean {
    val dir = projectId?.let { id -> vm.projects.firstOrNull { it.id == id }?.canonical }
        ?.takeIf { it.isNotBlank() } ?: return false
    vm.createSessionQuick(dir)
    return true
}

/** Tablet layout: navigation rail; at >= 720dp the tab pane and the open chat are shown side by side. */
@Composable
private fun WideRoot(vm: AppViewModel, twoPane: Boolean) {
    var tab by rememberSaveable { mutableStateOf("chats") }
    var showNewChat by remember { mutableStateOf(false) }
    var newChatProjectId by remember { mutableStateOf<String?>(null) }
    var listCollapsed by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
        NavRail(
            selected = tab,
            onSelect = { key ->
                tab = key
                if (!twoPane) vm.closeChat()
            },
            showListToggle = twoPane,
            listCollapsed = listCollapsed,
            onToggleList = { listCollapsed = !listCollapsed },
        )
        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        if (twoPane && tab != "chats") {
            // Settings / Projects use the full width on tablets instead of a cramped column.
            Box(modifier = Modifier.weight(1f).fillMaxHeight().statusBarsPadding()) {
                TabContent(
                    tab = tab,
                    vm = vm,
                    onOpenChats = { tab = "chats" },
                    onNewChat = { id ->
                        if (!startNewChatInFilteredProject(vm, id)) {
                            newChatProjectId = id
                            showNewChat = true
                        }
                    },
                )
            }
        } else if (twoPane) {
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxHeight()) {
                val listWidth = maxWidth * (0.42f / 1.42f)
                Row(modifier = Modifier.fillMaxSize()) {
                    AnimatedVisibility(
                        visible = !listCollapsed,
                        enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
                        exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut(),
                    ) {
                        Box(modifier = Modifier.width(listWidth).fillMaxHeight().statusBarsPadding()) {
                            TabContent(
                                tab = tab,
                                vm = vm,
                                onOpenChats = { tab = "chats" },
                                onNewChat = { id ->
                                    if (!startNewChatInFilteredProject(vm, id)) {
                                        newChatProjectId = id
                                        showNewChat = true
                                    }
                                },
                            )
                        }
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        if (vm.currentSessionId != null) {
                            ChatScreen(vm, showBackgroundTerminals = false)
                        } else {
                            EmptyChatPane(onNewChat = {
                                if (!startNewChatInFilteredProject(vm, vm.projectFilter)) {
                                    newChatProjectId = vm.projectFilter
                                    showNewChat = true
                                }
                            })
                        }
                    }
                }
            }
        } else {
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                if (vm.currentSessionId != null) {
                    ChatScreen(vm, showBackgroundTerminals = false)
                } else {
                    Box(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                        TabContent(
                            tab = tab,
                            vm = vm,
                            onOpenChats = { tab = "chats" },
                            onNewChat = { id ->
                                if (!startNewChatInFilteredProject(vm, id)) {
                                    newChatProjectId = id
                                    showNewChat = true
                                }
                            },
                        )
                    }
                }
            }
        }
    }
    if (vm.backgroundTerminals.isNotEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .navigationBarsPadding(),
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            BackgroundTerminalsBar(vm, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        }
    }
    }
    if (showNewChat) {
        NewChatSheet(vm, preselectProjectId = newChatProjectId, onDismiss = { showNewChat = false })
    }
}

@Composable
private fun NavRail(
    selected: String,
    onSelect: (String) -> Unit,
    showListToggle: Boolean = false,
    listCollapsed: Boolean = false,
    onToggleList: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(78.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(12.dp))
        pro.opencode.mobile.ui.BrandMark(size = 32.dp)
        Spacer(Modifier.height(18.dp))
        Tabs.forEach { t ->
            val active = selected == t.key
            Box(modifier = Modifier.fillMaxWidth().height(62.dp).clickable { onSelect(t.key) }) {
                if (active) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .width(2.dp)
                            .height(34.dp)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = if (active) t.selectedIcon else t.icon,
                        contentDescription = t.label,
                        tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = t.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
        if (showListToggle) {
            Spacer(Modifier.weight(1f))
            val arrowRotation by animateFloatAsState(
                targetValue = if (listCollapsed) 180f else 0f,
                label = "listChevron",
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clickable { onToggleList() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = if (listCollapsed) "Развернуть список чатов" else "Свернуть список чатов",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = arrowRotation },
                )
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun EmptyChatPane(onNewChat: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        pro.opencode.mobile.ui.BrandMark(size = 44.dp)
        Spacer(Modifier.height(16.dp))
        Text("ВЫБЕРИТЕ СЕССИЮ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Text(
            "Откройте чат в списке слева или создайте новый — он появится здесь.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp),
        )
        Spacer(Modifier.height(18.dp))
        Surface(onClick = onNewChat, shape = androidx.compose.foundation.shape.RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primary) {
            Text(
                "НОВЫЙ ЧАТ",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
            )
        }
    }
}
