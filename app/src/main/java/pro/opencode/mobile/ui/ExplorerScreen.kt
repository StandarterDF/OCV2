package pro.opencode.mobile.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image as ImageIcon
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import pro.opencode.mobile.AppViewModel
import pro.opencode.mobile.data.CsvTables
import pro.opencode.mobile.data.ExplorerFiles
import pro.opencode.mobile.data.ExplorerKind
import pro.opencode.mobile.data.FsEntry
import pro.opencode.mobile.data.FsFile
import pro.opencode.mobile.util.openFileExternally
import java.io.ByteArrayInputStream

private const val MAX_TEXT_BYTES = 2 * 1024 * 1024
private const val TRUNCATED_BYTES = 512 * 1024

/**
 * Project file explorer: folder listing from GET /api/fs/list and file viewing from
 * GET /api/fs/read. HTML and Markdown open in a rendered preview with a "Код" toggle;
 * code/text files open as monospace source; images are shown inline.
 */
@Composable
fun ExplorerScreen(vm: AppViewModel, rootDir: String, onClose: () -> Unit) {
    var dirRel by remember { mutableStateOf("") }
    var fileRel by remember { mutableStateOf<String?>(null) }
    val rootName = remember(rootDir) {
        rootDir.replace('\\', '/').trimEnd('/').substringAfterLast('/').ifBlank { "Проект" }
    }

    fun goUp() {
        val cur = fileRel
        if (cur != null) {
            fileRel = null
            return
        }
        val parent = ExplorerFiles.parentRel(dirRel)
        if (parent == null) onClose() else dirRel = parent
    }

    BackHandler { goUp() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (fileRel != null) {
                ExplorerFileView(
                    vm = vm,
                    rootDir = rootDir,
                    rootName = rootName,
                    relPath = fileRel ?: "",
                    onBack = { fileRel = null },
                    onOpenRel = { fileRel = it },
                )
            } else {
                ExplorerDirView(
                    vm = vm,
                    rootDir = rootDir,
                    rootName = rootName,
                    dirRel = dirRel,
                    onBack = { goUp() },
                    onOpenDir = { dirRel = ExplorerFiles.normalizeRel(it) },
                    onOpenFile = { fileRel = it },
                )
            }
        }
        if (vm.backgroundTerminals.isNotEmpty()) {
            BackgroundTerminalsBar(vm, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        }
    }
}

@Composable
private fun ExplorerTopBar(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp).padding(start = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            onClick = onBack,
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
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        actions()
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun ExplorerDirView(
    vm: AppViewModel,
    rootDir: String,
    rootName: String,
    dirRel: String,
    onBack: () -> Unit,
    onOpenDir: (String) -> Unit,
    onOpenFile: (String) -> Unit,
) {
    var entries by remember { mutableStateOf<List<FsEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<FsEntry>?>(null) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var showVcs by remember { mutableStateOf(false) }
    var showNewFile by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newContent by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(dirRel, tick) {
        loading = true
        error = null
        runCatching { withContext(Dispatchers.IO) { vm.api.fsList(rootDir.ifBlank { null }, dirRel.ifBlank { null }) } }
            .onSuccess { entries = ExplorerFiles.sortEntries(it); loading = false }
            .onFailure { error = it.message ?: "Не удалось открыть папку"; loading = false }
    }
    val q = query.trim()
    LaunchedEffect(q, rootDir) {
        if (q.length < 2) {
            found = null
            searchError = null
        } else {
            searchError = null
            runCatching { withContext(Dispatchers.IO) { vm.api.fsFind(rootDir.ifBlank { null }, q) } }
                .onSuccess { found = ExplorerFiles.sortEntries(it) }
                .onFailure { searchError = it.message ?: "Поиск не удался"; found = emptyList() }
        }
    }

    val normDir = ExplorerFiles.normalizeRel(dirRel)
    val title = if (normDir.isEmpty()) rootName else ExplorerFiles.fileName(normDir)
    val subtitle = if (normDir.isEmpty()) rootDir.ifBlank { "корень проекта" } else "$rootName/$normDir"

    Column(modifier = Modifier.fillMaxSize()) {
    ExplorerTopBar(title = title, subtitle = subtitle, onBack = onBack) {
        IconButton(onClick = { showNewFile = true }) {
            Icon(Icons.Rounded.Add, contentDescription = "Новый файл", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(21.dp))
        }
        IconButton(onClick = { vm.openTerminal(rootDir) }) {
            Icon(Icons.Rounded.Terminal, contentDescription = "Терминал", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = { showVcs = true }) {
            Icon(Icons.Rounded.CallSplit, contentDescription = "Изменения Git", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = { tick++ }) {
            Icon(Icons.Rounded.Refresh, contentDescription = "Обновить", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
    SearchField(
        value = query,
        onValueChange = { query = it },
        placeholder = "Поиск файлов в проекте",
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
    )
    if (showVcs) VcsSheet(vm, rootDir, onDismiss = { showVcs = false })
    if (showNewFile) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!creating) showNewFile = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Новый файл") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Папка: " + (normDir.ifEmpty { "/" }),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        singleLine = true,
                        placeholder = { Text("notes.md", style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono)) },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                        shape = RoundedCornerShape(6.dp),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = newContent,
                        onValueChange = { newContent = it },
                        placeholder = { Text("Содержимое (необязательно)", style = MaterialTheme.typography.bodySmall) },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                        shape = RoundedCornerShape(6.dp),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp, max = 180.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !creating && newName.isNotBlank(),
                    onClick = {
                        val rel = ExplorerFiles.normalizeRel(if (normDir.isEmpty()) newName.trim() else "$normDir/${newName.trim()}")
                        creating = true
                        scope.launch {
                            runCatching { withContext(Dispatchers.IO) { vm.api.fsWrite(rootDir.ifBlank { null }, rel, newContent) } }
                                .onSuccess {
                                    vm.notice = "Файл создан"
                                    showNewFile = false
                                    newName = ""
                                    newContent = ""
                                    tick++
                                    onOpenFile(rel)
                                }
                                .onFailure { vm.notice = it.message ?: "Не удалось создать файл" }
                            creating = false
                        }
                    },
                ) { Text(if (creating) "Создаём…" else "Создать", color = AccentAmber) }
            },
            dismissButton = { TextButton(onClick = { showNewFile = false }, enabled = !creating) { Text("Отмена") } },
        )
    }
    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
    val activeFound = found
    val foundKeys = remember(activeFound) {
        activeFound?.let { ExplorerFiles.uniqueKeys(it.map { e -> "f_" + e.path }) }.orEmpty()
    }
    when {
        q.length >= 2 -> when {
            searchError != null -> Text(searchError ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed, modifier = Modifier.padding(18.dp))
            activeFound == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            }
            activeFound.isEmpty() -> Text("Файлы не найдены", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(18.dp))
            else -> LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                itemsIndexed(activeFound, key = { idx, _ -> foundKeys.getOrElse(idx) { "f_$idx" } }) { _, e ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable {
                            if (e.isDir) onOpenDir(e.path) else onOpenFile(e.path)
                        }.padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (e.isDir) Icons.Rounded.Folder else Icons.Rounded.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            e.path,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
        loading && entries.isEmpty() -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        }
        error != null -> Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AccentRed, modifier = Modifier.size(26.dp))
            Spacer(Modifier.height(8.dp))
            Text("Не удалось открыть папку", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed)
            Spacer(Modifier.height(12.dp))
            Surface(onClick = { tick++ }, shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Text("Повторить", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
        entries.isEmpty() -> Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(30.dp))
            Spacer(Modifier.height(8.dp))
            Text("Папка пуста", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        else -> {
            val entryKeys = remember(entries) { ExplorerFiles.uniqueKeys(entries.map { it.path }) }
            LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(entries, key = { idx, _ -> entryKeys.getOrElse(idx) { "e_$idx" } }) { _, e ->
                val kind = if (e.isDir) null else ExplorerFiles.kindOf(e.path)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { if (e.isDir) onOpenDir(e.path) else onOpenFile(e.path) }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = when {
                            e.isDir -> Icons.Rounded.Folder
                            kind == ExplorerKind.HTML -> Icons.Rounded.Web
                            kind == ExplorerKind.MARKDOWN -> Icons.Rounded.Description
                            kind == ExplorerKind.IMAGE -> Icons.Rounded.ImageIcon
                            kind == ExplorerKind.PDF -> Icons.Rounded.PictureAsPdf
                            kind == ExplorerKind.DOCX || kind == ExplorerKind.ODT || kind == ExplorerKind.RTF -> Icons.Rounded.Description
                            kind == ExplorerKind.XLSX || kind == ExplorerKind.ODS || kind == ExplorerKind.CSV -> Icons.Rounded.TableChart
                            kind == ExplorerKind.PPTX -> Icons.Rounded.Slideshow
                            kind == ExplorerKind.BINARY -> Icons.Rounded.InsertDriveFile
                            else -> Icons.Rounded.Code
                        },
                        contentDescription = null,
                        tint = when {
                            e.isDir -> AccentAmber
                            kind == ExplorerKind.HTML -> AccentBlue
                            kind == ExplorerKind.MARKDOWN -> AccentViolet
                            kind == ExplorerKind.IMAGE -> AccentGreen
                            kind == ExplorerKind.PDF -> AccentRed
                            kind == ExplorerKind.DOCX || kind == ExplorerKind.ODT || kind == ExplorerKind.RTF -> AccentBlue
                            kind == ExplorerKind.XLSX || kind == ExplorerKind.ODS || kind == ExplorerKind.CSV -> AccentGreen
                            kind == ExplorerKind.PPTX -> AccentAmber
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.width(11.dp))
                    Text(
                        text = e.name + if (e.isDir) "/" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (e.isDir) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (e.isDir) {
                        Text("ПАПКА", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), modifier = Modifier.padding(start = 44.dp))
            }
        }
    }
    }
    }
}
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ExplorerFileView(
    vm: AppViewModel,
    rootDir: String,
    rootName: String,
    relPath: String,
    onBack: () -> Unit,
    onOpenRel: (String) -> Unit,
) {
    val context = LocalContext.current
    val kind = remember(relPath) { ExplorerFiles.kindOf(relPath) }
    var file by remember(relPath) { mutableStateOf<FsFile?>(null) }
    var error by remember(relPath) { mutableStateOf<String?>(null) }
    var tick by remember(relPath) { mutableIntStateOf(0) }
    val canPreview = kind == ExplorerKind.HTML || kind == ExplorerKind.MARKDOWN || kind == ExplorerKind.CSV
    var mode by remember(relPath) { mutableStateOf(if (canPreview) "preview" else "code") }
    val scope = rememberCoroutineScope()
    var editing by remember(relPath) { mutableStateOf(false) }
    var editText by remember(relPath) { mutableStateOf("") }
    var saving by remember(relPath) { mutableStateOf(false) }
    var downloading by remember(relPath) { mutableStateOf(false) }
    var opening by remember(relPath) { mutableStateOf(false) }

    val saveDocument = rememberLauncherForActivityResult(
        remember(relPath) { ActivityResultContracts.CreateDocument(ExplorerFiles.mimeForPath(relPath)) },
    ) { uri: Uri? ->
        if (uri != null) {
            downloading = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val bytes = vm.api.fsRead(rootDir.ifBlank { null }, relPath).bytes
                        val out = context.contentResolver.openOutputStream(uri)
                            ?: throw IllegalStateException("Не удалось открыть файл для записи")
                        out.use { it.write(bytes) }
                    }
                    vm.notice = "Сохранено: ${ExplorerFiles.fileName(relPath)}"
                } catch (e: Exception) {
                    vm.notice = e.message ?: "Не удалось скачать файл"
                } finally {
                    downloading = false
                }
            }
        }
    }

    fun downloadFile() {
        if (!downloading) saveDocument.launch(ExplorerFiles.fileName(relPath))
    }

    fun openExternally() {
        if (opening) return
        opening = true
        scope.launch {
            try {
                val loaded = file
                val data = loaded?.bytes ?: withContext(Dispatchers.IO) {
                    vm.api.fsRead(rootDir.ifBlank { null }, relPath).bytes
                }
                val guessed = ExplorerFiles.mimeForPath(relPath)
                val mime = if (guessed == "application/octet-stream") loaded?.contentType?.ifBlank { guessed } ?: guessed else guessed
                val ok = withContext(Dispatchers.IO) {
                    openFileExternally(context, data, ExplorerFiles.fileName(relPath), mime)
                }
                if (!ok) vm.notice = "Нет приложения для открытия этого файла"
            } catch (e: Exception) {
                vm.notice = e.message ?: "Не удалось открыть файл"
            } finally {
                opening = false
            }
        }
    }

    fun saveFile() {
        if (saving) return
        saving = true
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { vm.api.fsWrite(rootDir.ifBlank { null }, relPath, editText) } }
                .onSuccess {
                    editing = false
                    vm.notice = "Файл сохранён"
                    tick++
                }
                .onFailure { vm.notice = it.message ?: "Не удалось сохранить файл" }
            saving = false
        }
    }

    LaunchedEffect(relPath, tick) {
        file = null
        error = null
        // Truly binary files (APK, archives, executables) are not loaded for preview:
        // fetch them on demand when the user taps "Скачать" or "Открыть в приложении".
        if (kind == ExplorerKind.BINARY) return@LaunchedEffect
        runCatching { withContext(Dispatchers.IO) { vm.api.fsRead(rootDir.ifBlank { null }, relPath) } }
            .onSuccess { file = it }
            .onFailure { error = it.message ?: "Не удалось прочитать файл" }
    }

    val f = file
    val isTextish = ExplorerFiles.isTextual(kind) || kind == ExplorerKind.CSV
    val text = remember(f, kind) {
        if (f == null || !isTextish || !ExplorerFiles.isProbablyText(f.bytes)) ""
        else {
            val slice = if (f.bytes.size > MAX_TEXT_BYTES) f.bytes.copyOfRange(0, TRUNCATED_BYTES) else f.bytes
            if (kind == ExplorerKind.CSV) CsvTables.decode(slice) else String(slice, Charsets.UTF_8)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
    ExplorerTopBar(
        title = ExplorerFiles.fileName(relPath),
        subtitle = "$rootName/${ExplorerFiles.normalizeRel(relPath)}",
        onBack = onBack,
    ) {
        if (f != null && ExplorerFiles.isTextual(kind) && f.bytes.size <= MAX_TEXT_BYTES && ExplorerFiles.isProbablyText(f.bytes)) {
            if (editing) {
                TextButton(onClick = { saveFile() }, enabled = !saving) {
                    Text(if (saving) "Сохраняем…" else "Сохранить", style = MaterialTheme.typography.labelMedium, color = AccentAmber, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { editing = false }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Отменить правку", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            } else {
                IconButton(onClick = { editText = text; editing = true }) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Редактировать", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { copyText(context, text, "Файл скопирован") }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Скопировать", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
        }
        if (!editing) {
            if (!ExplorerFiles.isTextual(kind)) {
                IconButton(onClick = { openExternally() }, enabled = !opening && error == null) {
                    if (opening) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AccentAmber)
                    } else {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = "Открыть в другом приложении", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                }
            }
            IconButton(onClick = { downloadFile() }, enabled = !downloading && error == null) {
                if (downloading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AccentAmber)
                } else {
                    Icon(Icons.Rounded.Download, contentDescription = "Скачать файл", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
            IconButton(onClick = { tick++ }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Обновить", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
    }
    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
    when {
        error != null -> Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AccentRed, modifier = Modifier.size(26.dp))
            Spacer(Modifier.height(8.dp))
            Text("Не удалось прочитать файл", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed)
            Spacer(Modifier.height(12.dp))
            Surface(onClick = { tick++ }, shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Text("Повторить", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
        kind == ExplorerKind.BINARY && f == null -> Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.InsertDriveFile, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(30.dp))
            Spacer(Modifier.height(8.dp))
            Text("Бинарный файл", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(ExplorerFiles.mimeForPath(relPath), style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text(
                "Предпросмотр недоступен — скачайте файл, чтобы открыть его на устройстве.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = { openExternally() },
                    enabled = !opening,
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (opening) {
                            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = AccentAmber)
                        } else {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(17.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (opening) "Открываем…" else "Открыть",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Surface(
                    onClick = { downloadFile() },
                    enabled = !downloading,
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (downloading) {
                            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(17.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (downloading) "Скачиваем…" else "Скачать",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
        f == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        }
        else -> Column(modifier = Modifier.fillMaxSize()) {
            if (editing) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    androidx.compose.foundation.text.BasicTextField(
                        value = editText,
                        onValueChange = { editText = it },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono, fontSize = 12.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            if (editing) return@Column
            if (canPreview) {
                SegmentedControl(
                    options = if (kind == ExplorerKind.CSV) listOf("preview" to "Таблица", "code" to "Код")
                    else listOf("preview" to "Просмотр", "code" to "Код"),
                    selected = mode,
                    onSelect = { mode = it },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            val truncated = isTextish && f.bytes.size > MAX_TEXT_BYTES && (ExplorerFiles.isTextual(kind) || mode == "code")
            if (truncated) {
                Text(
                    text = "Файл большой (${f.bytes.size / 1024} КБ) — показаны первые ${TRUNCATED_BYTES / 1024} КБ",
                    style = MaterialTheme.typography.labelSmall,
                    color = AccentAmber,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                )
            }
            when {
                kind == ExplorerKind.IMAGE -> ExplorerImageView(f, relPath)
                kind == ExplorerKind.PDF -> PdfPreview(f.bytes)
                kind == ExplorerKind.HTML && mode == "preview" -> ExplorerHtmlPreview(vm, rootDir, relPath)
                kind == ExplorerKind.MARKDOWN && mode == "preview" -> ExplorerMarkdownPreview(
                    vm = vm,
                    rootDir = rootDir,
                    relPath = relPath,
                    text = text,
                    onOpenRel = onOpenRel,
                )
                kind == ExplorerKind.CSV && mode == "preview" -> ExplorerDocumentPreview(
                    relPath = relPath,
                    kind = kind,
                    bytes = f.bytes,
                    onOpenUrl = { url -> if (url.startsWith("http://", true) || url.startsWith("https://", true)) vm.browserUrl = url },
                )
                kind == ExplorerKind.DOCX || kind == ExplorerKind.ODT || kind == ExplorerKind.RTF ||
                    kind == ExplorerKind.XLSX || kind == ExplorerKind.ODS || kind == ExplorerKind.PPTX -> ExplorerDocumentPreview(
                    relPath = relPath,
                    kind = kind,
                    bytes = f.bytes,
                    onOpenUrl = { url -> if (url.startsWith("http://", true) || url.startsWith("https://", true)) vm.browserUrl = url },
                )
                ExplorerFiles.isTextual(kind) && ExplorerFiles.isProbablyText(f.bytes) -> ExplorerCodeView(text)
                kind == ExplorerKind.CSV -> ExplorerCodeView(text)
                else -> Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Rounded.InsertDriveFile, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("Бинарный файл · ${f.bytes.size} байт", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(ExplorerFiles.mimeForPath(relPath), style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    }
    }
}

@Composable
private fun ExplorerCodeView(text: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono, fontSize = 12.sp, lineHeight = 17.sp),
            color = MaterialTheme.colorScheme.onSurface,
            softWrap = false,
        )
    }
}

@Composable
private fun ExplorerImageView(f: FsFile, relPath: String) {
    val bmp = remember(f) { runCatching { BitmapFactory.decodeByteArray(f.bytes, 0, f.bytes.size) }.getOrNull() }
    if (bmp == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.BrokenImage, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(8.dp))
            Text("Не удалось показать изображение", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        Box(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = ExplorerFiles.fileName(relPath),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp).clip(RoundedCornerShape(6.dp)),
            )
        }
    }
}

/** Renders project HTML in a WebView; every http://explorer.local/... request is served from /api/fs/read. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ExplorerHtmlPreview(vm: AppViewModel, rootDir: String, relPath: String) {
    val base = "http://explorer.local/"
    val startUrl = remember(relPath) {
        base + ExplorerFiles.normalizeRel(relPath).split('/').joinToString("/") { Uri.encode(it) }
    }
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.setSupportMultipleWindows(false)
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                        val u = request?.url?.toString() ?: return null
                        if (!u.startsWith(base, true)) return null
                        val rel = Uri.decode(u.removePrefix(base).substringBefore('?').substringBefore('#'))
                        val target = ExplorerFiles.normalizeRel(rel).ifBlank { ExplorerFiles.normalizeRel(relPath) }
                        val fetched = runBlocking { runCatching { vm.api.fsRead(rootDir.ifBlank { null }, target) }.getOrNull() }
                            ?: return WebResourceResponse("text/plain", "utf-8", 404, "Not Found", mapOf("Cache-Control" to "no-store"), ByteArrayInputStream(ByteArray(0)))
                        val ct = fetched.contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
                        val guessed = ExplorerFiles.mimeForPath(target)
                        // The server labels .html/.js as text/plain; trust the extension for web files.
                        val mime = if (ct.isBlank() || ct == "text/plain" || ct == "application/octet-stream") {
                            if (guessed != "application/octet-stream") guessed else ct.ifBlank { "application/octet-stream" }
                        } else ct
                        val encoding = if (mime.startsWith("text/") || mime.contains("javascript") || mime.contains("json") ||
                            mime.contains("xml") || mime.contains("svg")
                        ) "utf-8" else null
                        val headers = HashMap<String, String>()
                        headers["Cache-Control"] = "no-store"
                        fetched.contentType?.takeIf { it.isNotBlank() }?.let { headers["Content-Type"] = it }
                        return WebResourceResponse(mime, encoding, 200, "OK", headers, ByteArrayInputStream(fetched.bytes))
                    }

                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val u = request?.url?.toString() ?: return false
                        if (u.startsWith(base, true)) return false
                        if (u.startsWith("http://", true) || u.startsWith("https://", true)) {
                            vm.browserUrl = u
                            return true
                        }
                        return true
                    }
                }
                loadUrl(startUrl)
            }
        },
        update = { wv ->
            if (wv.url != startUrl) wv.loadUrl(startUrl)
        },
        modifier = Modifier.fillMaxSize().background(Color.White),
    )
}

@Composable
private fun ExplorerMarkdownPreview(
    vm: AppViewModel,
    rootDir: String,
    relPath: String,
    text: String,
    onOpenRel: (String) -> Unit,
) {
    CompositionLocalProvider(
        LocalMarkdownImage provides { alt, url -> ExplorerMdImage(vm, rootDir, relPath, alt, url) },
    ) {
        Box(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 10.dp)) {
            MarkdownText(
                text = text,
                cacheScope = "explorer",
                onLink = { link ->
                    val lower = link.lowercase()
                    if (lower.startsWith("http://") || lower.startsWith("https://")) {
                        vm.browserUrl = link
                    } else {
                        val resolved = ExplorerFiles.resolveRelative(relPath, link)
                        if (resolved != null) {
                            val target = if (ExplorerFiles.kindOf(resolved) == ExplorerKind.BINARY && !resolved.contains('.')) resolved else resolved
                            onOpenRel(target)
                        }
                    }
                },
            )
        }
    }
}

/** Image inside a Markdown preview: remote URLs via vm.loadImage, relative paths from the project. */
@Composable
private fun ExplorerMdImage(vm: AppViewModel, rootDir: String, mdRelPath: String, alt: String, url: String) {
    var bmp by remember(url) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url) {
        val lower = url.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("data:")) {
            bmp = vm.loadImage(url, full = false)
        } else {
            val resolved = ExplorerFiles.resolveRelative(mdRelPath, url)
            if (resolved != null) {
                val f = withContext(Dispatchers.IO) { runCatching { vm.api.fsRead(rootDir.ifBlank { null }, resolved) }.getOrNull() }
                if (f != null) bmp = runCatching { BitmapFactory.decodeByteArray(f.bytes, 0, f.bytes.size) }.getOrNull()
            }
        }
        if (bmp == null) failed = true
    }
    val b = bmp
    when {
        b != null -> {
            val ratio = (b.width.toFloat() / b.height.coerceAtLeast(1)).coerceIn(0.4f, 3.0f)
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = alt.ifBlank { "Изображение" },
                contentScale = ContentScale.Fit,
                modifier = Modifier.widthIn(max = 300.dp).heightIn(max = 320.dp).clip(RoundedCornerShape(6.dp)),
            )
        }
        failed -> Row(
            modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.BrokenImage, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Изображение недоступно" + if (alt.isNotBlank()) " · $alt" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 240.dp),
            )
        }
        else -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.6.dp, color = AccentAmber)
            Spacer(Modifier.width(8.dp))
            Text("Загрузка изображения…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
