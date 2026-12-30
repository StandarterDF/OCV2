@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package pro.opencode.mobile.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.LocalBackgroundTextMeasurementExecutor
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.MicNone
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphIntrinsics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import pro.opencode.mobile.AppViewModel
import pro.opencode.mobile.UiAttachment
import pro.opencode.mobile.data.AttachmentInfo
import org.json.JSONObject
import pro.opencode.mobile.data.ContentPart
import pro.opencode.mobile.data.FormField
import pro.opencode.mobile.data.FormInfo
import pro.opencode.mobile.data.InboxItem
import pro.opencode.mobile.data.PermissionRequestInfo
import pro.opencode.mobile.data.SessionInfo
import pro.opencode.mobile.data.TodoItem
import pro.opencode.mobile.data.UiMessage
import pro.opencode.mobile.data.isTodoToolName
import pro.opencode.mobile.data.ReasoningTokenInfo
import pro.opencode.mobile.data.parseTodoItems
import pro.opencode.mobile.data.reasoningPartTokens
import pro.opencode.mobile.data.aggregateSpeeds
import pro.opencode.mobile.data.extractTodos
import pro.opencode.mobile.data.formatCost
import pro.opencode.mobile.data.formatRate
import pro.opencode.mobile.data.stepMetrics
import pro.opencode.mobile.data.totalPromptTokens
import pro.opencode.mobile.ui.skillToolName
import pro.opencode.mobile.ui.turnSkills
import pro.opencode.mobile.util.MarkerStroke
import pro.opencode.mobile.util.bitmapToAttachment
import pro.opencode.mobile.util.attachmentFromBitmap
import pro.opencode.mobile.util.cachedBase64Image
import pro.opencode.mobile.util.decodeBase64ImageCached
import pro.opencode.mobile.util.loadFileAttachment
import pro.opencode.mobile.util.loadImageAttachment
import pro.opencode.mobile.util.renderAnnotatedBitmap
import pro.opencode.mobile.util.saveBitmapToGallery
import pro.opencode.mobile.util.shareBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.math.abs
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Suggestion menu above the composer text: "/" lists commands, "@" lists skills and subagents.
 * Shown only while the trigger token is being typed; tapping a row replaces it.
 */
@Composable
private fun ComposerSuggestionPanel(items: List<ComposerSuggestion>, onPick: (ComposerSuggestion) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 236.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        items.forEachIndexed { idx, item ->
            val (icon, tint, label) = when (item) {
                is ComposerSuggestion.Command -> Triple(Icons.Rounded.Terminal, AccentAmber, "КОМАНДА")
                is ComposerSuggestion.Skill -> Triple(Icons.Rounded.Build, AccentViolet, "НАВЫК")
                is ComposerSuggestion.Subagent -> Triple(Icons.Rounded.SmartToy, agentColor(item.agent.id), "СУБАГЕНТ")
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(item) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.subtitle.isNotBlank()) {
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (idx != items.lastIndex) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        }
    }
}

/** Compact monospace selector for the composer toolbar (agent / model). */
/** Finds the original subagent tool call behind a `<background-result>` card (or builds a task-only stand-in). */
private fun findSubagentToolForResult(
    messages: List<UiMessage>,
    result: BackgroundResult,
    report: UiMessage,
): ContentPart.Tool {
    val sid = result.sessionID ?: report.childSessionID
    var fallback: ContentPart.Tool? = null
    for (m in messages.asReversed()) {
        if (m.type != "assistant") continue
        for (p in m.content.asReversed()) {
            if (!isSubagentTool(p)) continue
            val tool = p as ContentPart.Tool
            val info = subagentInfo(tool)
            if (sid != null && info.childSessionId == sid) return tool
            if (fallback == null && result.description?.isNotBlank() == true && info.description == result.description) {
                fallback = tool
            }
        }
    }
    if (fallback != null) return fallback
    val input = JSONObject().apply {
        result.agent?.takeIf { it.isNotBlank() }?.let { put("agent", it) }
        result.description?.takeIf { it.isNotBlank() }?.let { put("description", it) }
    }
    val metadata = JSONObject().apply {
        sid?.takeIf { it.isNotBlank() }?.let { put("sessionID", it) }
        put("status", result.state ?: "completed")
    }
    return ContentPart.Tool(
        callId = "bg_" + report.id,
        name = "subagent",
        status = if (result.state == "failed" || result.state == "error") "error" else "completed",
        input = input,
        output = result.body,
        metadata = metadata,
    )
}

@Composable
private fun ComposerSelector(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 5.dp),
    )
}

private class ChatRowsHolder {
    var rows: List<ChatRow> = emptyList()
    var version by mutableIntStateOf(0)
    var todos by mutableStateOf<List<TodoItem>>(emptyList())
}

/** Lets transcript image actions (attach-to-project bitmap) reach the composer state without hoisting it. */
private class ComposerBridge {
    var attachBitmap: ((Bitmap) -> Unit)? = null
    var openImagePicker: (() -> Unit)? = null
    var takePhoto: (() -> Unit)? = null
    var openFilePicker: (() -> Unit)? = null
}

/**
 * Bottom composer panel: owns the draft/attachment/recording state and suggestion/highlight
 * derivations, so typing in the field does not recompose the whole chat screen.
 */
@Composable
private fun ChatComposerPanel(
    vm: AppViewModel,
    session: SessionInfo?,
    sessionId: String?,
    running: Boolean,
    bridge: ComposerBridge,
    rowsHolder: ChatRowsHolder,
    showBackgroundTerminals: Boolean,
    onBeforeSend: (Boolean) -> Unit,
    onOpenAttachSheet: () -> Unit,
    onShowTodos: () -> Unit,
    onShowBackgroundShells: () -> Unit,
    onShowAgentPicker: () -> Unit,
    onShowModelPicker: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Draft is restored per session and saved on every edit (debounced in the view model).
    var composerValue by remember(sessionId) { mutableStateOf(TextFieldValue(vm.draftFor(sessionId ?: ""))) }
    val input = composerValue.text
    var attachments by remember(sessionId) { mutableStateOf<List<UiAttachment>>(emptyList()) }
    fun updateInput(v: String) {
        composerValue = TextFieldValue(v, TextRange(v.length))
        sessionId?.let { vm.saveDraft(it, v) }
    }
    fun addImageAttachment(a: UiAttachment) {
        if (!a.mime.startsWith("image/", ignoreCase = true)) {
            attachments = attachments + a
            return
        }
        val number = attachments.count { it.mime.startsWith("image/", ignoreCase = true) } + 1
        attachments = attachments + a
        val cur = composerValue
        val (text, cursor) = insertImageMarker(cur.text, cur.selection.start, number)
        composerValue = TextFieldValue(text, TextRange(cursor))
        sessionId?.let { vm.saveDraft(it, text) }
    }
    val commands = vm.commands
    val skills = vm.skills
    val agents = vm.agents
    val composerIndex = remember(commands, skills, agents) { buildComposerIndex(commands, skills, agents) }
    val currentTokens = remember(input, composerIndex) { findComposerTokens(input, commands, skills, agents) }
    val composerTrigger = remember(input) { findComposerTrigger(input) }
    val composerSuggestions = remember(input, composerIndex) {
        buildComposerSuggestions(input, composerIndex)
    }
    // "@skill" / "@subagent" / "/command" tokens are tinted like the desktop composer.
    val composerAccent = AccentAmber
    val composerHighlight = remember(composerIndex, composerAccent) {
        var lastText: String? = null
        var lastResult: TransformedText? = null
        VisualTransformation { text ->
            val s = text.text
            val cached = lastResult
            if (s == lastText && cached != null) {
                cached
            } else {
                val tokens = findComposerTokens(s, commands, skills, agents)
                val annotated = buildAnnotatedString {
                    val marks = ArrayList<Triple<Int, Int, Color>>()
                    tokens.forEach { tok ->
                        val color = when (tok.kind) {
                            ComposerTokenKind.Command -> composerAccent
                            ComposerTokenKind.Skill -> AccentViolet
                            ComposerTokenKind.Subagent -> agentColor(tok.id)
                            ComposerTokenKind.Image -> composerAccent
                        }
                        marks.add(Triple(tok.start, tok.end, color))
                    }
                    marks.sortBy { it.first }
                    var cursor = 0
                    marks.forEach { (rawStart, rawEnd, color) ->
                        val start = rawStart.coerceIn(cursor, s.length)
                        val end = rawEnd.coerceIn(start, s.length)
                        if (start > cursor) append(s.substring(cursor, start))
                        if (end > start) {
                            withStyle(
                                SpanStyle(
                                    color = color,
                                    background = color.copy(alpha = 0.18f),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            ) {
                                append(s.substring(start, end))
                            }
                        }
                        cursor = end
                    }
                    if (cursor < s.length) append(s.substring(cursor))
                }
                TransformedText(annotated, OffsetMapping.Identity).also {
                    lastText = s
                    lastResult = it
                }
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val loaded = uris.mapNotNull { uri -> loadImageAttachment(context, uri, compress = vm.networkRemote) }
                loaded.forEach { addImageAttachment(it) }
                if (loaded.size < uris.size) vm.notice = "Не удалось прикрепить ${uris.size - loaded.size} изображений"
            }
        }
    }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) {
            scope.launch {
                val a = loadImageAttachment(context, uri, compress = vm.networkRemote)
                if (a != null) addImageAttachment(a) else vm.notice = "Не удалось прикрепить фото"
            }
        }
    }
    fun takePhoto() {
        runCatching {
            val cameraDir = java.io.File(context.cacheDir, "camera").apply { mkdirs() }
            val f = java.io.File(cameraDir, "camera_${System.currentTimeMillis()}.jpg")
            val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", f)
            cameraUri = uri
            cameraLauncher.launch(uri)
        }.onFailure { vm.notice = "Камера недоступна: ${it.message ?: "ошибка"}" }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val a = loadFileAttachment(context, uri, compress = vm.networkRemote)
                if (a != null) addImageAttachment(a) else vm.notice = "Файл слишком большой (максимум 10 МБ)"
            }
        }
    }

    var recording by remember { mutableStateOf(false) }
    var capture by remember { mutableStateOf<pro.opencode.mobile.data.VoiceCapture?>(null) }
    var voiceFile by remember { mutableStateOf<java.io.File?>(null) }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.notice = if (granted) "Нажмите микрофон ещё раз, чтобы записать" else "Нет доступа к микрофону"
    }
    fun startRecording() {
        runCatching {
            val f = java.io.File(context.cacheDir, "voice_input.wav")
            runCatching { f.delete() }
            val cap = pro.opencode.mobile.data.VoiceCapture(f)
            if (!cap.start()) throw IllegalStateException("микрофон недоступен")
            capture = cap
            voiceFile = f
            recording = true
        }.onFailure {
            vm.notice = "Не удалось начать запись: ${it.message ?: "ошибка"}"
            capture?.cancel()
            capture = null
            recording = false
        }
    }
    fun stopRecording(transcribe: Boolean) {
        val cap = capture ?: return
        capture = null
        recording = false
        val f = voiceFile
        voiceFile = null
        if (!transcribe) {
            cap.cancel()
            runCatching { f?.delete() }
            return
        }
        val ok = cap.stop()
        if (!ok || f == null || !f.exists() || f.length() < 800) {
            runCatching { f?.delete() }
            return
        }
        // The provider chosen in Settings decides what happens with the WAV:
        // OpenCode gets the file itself, DeepSeek/Google receive the same 16 kHz mono WAV.
        vm.transcribeAudio(f.absolutePath, "audio/wav") { text ->
            if (!text.isNullOrBlank()) updateInput(if (input.isBlank()) text else input.trimEnd() + " " + text)
        }
    }
    DisposableEffect(Unit) {
        onDispose { capture?.cancel() }
    }
    DisposableEffect(sessionId) {
        onDispose { sessionId?.let { vm.flushDraft(it) } }
    }
    fun toggleMic() {
        if (vm.transcribing) return
        if (recording) {
            stopRecording(true)
        } else if (context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            startRecording()
        } else {
            micPermission.launch(android.Manifest.permission.RECORD_AUDIO)
        }
    }

    fun attachBitmap(bmp: Bitmap) {
        val a = bitmapToAttachment(bmp, "image_${System.currentTimeMillis()}.jpg", compress = vm.networkRemote)
        addImageAttachment(a)
        vm.notice = "Изображение добавлено в поле ввода"
    }
    bridge.attachBitmap = { bmp -> attachBitmap(bmp) }
    bridge.openImagePicker = {
        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    bridge.takePhoto = { takePhoto() }
    bridge.openFilePicker = { filePicker.launch(arrayOf("*/*")) }

    fun send() {
        if (input.isBlank() && attachments.isEmpty()) return
        val steering = running
        onBeforeSend(steering)
        vm.sendMessage(input.trim(), attachments, whileRunning = steering)
        updateInput("")
        attachments = emptyList()
    }

    val activeShells = vm.runningShellsForSession(sessionId ?: "")
    val todos = rowsHolder.todos
    val todosActive = todos.isNotEmpty() && todos.any { !it.isDone }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            vm.permissions.firstOrNull()?.let { perm ->
                PermissionCard(perm) { decision -> vm.replyPermission(perm, decision) }
            }
            vm.forms.firstOrNull()?.let { form ->
                FormCard(form, onReply = { answer -> vm.replyForm(form, answer) }, onCancel = { vm.cancelForm(form) })
            }
            if (vm.inbox.isNotEmpty()) {
                InboxBlock(
                    items = vm.inbox,
                    onSteer = { vm.boostInbox(it) },
                    onDelete = { vm.deleteInbox(it) },
                )
            }
            vm.runError?.let { err -> ErrorBanner(text = err, onDismiss = { vm.dismissRunError() }) }
            vm.chatError?.let { err -> ErrorBanner(text = err, onDismiss = { vm.dismissChatError() }) }
            if (todosActive) TodoBar(items = todos, onClick = onShowTodos)
            if (activeShells.isNotEmpty()) BackgroundShellBar(shells = activeShells, onClick = onShowBackgroundShells)
            if (showBackgroundTerminals && vm.backgroundTerminals.isNotEmpty()) BackgroundTerminalsBar(vm)
            if (attachments.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    attachments.forEachIndexed { i, a ->
                        AttachmentChip(
                            a = a,
                            onRemove = {
                                val imageNumber = attachments.take(i).count { it.mime.startsWith("image/", ignoreCase = true) } + 1
                                val wasImage = a.mime.startsWith("image/", ignoreCase = true)
                                attachments = attachments.filterIndexed { idx, _ -> idx != i }
                                if (wasImage) {
                                    val cur = composerValue
                                    val text = removeImageMarker(cur.text, imageNumber)
                                    val cursor = cur.selection.start.coerceAtMost(text.length)
                                    composerValue = TextFieldValue(text, TextRange(cursor))
                                    sessionId?.let { vm.saveDraft(it, text) }
                                }
                            },
                            onEdited = { edited -> attachments = attachments.mapIndexed { idx, cur -> if (idx == i) edited else cur } },
                        )
                    }
                }
            }
            if (vm.transcribing) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = AccentAmber)
                        Spacer(Modifier.width(9.dp))
                        Text(
                            "РАСПОЗНАЁМ РЕЧЬ · ${vm.voiceProviderLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                        )
                    }
                }
            }
            if (recording) {
                VoiceRecordingPanel(
                    capture = capture,
                    providerLabel = vm.voiceProviderLabel,
                    maxDurationMs = vm.voiceMaxRecordingMs,
                    onCancel = { stopRecording(false) },
                    onFinish = { stopRecording(true) },
                    onLimitReached = { stopRecording(true) },
                )
            } else {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    if (composerSuggestions.isNotEmpty() && composerTrigger != null) {
                        ComposerSuggestionPanel(composerSuggestions) { picked ->
                            updateInput(applyComposerSuggestion(input, composerTrigger, picked))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    Box(modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 12.dp, top = 11.dp, bottom = 2.dp)) {
                        if (input.isEmpty()) {
                            Text("Сообщение", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        BasicTextField(
                            value = composerValue,
                            onValueChange = { next ->
                                val oldText = composerValue.text
                                val tokens = if (oldText == input) currentTokens else findComposerTokens(oldText, commands, skills, agents)
                                val deletion = if (next.text.length < oldText.length) {
                                    wholeTokenDeletion(oldText, next.text, tokens)
                                } else null
                                val removedImage = deletion?.removed
                                    ?.takeIf { it.kind == ComposerTokenKind.Image }
                                    ?.id?.toIntOrNull()
                                val updated = when {
                                    removedImage != null -> {
                                        val text = removeImageMarker(oldText, removedImage)
                                        var seen = 0
                                        attachments = attachments.filter { a ->
                                            if (a.mime.startsWith("image/", ignoreCase = true)) {
                                                seen++
                                                seen != removedImage
                                            } else true
                                        }
                                        TextFieldValue(text, TextRange((deletion?.cursor ?: 0).coerceIn(0, text.length)))
                                    }
                                    deletion != null -> TextFieldValue(deletion.text, TextRange(deletion.cursor))
                                    else -> next
                                }
                                composerValue = updated
                                if (updated.text != input) sessionId?.let { vm.saveDraft(it, updated.text) }
                            },
                            visualTransformation = composerHighlight,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            maxLines = 7,
                            keyboardOptions = KeyboardOptions(imeAction = if (vm.sendOnEnter) ImeAction.Send else ImeAction.Default),
                            keyboardActions = KeyboardActions(onSend = { if (vm.sendOnEnter) send() }),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 24.dp, max = 160.dp),
                        )
                    }
                    // One compact toolbar row like the original app: +, agent, model, send/stop.
                    Row(modifier = Modifier.padding(start = 4.dp, end = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onOpenAttachSheet, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Rounded.Add, contentDescription = "Прикрепить", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(21.dp))
                        }
                        ComposerSelector(
                            text = vm.agentName(session?.agent).uppercase() + " ▾",
                            color = agentColor(session?.agent),
                        ) { onShowAgentPicker() }
                        Spacer(Modifier.width(4.dp))
                        ComposerSelector(
                            text = vm.modelName(session?.model).uppercase() + (session?.model?.variant?.let { " · ${it.uppercase()}" } ?: "") + " ▾",
                            color = if (session?.model == null) AccentAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        ) { onShowModelPicker() }
                        if (vm.voiceInputEnabled) {
                            Spacer(Modifier.width(2.dp))
                            IconButton(onClick = { toggleMic() }, modifier = Modifier.size(36.dp)) {
                                if (vm.transcribing) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AccentAmber)
                                } else {
                                    Icon(Icons.Rounded.MicNone, contentDescription = "Голосовой ввод", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        val canSend = (input.isNotBlank() || attachments.isNotEmpty()) && !vm.sending
                        if (running) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                // While the agent works the user can still send a correction (steer);
                                // stop stays available next to it so it is never lost.
                                if (canSend) {
                                    Surface(
                                        onClick = { vm.stopCurrent() },
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color.Transparent,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.Stop, contentDescription = "Остановить", tint = AccentRed, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Surface(
                                        onClick = { send() },
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(38.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Отправить корректировку", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(19.dp))
                                        }
                                    }
                                } else {
                                    Surface(
                                        onClick = { vm.stopCurrent() },
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(38.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.Stop, contentDescription = "Остановить", tint = MaterialTheme.colorScheme.surface, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        } else {
                            Surface(
                                onClick = { if (canSend) send() },
                                shape = RoundedCornerShape(6.dp),
                                color = if (canSend) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier.size(38.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (vm.sending) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else {
                                        Icon(
                                            Icons.Rounded.ArrowUpward, contentDescription = "Отправить",
                                            tint = if (canSend) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
fun ChatScreen(vm: AppViewModel, showBackgroundTerminals: Boolean = true) {
    BackHandler { vm.closeChat() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session = vm.currentSession
    val sessionId = vm.currentSessionId
    val listState = rememberLazyListState(
        cacheWindow = remember {
            androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow(
                aheadFraction = 0.75f,
                behindFraction = 0.5f,
            )
        },
    )
    val running = sessionId != null && vm.isSessionActive(sessionId)
    val rowsCache = remember { ChatRowsCache() }
    val rowsHolder = remember { ChatRowsHolder() }
    val onOpenLink: (String) -> Unit = remember(vm, context) {
        { url: String ->
            if (vm.builtinBrowser) {
                vm.browserUrl = url
            } else {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            }
        }
    }

    var showMenu by remember { mutableStateOf(false) }
    var showMcp by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var showAgentPicker by remember { mutableStateOf(false) }
    var showTodos by remember { mutableStateOf(false) }
    var showBackgroundShells by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showDiff by remember { mutableStateOf(false) }
    var revertTarget by remember { mutableStateOf<String?>(null) }
    var editMessage by remember { mutableStateOf<UiMessage?>(null) }
    var saveAttachMessage by remember { mutableStateOf<UiMessage?>(null) }
    var resetTarget by remember { mutableStateOf<String?>(null) }
    var resetRevertFiles by remember { mutableStateOf(true) }
    val currentId = sessionId ?: ""
    var detailTool by remember { mutableStateOf<ContentPart.Tool?>(null) }
    var subagentTaskTool by remember { mutableStateOf<ContentPart.Tool?>(null) }
    var renameOpen by remember { mutableStateOf(false) }
    var deleteOpen by remember { mutableStateOf(false) }
    val composerBridge = remember { ComposerBridge() }

    // True only when the very last row is fully visible (not just "near the bottom" —
    // tall assistant messages otherwise kept the list glued to the bottom while reading).
    val atBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            info.totalItemsCount == 0 || (last != null && last.index == info.totalItemsCount - 1 &&
                last.offset + last.size <= info.viewportEndOffset + 4)
        }
    }
    var pendingScrollToBottom by remember { mutableStateOf(false) }
    var initialScrollDone by remember(sessionId) { mutableStateOf(false) }
    /** True while the viewport should follow the true bottom as content (images, streaming) changes height. */
    var stickToBottom by remember(sessionId) { mutableStateOf(true) }
    val onOpenTool: (ContentPart.Tool) -> Unit = remember { { detailTool = it } }
    val onSubagentTaskTool: (ContentPart.Tool) -> Unit = remember { { subagentTaskTool = it } }
    val onResetRequest: (String) -> Unit = remember {
        { mid -> resetRevertFiles = true; resetTarget = mid }
    }
    val onEditMessage: (UiMessage) -> Unit = remember { { editMessage = it } }
    val onSaveAttachMessage: (UiMessage) -> Unit = remember { { saveAttachMessage = it } }
    val onUserScrollAway: () -> Unit = remember(sessionId) {
        {
            stickToBottom = false
            pendingScrollToBottom = false
        }
    }
    val latestOnUserScrollAway by rememberUpdatedState(onUserScrollAway)
    val onAttachBitmap: (Bitmap) -> Unit = remember(composerBridge) { { bmp -> composerBridge.attachBitmap?.invoke(bmp) } }
    val latestSessionId by rememberUpdatedState(sessionId)
    val latestInitialScrollDone by rememberUpdatedState(initialScrollDone)
    fun saveScrollPosition() {
        val sid = latestSessionId ?: return
        if (!latestInitialScrollDone) return
        val currentRows = rowsHolder.rows
        if (currentRows.isEmpty()) return
        val value = if (atBottom || !listState.canScrollForward) {
            "bottom"
        } else {
            val idx = listState.firstVisibleItemIndex
            val key = currentRows.getOrNull(idx)?.key ?: return
            "${listState.firstVisibleItemScrollOffset}\n$key"
        }
        vm.settings.setChatScroll(sid, value)
    }
    // Restore the last viewed position (or the bottom on first open) once rows are built.
    LaunchedEffect(sessionId) {
        if (initialScrollDone) return@LaunchedEffect
        val currentRows = snapshotFlow { rowsHolder.version }.map { rowsHolder.rows }.first { it.isNotEmpty() }
        val saved = sessionId?.let { vm.settings.chatScroll(it) }
        var restored = false
        if (saved != null && saved != "bottom") {
            val nl = saved.indexOf('\n')
            val offset = if (nl > 0) saved.substring(0, nl).toIntOrNull() ?: 0 else 0
            val key = if (nl > 0) saved.substring(nl + 1) else ""
            val idx = if (key.isNotEmpty()) currentRows.indexOfFirst { it.key == key } else -1
            if (idx >= 0) {
                stickToBottom = false
                listState.scrollToItem(idx, offset)
                restored = true
                // If the saved row ends up at the very bottom, keep following the end on growth.
                if (!listState.canScrollForward) stickToBottom = true
            }
        }
        if (!restored) {
            stickToBottom = true
            listState.scrollToItem(currentRows.size - 1, Int.MAX_VALUE)
        }
        initialScrollDone = true
    }
    // Follow streaming/content changes only when the viewport is pinned to the bottom.
    // Row updates and atBottom flips share one frame-coalesced collector so one update never
    // triggers two scrollToItem calls (streaming deltas, async images, markdown growth).
    LaunchedEffect(sessionId, listState) {
        snapshotFlow { rowsHolder.version to atBottom }.collectLatest {
            withFrameNanos { }
            if (!initialScrollDone) return@collectLatest
            val currentRows = rowsHolder.rows
            if (currentRows.isEmpty() || (!stickToBottom && !pendingScrollToBottom)) return@collectLatest
            if (listState.isScrollInProgress) return@collectLatest
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            val alreadyAtEnd = last != null && last.index == currentRows.lastIndex &&
                last.offset + last.size <= info.viewportEndOffset + 4
            if (alreadyAtEnd && !pendingScrollToBottom) return@collectLatest
            pendingScrollToBottom = false
            listState.scrollToItem(currentRows.size - 1, Int.MAX_VALUE)
        }
    }
    // Persist the viewport after user scrolling finishes, when leaving the chat and on app stop.
    // Stickiness is released synchronously in the drag detector below; this only re-arms
    // auto-follow when a user scroll settles back at the true bottom.
    LaunchedEffect(listState) {
        var wasScrolling = false
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (wasScrolling && !scrolling) {
                if (pendingScrollToBottom) {
                    pendingScrollToBottom = false
                    stickToBottom = true
                    val currentRows = rowsHolder.rows
                    if (currentRows.isNotEmpty()) listState.scrollToItem(currentRows.size - 1, Int.MAX_VALUE)
                } else {
                    // Let the last fling/drag frame be laid out before reading the viewport.
                    withFrameNanos { }
                    if (!listState.isScrollInProgress) {
                        stickToBottom = atBottom || !listState.canScrollForward
                    }
                }
                saveScrollPosition()
            }
            wasScrolling = scrolling
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) saveScrollPosition()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            saveScrollPosition()
        }
    }
    // Paging older history: remember the first visible message row and restore its exact
    // position after rows are prepended, so the viewport does not jump to the new top.
    var olderAnchorKey by remember { mutableStateOf<Any?>(null) }
    var olderAnchorOffset by remember { mutableStateOf(0) }
    fun requestOlder() {
        if (!vm.hasMoreOlder || vm.loadingOlder) return
        val info = listState.layoutInfo
        val anchor = info.visibleItemsInfo.firstOrNull { it.key != "loading_older" }
        olderAnchorKey = anchor?.key
        olderAnchorOffset = anchor?.offset ?: 0
        vm.loadOlder()
    }
    LaunchedEffect(sessionId) {
        snapshotFlow { vm.loadingOlder to rowsHolder.version }.collect { (loading, _) ->
            if (loading) return@collect
            val key = olderAnchorKey ?: return@collect
            val currentRows = rowsHolder.rows
            val rowIdx = currentRows.indexOfFirst { it.key == key }
            if (rowIdx >= 0) {
                listState.scrollToItem(rowIdx, -olderAnchorOffset)
                olderAnchorKey = null
            }
        }
    }
    LaunchedEffect(sessionId, listState) {
        // Only page older history after the user actually scrolled up to the top. The very first
        // layout of an opened chat is at index 0 before the restore-scroll runs; treating that as
        // "reached the top" fired loadOlder on every open and made the chat lag and jump.
        var leftTop = false
        snapshotFlow {
            Triple(
                initialScrollDone,
                listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0,
                listState.isScrollInProgress,
            )
        }.collect { (ready, atTop, scrolling) ->
            if (!ready) return@collect
            if (!atTop) {
                leftTop = true
            } else if (leftTop && !scrolling && vm.hasMoreOlder && !vm.loadingOlder) {
                leftTop = false
                requestOlder()
            }
        }
    }

    val markdownImageProvider: @Composable (String, String) -> Unit = remember(vm) {
        { alt, url -> ChatImage(vm, alt, url, onAttach = onAttachBitmap) }
    }
    CompositionLocalProvider(
        LocalMarkdownImage provides markdownImageProvider,
        LocalPlugins provides vm.plugins,
    ) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            val todos = rowsHolder.todos
            val todosActive = todos.isNotEmpty() && todos.any { !it.isDone }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(52.dp).padding(start = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { vm.closeChat() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад", tint = MaterialTheme.colorScheme.onSurface)
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            text = session?.displayTitle ?: "Сессия",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subtitle = buildAnnotatedString {
                            if (session?.parentID != null) {
                                withStyle(SpanStyle(color = AccentBlue, fontWeight = FontWeight.Bold)) { append("СУБАГЕНТ  ·  ") }
                            }
                            if (running) {
                                withStyle(SpanStyle(color = AccentAmber, fontWeight = FontWeight.Bold)) { append("● ") }
                            }
                            append((session?.let { vm.projectNameFor(it) } ?: "").uppercase().ifBlank { "ПРОЕКТ НЕ ВЫБРАН" })
                            vm.usage?.let { u ->
                                withStyle(SpanStyle(color = if (u.percent > 85) AccentRed else MaterialTheme.colorScheme.onSurfaceVariant)) {
                                    append("  ·  КОНТЕКСТ ${u.percent}%")
                                }
                            }
                            if (session?.autoApprove == true) {
                                withStyle(SpanStyle(color = AccentAmber, fontWeight = FontWeight.Bold)) { append("  ·  АВТО") }
                            }
                            if (todosActive) {
                                withStyle(SpanStyle(color = AccentGreen)) { append("  ·  ЗАДАЧИ ${todos.count { it.isDone }}/${todos.size}") }
                            }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { showInfo = true },
                        )
                    }
                    IconButton(onClick = { vm.openExplorer(session?.locationDir ?: "") }) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = "Файлы проекта", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = {
                        val dir = session?.locationDir?.takeIf { it.isNotBlank() } ?: vm.settings.lastDirectory
                        vm.createSessionQuick(dir)
                    }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Новая сессия", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(23.dp))
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Меню сессии", tint = MaterialTheme.colorScheme.onSurface)
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            DropdownMenuItem(
                                text = { Text("MCP") },
                                leadingIcon = { Icon(Icons.Rounded.Extension, contentDescription = null) },
                                onClick = { showMenu = false; showMcp = true },
                            )
                            DropdownMenuItem(
                                text = { Text("Файлы проекта") },
                                leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                                onClick = { showMenu = false; vm.openExplorer(session?.locationDir ?: "") },
                            )
                            DropdownMenuItem(
                                text = { Text("Терминал") },
                                leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
                                onClick = { showMenu = false; vm.openTerminal(session?.locationDir ?: "") },
                            )
                            DropdownMenuItem(
                                text = { Text("Экспорт сессии") },
                                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                onClick = { showMenu = false; session?.let { vm.exportSession(it.id) } },
                            )
                            DropdownMenuItem(
                                text = { Text("Изменения сессии") },
                                leadingIcon = { Icon(Icons.Rounded.CallSplit, contentDescription = null) },
                                onClick = { showMenu = false; showDiff = true },
                            )
                            DropdownMenuItem(
                                text = { Text("Сжать инструменты") },
                                leadingIcon = { Icon(Icons.Rounded.Compress, contentDescription = null) },
                                onClick = { showMenu = false; vm.collapseAllChatNodes() },
                            )
                            DropdownMenuItem(
                                text = { Text(if (sessionId != null && vm.pinned.contains(sessionId)) "Открепить" else "Закрепить") },
                                leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                                onClick = { showMenu = false; sessionId?.let { vm.togglePin(it) } },
                            )
                            DropdownMenuItem(
                                text = { Text("Ответвление") },
                                leadingIcon = { Icon(Icons.Rounded.CallSplit, contentDescription = null) },
                                onClick = { showMenu = false; sessionId?.let { vm.forkSession(it) } },
                            )
                            DropdownMenuItem(
                                text = { Text("Сжать сессию") },
                                leadingIcon = { Icon(Icons.Rounded.Compress, contentDescription = null) },
                                onClick = { showMenu = false; sessionId?.let { vm.compactSession(it) } },
                            )
                            DropdownMenuItem(
                                text = { Text(if (session?.isArchived == true) "Из архива" else "В архив") },
                                leadingIcon = { Icon(Icons.Rounded.Archive, contentDescription = null) },
                                onClick = { showMenu = false; sessionId?.let { vm.setArchived(it, session?.isArchived != true) } },
                            )
                            DropdownMenuItem(
                                text = { Text("О сессии") },
                                leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                                onClick = { showMenu = false; showInfo = true },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropdownMenuItem(
                                text = { Text("Удалить сессию", color = AccentRed) },
                                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = AccentRed) },
                                onClick = { showMenu = false; deleteOpen = true },
                            )
                        }
                    }
                }
                // While the agent runs, a thin amber line under the header is the only extra chrome.
                if (running) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(2.dp),
                        color = AccentAmber,
                        trackColor = Color.Transparent,
                    )
                } else {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
        bottomBar = {
            ChatComposerPanel(
                vm = vm,
                session = session,
                sessionId = sessionId,
                running = running,
                bridge = composerBridge,
                rowsHolder = rowsHolder,
                showBackgroundTerminals = showBackgroundTerminals,
                onBeforeSend = { steering ->
                    if (!steering) {
                        pendingScrollToBottom = true
                        stickToBottom = true
                    }
                },
                onOpenAttachSheet = { showAttachSheet = true },
                onShowTodos = { showTodos = true },
                onShowBackgroundShells = { showBackgroundShells = true },
                onShowAgentPicker = { showAgentPicker = true },
                onShowModelPicker = { showModelPicker = true },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                // A vertical drag that actually moves the transcript releases auto-follow in the
                // input phase, before the streaming collector's next frame can scroll back down.
                .pointerInput(sessionId, listState) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var decided = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            if (!decided) {
                                val dx = change.position.x - down.position.x
                                val dy = change.position.y - down.position.y
                                if (abs(dy) > viewConfiguration.touchSlop && abs(dy) > abs(dx)) {
                                    decided = true
                                    // Finger down scrolls toward older rows, finger up toward the end.
                                    val canScroll = if (dy > 0) listState.canScrollBackward else listState.canScrollForward
                                    if (canScroll) latestOnUserScrollAway()
                                }
                            }
                        }
                    }
                },
        ) {
            ChatTranscriptContent(
                vm = vm,
                listState = listState,
                rowsCache = rowsCache,
                rowsHolder = rowsHolder,
                sessionModel = session?.model,
                sessionAgent = session?.agent,
                showReasoning = vm.showReasoning,
                autoExpandTools = vm.autoExpandTools,
                sessionRunning = running,
                onOpenTool = onOpenTool,
                onLink = onOpenLink,
                onReset = onResetRequest,
                onUserScroll = onUserScrollAway,
                onEditMessage = onEditMessage,
                onSaveAttachMessage = onSaveAttachMessage,
                onSubagentTaskTool = onSubagentTaskTool,
                onAttachBitmap = onAttachBitmap,
            )
                if (vm.loadingOlder) {
                    Box(
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                ChatDownButton(
                    listState = listState,
                    modifier = Modifier.align(Alignment.BottomEnd),
                    onClick = {
                        stickToBottom = true
                        scope.launch {
                            val count = rowsHolder.rows.size
                            if (count > 0) listState.animateScrollToItem(count - 1, Int.MAX_VALUE)
                        }
                    },
                )
            }
        }
    }

    // ---- sheets & dialogs --------------------------------------------------
    if (showAttachSheet) {
        ModalBottomSheet(onDismissRequest = { showAttachSheet = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 24.dp)) {
                MonoEyebrow("Прикрепить", modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 8.dp))
                AttachOption(
                    Icons.Rounded.Image,
                    "Фото из галереи",
                    if (vm.networkRemote) "Сожмём перед отправкой — экономия трафика" else "Оригинал без сжатия — локальная сеть",
                ) {
                    showAttachSheet = false
                    composerBridge.openImagePicker?.invoke()
                }
                AttachOption(Icons.Rounded.PhotoCamera, "Сделать фото", "Снимок с камеры — " + if (vm.networkRemote) "сожмём перед отправкой" else "оригинал без сжатия") {
                    showAttachSheet = false
                    composerBridge.takePhoto?.invoke()
                }
                AttachOption(Icons.Rounded.InsertDriveFile, "Файл", "Документ, архив, код — до 10 МБ") {
                    showAttachSheet = false
                    composerBridge.openFilePicker?.invoke()
                }
                AttachOption(Icons.Rounded.Compress, "Сжать сессию", "Команда /compact — освободить контекст") {
                    showAttachSheet = false
                    sessionId?.let { vm.compactSession(it) }
                }
            }
        }
    }
    if (showModelPicker) ModelPickerSheet(vm, onDismiss = { showModelPicker = false })
    if (showAgentPicker) AgentPickerSheet(vm, onDismiss = { showAgentPicker = false })
    if (showMcp && session != null) {
        McpSheet(vm, session, onDismiss = { showMcp = false; vm.closeMcp() })
    }
    if (showInfo && session != null) {
        SessionInfoSheet(vm, session, onDismiss = { showInfo = false }, onRename = { renameOpen = true }, onDelete = { deleteOpen = true }, onModel = { showModelPicker = true })
    }
    if (showTodos) TodosSheet(rowsHolder.todos, onDismiss = { showTodos = false })
    if (showBackgroundShells) BackgroundShellsSheet(vm, sessionId, onDismiss = { showBackgroundShells = false })
    if (showDiff && sessionId != null) SessionDiffSheet(vm, sessionId, onDismiss = { showDiff = false })
    resetTarget?.let { mid ->
        AlertDialog(
            onDismissRequest = { resetTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Сбросить до этого момента?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Сообщение и всё, что после него, будут удалены из истории сессии на сервере.")
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { resetRevertFiles = !resetRevertFiles },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Checkbox(
                            checked = resetRevertFiles,
                            onCheckedChange = { resetRevertFiles = it },
                            colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = AccentAmber),
                        )
                        Spacer(Modifier.width(4.dp))
                        Column {
                            Text("Отменить изменения файлов", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Вернуть файлы проекта к состоянию на этот момент", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val files = resetRevertFiles
                    resetTarget = null
                    vm.resetToMessage(mid, files)
                }) { Text("Сбросить", color = AccentRed) }
            },
            dismissButton = { TextButton(onClick = { resetTarget = null }) { Text("Отмена") } },
        )
    }
    revertTarget?.let { mid ->
        AlertDialog(
            onDismissRequest = { revertTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Отменить правки ответа?") },
            text = { Text("Изменения файлов, сделанные последним ответом агента, будут возвращены назад; сообщение и его шаги исчезнут из истории сессии.") },
            confirmButton = {
                TextButton(onClick = { revertTarget = null; vm.revertFromMessage(mid) }) {
                    Text("Отменить правки", color = AccentRed)
                }
            },
            dismissButton = { TextButton(onClick = { revertTarget = null }) { Text("Оставить") } },
        )
    }
    editMessage?.let { m ->
        var editText by remember(m.id) { mutableStateOf(m.text) }
        AlertDialog(
            onDismissRequest = { editMessage = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Изменить сообщение") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Старое сообщение и всё, что после него, будут отменены на сервере; вложения сохранятся.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = editText,
                        onValueChange = { editText = it },
                        textStyle = MaterialTheme.typography.bodyMedium,
                        shape = RoundedCornerShape(6.dp),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp, max = 220.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = m.id
                    val text = editText
                    editMessage = null
                    vm.editAndResend(id, text)
                }) { Text("Отправить", color = AccentAmber) }
            },
            dismissButton = { TextButton(onClick = { editMessage = null }) { Text("Отмена") } },
        )
    }
    saveAttachMessage?.let { m ->
        val files = m.files
        if (files.isNotEmpty()) {
            var idx by remember(m.id) { mutableStateOf(0) }
            val chosen = files.getOrNull(idx) ?: files[0]
            val safeName = (chosen.name ?: "file_${idx + 1}.bin").replace(Regex("[\\\\/:*?\"<>|]"), "_")
            var path by remember(m.id, idx) { mutableStateOf(safeName) }
            AlertDialog(
                onDismissRequest = { saveAttachMessage = null },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text("Сохранить в проект") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Папка проекта: " + (session?.locationDir?.ifBlank { null } ?: "не задана"),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (files.size > 1) {
                            Text("Вложение", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                files.forEachIndexed { i, f ->
                                    val on = i == idx
                                    Surface(
                                        onClick = { idx = i },
                                        shape = RoundedCornerShape(4.dp),
                                        color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                    ) {
                                        Text(
                                            (f.name ?: "файл ${i + 1}").take(18),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = path,
                            onValueChange = { path = it },
                            singleLine = true,
                            placeholder = { Text("assets/photo.jpg", style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono)) },
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                            shape = RoundedCornerShape(6.dp),
                            colors = fieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            "Путь относительно папки проекта; вложенные папки создаются автоматически.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = path.isNotBlank() && !session?.locationDir.isNullOrBlank(),
                        onClick = {
                            val dir = session?.locationDir ?: ""
                            val target = path.trim()
                            val b64 = chosen.data ?: ""
                            saveAttachMessage = null
                            vm.saveAttachmentToProject(dir, target, b64)
                        },
                    ) { Text("Сохранить", color = AccentAmber) }
                },
                dismissButton = { TextButton(onClick = { saveAttachMessage = null }) { Text("Отмена") } },
            )
        }
    }
    detailTool?.let { tool ->
        CompositionLocalProvider(LocalMarkdownImage provides { alt, url -> ChatImage(vm, alt, url) }) {
            ToolDetailSheet(
                tool = tool,
                onDismiss = { detailTool = null },
                onInterrupt = if (running) { { vm.stopCurrent() } } else null,
            )
        }
    }
    subagentTaskTool?.let { tool ->
        SubagentSheet(vm = vm, tool = tool, initialTab = "task", onDismiss = { subagentTaskTool = null })
    }
    if (renameOpen && session != null) {
        RenameSessionDialog(vm, session.id, session.title, onDismiss = { renameOpen = false })
    }
    if (deleteOpen && session != null) {
        AlertDialog(
            onDismissRequest = { deleteOpen = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Удалить сессию?") },
            text = { Text("«${session.displayTitle}» и вся её история будут удалены на сервере. Отменить это действие нельзя.") },
            confirmButton = { TextButton(onClick = { deleteOpen = false; vm.deleteSession(session.id) }) { Text("Удалить", color = AccentRed) } },
            dismissButton = { TextButton(onClick = { deleteOpen = false }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun AttachOption(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PermissionCard(req: PermissionRequestInfo, onReply: (String) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)) {
        Box(modifier = Modifier.width(3.dp).height(IntrinsicSize.Max).background(AccentAmber))
        Column(modifier = Modifier.weight(1f).padding(start = 11.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)) {
            Text("РАЗРЕШЕНИЕ · ${req.action.uppercase()}", style = MaterialTheme.typography.labelSmall, color = AccentAmber, fontWeight = FontWeight.Bold)
            if (!req.message.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(req.message ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            req.resources.forEach { res ->
                Spacer(Modifier.height(6.dp))
                Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = res,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(onClick = { onReply("once") }, shape = RoundedCornerShape(4.dp), color = AccentAmber, modifier = Modifier.weight(1f)) {
                    Box(modifier = Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                        Text("РАЗРЕШИТЬ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                Surface(onClick = { onReply("always") }, shape = RoundedCornerShape(4.dp), color = Color.Transparent, border = BorderStroke(1.dp, AccentAmber.copy(alpha = 0.6f)), modifier = Modifier.weight(1f)) {
                    Box(modifier = Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                        Text("ВСЕГДА", style = MaterialTheme.typography.labelSmall, color = AccentAmber, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                Surface(onClick = { onReply("reject") }, shape = RoundedCornerShape(4.dp), color = Color.Transparent, border = BorderStroke(1.dp, AccentRed.copy(alpha = 0.5f)), modifier = Modifier.weight(1f)) {
                    Box(modifier = Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                        Text("ОТКЛОНИТЬ", style = MaterialTheme.typography.labelSmall, color = AccentRed, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorBanner(text: String, onDismiss: () -> Unit) {
    var visible by remember(text) { mutableStateOf(true) }
    LaunchedEffect(text) {
        delay(5_000)
        visible = false
        onDismiss()
    }
    if (!visible) return
    Row(modifier = Modifier.fillMaxWidth().background(AccentRed.copy(alpha = 0.08f)), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.width(3.dp).height(40.dp).background(AccentRed))
        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AccentRed, modifier = Modifier.padding(start = 9.dp).size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = AccentRed, modifier = Modifier.weight(1f).padding(vertical = 8.dp), maxLines = 4, overflow = TextOverflow.Ellipsis)
        IconButton(onClick = { visible = false; onDismiss() }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = "Скрыть", tint = AccentRed, modifier = Modifier.size(15.dp))
        }
    }
}

private data class DecodedBitmap(val loading: Boolean, val bitmap: Bitmap?)

/** Decodes a base64 image off the main thread so chat images do not freeze scrolling. */
@Composable
private fun rememberDecodedBitmap(data: String?, maxSide: Int? = null): DecodedBitmap {
    val key = data ?: ""
    val cached = remember(key, maxSide) { cachedBase64Image(data, maxSide) }
    var state by remember(key, maxSide) { mutableStateOf(DecodedBitmap(cached == null, cached)) }
    LaunchedEffect(key, maxSide) {
        if (cached != null) return@LaunchedEffect
        state = DecodedBitmap(
            loading = false,
            bitmap = if (data.isNullOrBlank()) null else withContext(Dispatchers.Default) { decodeBase64ImageCached(data, maxSide) },
        )
    }
    return state
}

@Composable
private fun AttachmentChip(a: UiAttachment, onRemove: () -> Unit, onEdited: (UiAttachment) -> Unit = {}) {
    val isImage = a.mime.startsWith("image/")
    val decodedThumb = if (isImage) rememberDecodedBitmap(a.base64, maxSide = 220) else DecodedBitmap(false, null)
    val thumb = decodedThumb.bitmap
    if (isImage && decodedThumb.loading) {
        Box(modifier = Modifier.size(66.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh))
        return
    }
    if (isImage && thumb != null) {
        var preview by remember { mutableStateOf(false) }
        var editViewer by remember { mutableStateOf(false) }
        Box(
            modifier = Modifier
                .size(66.dp)
                .clip(RoundedCornerShape(5.dp))
                .clickable { preview = true },
        ) {
            Image(
                bitmap = thumb.asImageBitmap(),
                contentDescription = "Открыть изображение ${a.name}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .size(22.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xCC000000))
                    .clickable { onRemove() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Убрать", tint = Color.White, modifier = Modifier.size(13.dp))
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(2.dp)
                    .size(22.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xCC000000))
                    .clickable { editViewer = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = "Редактировать кистью", tint = AccentAmber, modifier = Modifier.size(13.dp))
            }
        }
        if (preview) {
            val full = rememberDecodedBitmap(a.base64).bitmap ?: thumb
            ImageViewerDialog(full, a.name, onDismiss = { preview = false })
        }
        if (editViewer) {
            val full = rememberDecodedBitmap(a.base64).bitmap ?: thumb
            ImageViewerDialog(
                bmp = full,
                title = a.name,
                onDismiss = { editViewer = false },
                onAttach = { edited -> onEdited(attachmentFromBitmap(a, edited)) },
                startEditing = true,
                closeOnAttach = true,
                attachLabel = "Применить правку",
            )
        }
        return
    }
    Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Row(modifier = Modifier.padding(start = 9.dp, end = 2.dp, top = 3.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (isImage) Icons.Rounded.Image else Icons.Rounded.InsertDriveFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(a.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp))
            IconButton(onClick = onRemove, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Убрать", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Message rendering
// ---------------------------------------------------------------------------

/**
 * The transcript is its own composable so streaming deltas (which replace `vm.messages`)
 * only recompose the list, not the top bar, composer and other ChatScreen state. Historical
 * rows are reused by [ChatRowsCache] and skipped by Compose while another turn streams.
 */
internal val LocalFastTextMeasurer = staticCompositionLocalOf<TextMeasurer?> { null }

private fun prefetchTextOnBackground(
    text: String,
    style: TextStyle,
    density: Density,
    fontResolver: androidx.compose.ui.text.font.FontFamily.Resolver,
    executor: java.util.concurrent.Executor,
) {
    if (text.isEmpty() || text.length > 20_000) return
    runCatching {
        executor.execute {
            runCatching {
                Snapshot.withMutableSnapshot {
                    ParagraphIntrinsics(
                        text = text,
                        style = style,
                        spanStyles = emptyList(),
                        placeholders = emptyList(),
                        density = density,
                        fontFamilyResolver = fontResolver,
                    ).maxIntrinsicWidth
                }
            }
        }
    }
}

/**
 * Text drawn from a shared [TextMeasurer] LRU cache. Re-entering a scrolled-out row then
 * reuses its measured paragraph instead of creating a new StaticLayout on the main thread.
 * While a row is only being prefetched ahead of the viewport, its word layout is warmed
 * on the background text-measurement executor.
 */
@Composable
internal fun CachedText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val measurer = LocalFastTextMeasurer.current
    if (measurer == null) {
        Text(text = text, modifier = modifier, style = style, color = color)
        return
    }
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val executor = LocalBackgroundTextMeasurementExecutor.current
    val fontResolver = LocalFontFamilyResolver.current
    val holder = remember { arrayOfNulls<TextLayoutResult>(1) }
    val prefetched = remember(text, style, color, density, direction, executor) { BooleanArray(1) }
    val fullStyle = remember(style, color) { style.copy(color = color) }
    SideEffect {
        if (!prefetched[0] && executor != null) {
            prefetched[0] = true
            prefetchTextOnBackground(text, fullStyle, density, fontResolver, executor)
        }
    }
    val drawModifier = modifier
        .semantics { this.text = AnnotatedString(text) }
        .drawBehind { holder[0]?.let { drawText(it) } }
    Layout(modifier = drawModifier, content = {}) { _, constraints ->
        val result = measurer.measure(
            text = text,
            style = fullStyle,
            overflow = TextOverflow.Ellipsis,
            softWrap = true,
            constraints = constraints,
            layoutDirection = direction,
            density = density,
        )
        holder[0] = result
        layout(
            result.size.width.coerceIn(constraints.minWidth, constraints.maxWidth),
            result.size.height.coerceIn(constraints.minHeight, constraints.maxHeight),
        ) {}
    }
}

@Composable
internal fun CachedAnnotatedText(
    text: AnnotatedString,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val measurer = LocalFastTextMeasurer.current
    if (measurer == null) {
        Text(text = text, modifier = modifier, style = style, color = color)
        return
    }
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val executor = LocalBackgroundTextMeasurementExecutor.current
    val fontResolver = LocalFontFamilyResolver.current
    val holder = remember { arrayOfNulls<TextLayoutResult>(1) }
    val prefetched = remember(text, style, color, density, direction, executor) { BooleanArray(1) }
    val fullStyle = remember(style, color) { style.copy(color = color) }
    SideEffect {
        if (!prefetched[0] && executor != null) {
            prefetched[0] = true
            prefetchTextOnBackground(text.text, fullStyle, density, fontResolver, executor)
        }
    }
    val drawModifier = modifier
        .semantics { this.text = text }
        .drawBehind { holder[0]?.let { drawText(it) } }
    Layout(modifier = drawModifier, content = {}) { _, constraints ->
        val result = measurer.measure(
            text = text,
            style = fullStyle,
            overflow = TextOverflow.Ellipsis,
            softWrap = true,
            constraints = constraints,
            layoutDirection = direction,
            density = density,
        )
        holder[0] = result
        layout(
            result.size.width.coerceIn(constraints.minWidth, constraints.maxWidth),
            result.size.height.coerceIn(constraints.minHeight, constraints.maxHeight),
        ) {}
    }
}

/** Floating "scroll to bottom" button; reads layoutInfo in its own scope so scroll frames never recompose the transcript. */
@Composable
private fun ChatDownButton(
    listState: androidx.compose.foundation.lazy.LazyListState,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val atBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            info.totalItemsCount == 0 || (last != null && last.index == info.totalItemsCount - 1 &&
                last.offset + last.size <= info.viewportEndOffset + 4)
        }
    }
    if (!atBottom) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = modifier.padding(end = 14.dp, bottom = 14.dp),
        ) {
            Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.ExpandMore, contentDescription = "Вниз", tint = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun ChatTranscriptContent(
    vm: AppViewModel,
    listState: androidx.compose.foundation.lazy.LazyListState,
    rowsCache: ChatRowsCache,
    rowsHolder: ChatRowsHolder,
    sessionModel: pro.opencode.mobile.data.ModelRef?,
    sessionAgent: String?,
    showReasoning: Boolean,
    autoExpandTools: Boolean,
    sessionRunning: Boolean,
    onOpenTool: (ContentPart.Tool) -> Unit,
    onLink: (String) -> Unit,
    onReset: (String) -> Unit,
    onUserScroll: () -> Unit,
    onEditMessage: (UiMessage) -> Unit,
    onSaveAttachMessage: (UiMessage) -> Unit,
    onSubagentTaskTool: (ContentPart.Tool) -> Unit,
    onAttachBitmap: (Bitmap) -> Unit,
) {
    val messages = vm.messages
    val rows = rowsCache.build(messages)
    val todos = rowsCache.todos(messages)
    SideEffect {
        if (rowsHolder.rows !== rows) {
            rowsHolder.rows = rows
            rowsHolder.version++
        }
        if (rowsHolder.todos != todos) rowsHolder.todos = todos
    }
    if (vm.messagesLoading && messages.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            Spacer(Modifier.height(10.dp))
            Text("ЗАГРУЖАЕМ СООБЩЕНИЯ…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else if (messages.isEmpty()) {
        val session = vm.currentSession
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("OC_", style = MaterialTheme.typography.headlineMedium.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            Text("Начните диалог", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            Text(
                "Агент увидит проект «${session?.let { vm.projectNameFor(it) } ?: ""}». Модель и агента можно сменить в поле ввода ниже.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    } else {
        val baseDensity = LocalDensity.current
        val rowKeys = remember(rows) { uniqueChatRowKeys(rows) }
        val textMeasurer = rememberTextMeasurer(cacheSize = 160)
        CompositionLocalProvider(
            LocalDensity provides Density(baseDensity.density, baseDensity.fontScale * vm.chatFontScale),
            LocalFastTextMeasurer provides textMeasurer,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                itemsIndexed(
                    rows,
                    key = { index, _ -> rowKeys.getOrElse(index) { "row_$index" } },
                    contentType = { _, row ->
                        when (row) {
                            is ChatRow.UserRow -> 0
                            is ChatRow.AssistantTurn -> 1
                            is ChatRow.SubagentResultRow -> 2
                            is ChatRow.ShellResultRow -> 3
                            is ChatRow.OtherRow -> 4
                        }
                    },
                ) { index, row ->
                    ChatRowItem(
                        row = row,
                        index = index,
                        lastIndex = rows.lastIndex,
                        vm = vm,
                        sessionModel = sessionModel,
                        sessionAgent = sessionAgent,
                        showReasoning = showReasoning,
                        autoExpandTools = autoExpandTools,
                        sessionRunning = sessionRunning,
                        onOpenTool = onOpenTool,
                        onLink = onLink,
                        onReset = onReset,
                        onUserScroll = onUserScroll,
                        onEditMessage = onEditMessage,
                        onSaveAttachMessage = onSaveAttachMessage,
                        onSubagentTaskTool = onSubagentTaskTool,
                        onAttachBitmap = onAttachBitmap,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatRowItem(
    row: ChatRow,
    index: Int,
    lastIndex: Int,
    vm: AppViewModel,
    sessionModel: pro.opencode.mobile.data.ModelRef?,
    sessionAgent: String?,
    showReasoning: Boolean,
    autoExpandTools: Boolean,
    sessionRunning: Boolean,
    onOpenTool: (ContentPart.Tool) -> Unit,
    onLink: (String) -> Unit,
    onReset: (String) -> Unit,
    onUserScroll: () -> Unit,
    onEditMessage: (UiMessage) -> Unit,
    onSaveAttachMessage: (UiMessage) -> Unit,
    onSubagentTaskTool: (ContentPart.Tool) -> Unit,
    onAttachBitmap: (Bitmap) -> Unit,
) {
    when (row) {
        is ChatRow.UserRow -> {
            val msg = row.msg
            val onRetry = remember(msg) { { vm.retryMessage(msg) } }
            val onDismissFailed = remember(msg) { { vm.dismissFailedMessage(msg.id) } }
            val onEdit = remember(msg) { { onEditMessage(msg) } }
            val onRepeat = remember(msg) { { vm.resendMessage(msg) } }
            val onSave = remember(msg) { { onSaveAttachMessage(msg) } }
            val onResetClick = remember(msg) { { onReset(msg.id) } }
            val onSpeak = remember(msg) { { vm.toggleSpeak(msg.text, msg.id) } }
            UserMessage(
                msg = msg,
                onRetry = onRetry,
                onDismissFailed = onDismissFailed,
                onEdit = onEdit,
                onRepeat = onRepeat,
                onSaveToProject = onSave,
                onReset = onResetClick,
                onAttachImage = onAttachBitmap,
                onSpeak = onSpeak,
                speaking = vm.speakingId == msg.id,
                onLink = onLink,
            )
        }
        is ChatRow.SubagentResultRow -> {
            val res = remember(row.msg.text) { parseBackgroundResult(row.msg.text) }
            if (res != null) {
                val sid = res.sessionID ?: row.msg.childSessionID
                val st = res.state?.lowercase()
                val statsStateRunning = st == "running" || st == "pending" || st == "in_progress"
                LaunchedEffect(sid, st) {
                    if (sid != null) {
                        if (statsStateRunning) {
                            if (vm.appInForeground) vm.ensureSubagentStats(sid, refresh = true)
                        } else {
                            vm.ensureSubagentStats(sid, refresh = false)
                        }
                        while (statsStateRunning) {
                            delay(5000)
                            if (vm.appInForeground) vm.ensureSubagentStats(sid, refresh = true)
                        }
                    }
                }
                SubagentResultCard(
                    result = res,
                    stats = sid?.let { vm.subagentStats[it] },
                    childActive = sid?.let { it in vm.activeSessions },
                    hasSessionId = sid != null,
                    onLongClick = {
                        onSubagentTaskTool(findSubagentToolForResult(vm.messages, res, row.msg))
                    },
                    onClick = {
                        val parent = vm.currentSession
                        if (sid != null) {
                            val hint = parent?.copy(
                                id = sid,
                                title = res.description?.takeIf { it.isNotBlank() }
                                    ?: res.agent?.let { "$it: субагент" }
                                    ?: "Субагент",
                                parentID = parent.id,
                                agent = res.agent ?: parent.agent,
                            )
                            vm.openSubagentSession(sid, hint)
                        } else {
                            vm.openSubagentResult(res, parent)
                        }
                    },
                )
            } else {
                UserMessage(
                    row.msg,
                    onAttachImage = onAttachBitmap,
                    onSpeak = { vm.toggleSpeak(row.msg.text, row.msg.id) },
                    speaking = vm.speakingId == row.msg.id,
                    onLink = onLink,
                )
            }
        }
        is ChatRow.ShellResultRow -> {
            val res = remember(row.msg.text) { parseBackgroundResult(row.msg.text) }
            if (res != null) BackgroundShellCard(res) else OtherMessage(row.msg, vm)
        }
        is ChatRow.AssistantTurn -> AssistantTurn(
            turn = row.messages,
            runtime = row.runtime,
            vm = vm,
            sessionModel = sessionModel,
            sessionAgent = sessionAgent,
            showReasoning = showReasoning,
            autoExpandTools = autoExpandTools,
            isLastTurn = index == lastIndex,
            sessionRunning = sessionRunning,
            onOpenTool = onOpenTool,
            onLink = onLink,
            onReset = onReset,
            onUserScroll = onUserScroll,
        )
        is ChatRow.OtherRow -> OtherMessage(row.msg, vm)
    }
}

/** User turn as a document paragraph marked by an amber rule, not a chat bubble. */
@Composable
private fun UserMessage(
    msg: UiMessage,
    onRetry: () -> Unit = {},
    onDismissFailed: () -> Unit = {},
    onEdit: () -> Unit = {},
    onRepeat: () -> Unit = {},
    onSaveToProject: () -> Unit = {},
    onReset: () -> Unit = {},
    onAttachImage: ((Bitmap) -> Unit)? = null,
    onSpeak: () -> Unit = {},
    speaking: Boolean = false,
    onLink: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var msgMenu by remember(msg.id) { mutableStateOf(false) }
    var menuOffset by remember { mutableStateOf(DpOffset.Zero) }
    var selectable by remember(msg.id) { mutableStateOf(false) }
    val serverMsg = !msg.id.startsWith("local_") && msg.localError == null
    val lineColor = if (msg.localError != null) AccentRed else MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(msg.id, selectable) {
                if (!selectable) {
                    detectTapGestures(onLongPress = { pos ->
                        menuOffset = with(density) { DpOffset(pos.x.toDp(), pos.y.toDp()) }
                        msgMenu = true
                    })
                }
            },
    ) {
        // The amber rule is drawn behind the column, so it ends exactly where the message ends.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(color = lineColor, topLeft = Offset.Zero, size = Size(2.dp.toPx(), size.height))
                }
                .padding(start = 13.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ВЫ · ${formatClock(msg.created)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                if (msg.localError != null) {
                    Spacer(Modifier.width(8.dp))
                    Text("НЕ ОТПРАВЛЕНО", style = MaterialTheme.typography.labelSmall, color = AccentRed, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.weight(1f))
                if (msg.text.isNotBlank()) {
                    Icon(
                        Icons.Rounded.Share, contentDescription = "Поделиться",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp).clickable { shareText(context, msg.text) },
                    )
                    Spacer(Modifier.width(12.dp))
                    Icon(
                        Icons.Rounded.ContentCopy, contentDescription = "Скопировать",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp).clickable { copyText(context, msg.text) },
                    )
                }
                if (serverMsg || msg.files.isNotEmpty()) {
                    Spacer(Modifier.width(12.dp))
                    Icon(
                        Icons.Rounded.MoreVert, contentDescription = "Действия с сообщением",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp).clickable {
                            menuOffset = DpOffset.Zero
                            msgMenu = true
                        },
                    )
                }
            }
            val imageFiles = msg.files.filter { isImageAttachment(it) }
            val otherFiles = msg.files.filter { !isImageAttachment(it) }
            if (imageFiles.isNotEmpty()) {
                var viewerFile by remember(msg.id) { mutableStateOf<AttachmentInfo?>(null) }
                if (imageFiles.size == 1) {
                    val f = imageFiles[0]
                    val decoded = rememberDecodedBitmap(f.data, maxSide = 960)
                    val bmp = decoded.bitmap
                    when {
                        decoded.loading -> Box(
                            modifier = Modifier
                                .widthIn(max = 240.dp)
                                .height(160.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        )
                        bmp != null -> {
                            val ratio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1)).coerceIn(0.3f, 3.5f)
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = f.name ?: "Изображение",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .widthIn(max = 240.dp)
                                    .heightIn(max = 280.dp)
                                    .aspectRatio(ratio)
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { viewerFile = f },
                            )
                        }
                        else -> AttachmentView(f)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        imageFiles.chunked(3).forEach { rowItems ->
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                rowItems.forEach { f ->
                                    val decoded = rememberDecodedBitmap(f.data, maxSide = 512)
                                    val bmp = decoded.bitmap
                                    when {
                                        decoded.loading -> Box(
                                            modifier = Modifier
                                                .size(96.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                        )
                                        bmp != null -> Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = f.name ?: "Изображение",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(96.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .clickable { viewerFile = f },
                                        )
                                        else -> AttachmentView(f)
                                    }
                                }
                            }
                        }
                    }
                }
                viewerFile?.let { f ->
                    // Fullscreen shows the full-resolution image, not the thumbnail.
                    val full = rememberDecodedBitmap(f.data).bitmap
                    if (full != null) ImageViewerDialog(full, f.name ?: "", onDismiss = { viewerFile = null }, onAttach = onAttachImage)
                }
            }
            otherFiles.forEach { f -> AttachmentView(f) }
            if (msg.text.isNotBlank()) {
                if (selectable) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("ВЫДЕЛЕНИЕ ТЕКСТА", style = MaterialTheme.typography.labelSmall, color = AccentAmber, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text(
                            "ГОТОВО",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { selectable = false }.padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                }
                MarkdownText(
                    text = msg.text,
                    onLink = onLink,
                    color = MaterialTheme.colorScheme.onSurface,
                    selectable = selectable,
                    streaming = false,
                    highlightImages = true,
                )
            }
            if (msg.localError != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(AccentRed.copy(alpha = 0.10f)).padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AccentRed, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(msg.localError, style = MaterialTheme.typography.bodySmall, color = AccentRed, modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = onRetry) { Text("Повторить", style = MaterialTheme.typography.labelMedium, color = AccentAmber, fontWeight = FontWeight.SemiBold) }
                    TextButton(onClick = onDismissFailed) { Text("Убрать", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
        DropdownMenu(
            expanded = msgMenu,
            onDismissRequest = { msgMenu = false },
            offset = menuOffset,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            if (msg.text.isNotBlank()) {
                DropdownMenuItem(
                    text = { Text("Копировать") },
                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(17.dp)) },
                    onClick = { msgMenu = false; copyText(context, msg.text) },
                )
                DropdownMenuItem(
                    text = { Text("Поделиться") },
                    leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(17.dp)) },
                    onClick = { msgMenu = false; shareText(context, msg.text) },
                )
                DropdownMenuItem(
                    text = { Text(if (speaking) "Остановить озвучку" else "Озвучить") },
                    leadingIcon = {
                        Icon(
                            if (speaking) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                    },
                    onClick = { msgMenu = false; onSpeak() },
                )
                DropdownMenuItem(
                    text = { Text(if (selectable) "Завершить выделение" else "Выделить текст") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(17.dp)) },
                    onClick = { msgMenu = false; selectable = !selectable },
                )
            }
            if (serverMsg && msg.text.isNotBlank()) {
                DropdownMenuItem(
                    text = { Text("Изменить") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(17.dp)) },
                    onClick = { msgMenu = false; onEdit() },
                )
                DropdownMenuItem(
                    text = { Text("Повторить") },
                    leadingIcon = { Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(17.dp)) },
                    onClick = { msgMenu = false; onRepeat() },
                )
            }
            if (msg.files.isNotEmpty()) {
                DropdownMenuItem(
                    text = { Text("Сохранить вложение в проект") },
                    leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(17.dp)) },
                    onClick = { msgMenu = false; onSaveToProject() },
                )
            }
            if (serverMsg) {
                DropdownMenuItem(
                    text = { Text("Сбросить до этого момента", color = AccentAmber) },
                    leadingIcon = { Icon(Icons.Rounded.Undo, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(17.dp)) },
                    onClick = { msgMenu = false; onReset() },
                )
            }
        }
    }
}

/** Share plain text via the system share sheet. */
private fun shareText(context: Context, text: String) {
    runCatching {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, "Поделиться").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/**
 * Agent form: a question with typed fields (string/number/integer/boolean/multiselect).
 * The answer is sent as `{fieldKey: value}` via the form reply endpoint.
 */
@Composable
private fun FormCard(form: FormInfo, onReply: (JSONObject) -> Unit, onCancel: () -> Unit) {
    val visible = remember(form.id, form.fields) { form.fields.filter { !it.hidden } }
    val state = remember(form.id) { mutableStateMapOf<String, Any?>() }
    var error by remember(form.id) { mutableStateOf<String?>(null) }
    var step by remember(form.id) { mutableStateOf(0) }
    val safeStep = if (visible.isEmpty()) 0 else step.coerceIn(0, visible.lastIndex)
    val scroll = rememberScrollState()
    LaunchedEffect(form.id, safeStep) { scroll.scrollTo(0) }

    fun valueOf(f: FormField): Any? = state[f.key] ?: when (f.type) {
        "boolean" -> f.defaultBool
        "multiselect" -> f.defaultList
        else -> f.defaultText.ifBlank { null }
    }
    fun isEmpty(v: Any?): Boolean = v == null || (v is String && v.isBlank()) || (v is List<*> && v.isEmpty())
    fun submit() {
        val missingIdx = visible.indexOfFirst { f -> f.required && isEmpty(valueOf(f)) }
        if (missingIdx >= 0) {
            error = "Заполните: ${visible[missingIdx].title}"
            step = missingIdx
            return
        }
        val answer = JSONObject()
        visible.forEach { f ->
            val v = valueOf(f)
            if (!isEmpty(v)) answer.put(f.key, v)
        }
        error = null
        onReply(answer)
    }

    Row(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)) {
        Box(modifier = Modifier.width(3.dp).height(IntrinsicSize.Max).background(AccentAmber))
        Column(modifier = Modifier.weight(1f).padding(start = 11.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.HelpOutline, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("ВОПРОС АГЕНТА", style = MaterialTheme.typography.labelSmall, color = AccentAmber, fontWeight = FontWeight.Bold)
                if (visible.size > 1) {
                    Spacer(Modifier.width(8.dp))
                    Text("${safeStep + 1}/${visible.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.weight(1f))
                Text("Отмена", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.clickable { onCancel() })
            }
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (safeStep == 0 && form.title.isNotBlank()) {
                    Text(form.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                }
                val f = visible.getOrNull(safeStep)
                if (f != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(f.title + if (f.required) " *" else "", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                        if (f.description.isNotBlank()) {
                            Text(f.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        when (f.type) {
                            "boolean" -> {
                                val cur = valueOf(f) as? Boolean ?: false
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { state[f.key] = !cur }) {
                                    Box(
                                        modifier = Modifier.size(20.dp).clip(RoundedCornerShape(4.dp))
                                            .background(if (cur) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest)
                                            .border(1.dp, if (cur) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (cur) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(15.dp))
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (cur) "Да" else "Нет", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            "multiselect" -> {
                                val selected: List<String> = when (val raw = state[f.key] ?: f.defaultList) {
                                    is List<*> -> raw.filterIsInstance<String>()
                                    is Set<*> -> raw.filterIsInstance<String>()
                                    else -> emptyList()
                                }
                                val sel = selected.toSet()
                                f.options.chunked(2).forEach { rowOpts ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                        rowOpts.forEach { op ->
                                            val on = op.value in sel
                                            Surface(
                                                onClick = { state[f.key] = if (on) selected - op.value else selected + op.value },
                                                shape = RoundedCornerShape(4.dp),
                                                color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                border = BorderStroke(1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                                    Text(op.label, style = MaterialTheme.typography.labelMedium, color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                    if (op.description.isNotBlank()) {
                                                        Text(op.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    }
                                                }
                                            }
                                        }
                                        if (rowOpts.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                                if (f.custom) {
                                    var draft by remember(form.id, f.key) { mutableStateOf("") }
                                    val extras = selected.filter { v -> f.options.none { it.value == v } }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedTextField(
                                            value = draft,
                                            onValueChange = { draft = it },
                                            singleLine = true,
                                            placeholder = { Text("Свой вариант", style = MaterialTheme.typography.bodySmall) },
                                            textStyle = MaterialTheme.typography.bodySmall,
                                            shape = RoundedCornerShape(6.dp),
                                            colors = fieldColors(),
                                            modifier = Modifier.weight(1f),
                                        )
                                        Surface(
                                            onClick = {
                                                val v = draft.trim()
                                                if (v.isNotEmpty() && v !in selected) {
                                                    state[f.key] = selected + v
                                                    draft = ""
                                                }
                                            },
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (draft.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        ) {
                                            Text(
                                                "Добавить",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (draft.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            )
                                        }
                                    }
                                    extras.forEach { v ->
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                            Text(v, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                            Text(
                                                "Убрать",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { state[f.key] = selected - v }.padding(horizontal = 6.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            else -> {
                                if (f.options.isNotEmpty() && f.type == "string") {
                                    // string with options behaves like a single choice; `custom` also allows typing an own answer
                                    val current = state[f.key] as? String ?: f.defaultText
                                    f.options.forEach { op ->
                                        val on = current == op.value
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).clickable { state[f.key] = op.value }
                                                .background(if (on) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else Color.Transparent)
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier.size(15.dp).clip(RoundedCornerShape(50))
                                                    .border(1.5.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(50)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (on) Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary))
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Column {
                                                Text(op.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                                if (op.description.isNotBlank()) Text(op.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                    if (f.custom) {
                                        val customText = if (f.options.none { it.value == current }) current else ""
                                        val customOn = customText.isNotBlank()
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(if (customOn) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else Color.Transparent)
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier.size(15.dp).clip(RoundedCornerShape(50))
                                                    .border(1.5.dp, if (customOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(50)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (customOn) Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary))
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            OutlinedTextField(
                                                value = customText,
                                                onValueChange = { state[f.key] = it },
                                                singleLine = true,
                                                placeholder = { Text("Свой вариант", style = MaterialTheme.typography.bodySmall) },
                                                textStyle = MaterialTheme.typography.bodySmall,
                                                shape = RoundedCornerShape(6.dp),
                                                colors = fieldColors(),
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                } else {
                                    val cur = state[f.key] as? String ?: f.defaultText
                                    OutlinedTextField(
                                        value = cur,
                                        onValueChange = { state[f.key] = it },
                                        singleLine = true,
                                        placeholder = f.placeholder?.let { ph -> { Text(ph, style = MaterialTheme.typography.bodySmall) } },
                                        textStyle = MaterialTheme.typography.bodySmall,
                                        shape = RoundedCornerShape(6.dp),
                                        colors = fieldColors(),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (error != null) Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed)
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (safeStep > 0) {
                    Surface(
                        onClick = { error = null; step = safeStep - 1 },
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Text("Назад", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                if (safeStep < visible.lastIndex) {
                    val curField = visible[safeStep]
                    Surface(
                        onClick = {
                            if (curField.required && isEmpty(valueOf(curField))) {
                                error = "Заполните: ${curField.title}"
                            } else {
                                error = null
                                step = safeStep + 1
                            }
                        },
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Text("Далее", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                } else {
                    Surface(
                        onClick = { submit() },
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Text("Ответить", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
            }
        }
    }
}

/** Messages waiting in the session queue (inbox): steer now or remove. */
@Composable
private fun InboxBlock(items: List<InboxItem>, onSteer: (InboxItem) -> Unit, onDelete: (InboxItem) -> Unit) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, AccentAmber.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Text(
                "В ОЧЕРЕДИ · ${items.size}",
                style = MaterialTheme.typography.labelSmall,
                color = AccentAmber,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 10.dp, top = 7.dp, bottom = 2.dp),
            )
            items.forEach { it ->
                val bg = remember(it.text) { parseBackgroundResult(it.text) }
                val displayText = when {
                    bg == null -> it.text
                    bg.kind.equals("shell", true) -> {
                        val cmd = bg.command?.lineSequence()?.firstOrNull()?.trim().orEmpty().ifBlank { "shell" }
                        val state = bg.state?.takeIf { s -> s.isNotBlank() }?.let { s -> " · $s" }.orEmpty()
                        "Терминал · $cmd$state"
                    }
                    bg.kind.equals("subagent", true) -> "Субагент · " + (bg.description?.takeIf { d -> d.isNotBlank() } ?: bg.agent ?: "результат")
                    else -> bg.body.lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { bg.description.orEmpty() }.ifBlank { it.text }
                }
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (it.delivery == "steer") "СЕЙЧАС" else "ЖДЁТ",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (it.delivery == "steer") AccentAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = displayText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (it.delivery != "steer") {
                        Text(
                            "Отправить",
                            style = MaterialTheme.typography.labelSmall,
                            color = AccentAmber,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 8.dp).clickable { onSteer(it) },
                        )
                    }
                    Icon(
                        Icons.Rounded.Close, contentDescription = "Убрать из очереди",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 10.dp).size(15.dp).clickable { onDelete(it) },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun AttachmentView(f: AttachmentInfo) {
    if (isImageAttachment(f)) {
        val decoded = rememberDecodedBitmap(f.data)
        val bmp = decoded.bitmap
        if (decoded.loading) {
            Box(
                modifier = Modifier
                    .widthIn(max = 240.dp)
                    .height(120.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            )
            return
        }
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = f.name ?: "Изображение",
                contentScale = ContentScale.Crop,
                modifier = Modifier.widthIn(max = 240.dp).heightIn(max = 220.dp).clip(RoundedCornerShape(4.dp)),
            )
            return
        }
    }
    Row(
        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.InsertDriveFile, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(f.name ?: "Файл", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp))
    }
}

private fun isImageAttachment(f: AttachmentInfo): Boolean {
    val mime = f.mime?.lowercase().orEmpty()
    if (mime.startsWith("image/")) return true
    val name = f.name?.lowercase().orEmpty()
    return f.data != null && (name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".webp") || name.endsWith(".gif") || name.endsWith(".bmp"))
}

/**
 * Full-screen image viewer opened by tapping any picture in chat.
 * Pinch to zoom / drag to pan, save to gallery, share, attach to the chat composer,
 * or open the marker editor (freehand annotations with colour and undo).
 */
@Composable
internal fun ImageViewerDialog(
    bmp: Bitmap,
    title: String,
    loading: Boolean = false,
    onDismiss: () -> Unit,
    onAttach: ((Bitmap) -> Unit)? = null,
    startEditing: Boolean = false,
    closeOnAttach: Boolean = false,
    attachLabel: String = "Отправить в чат",
) {
    val context = LocalContext.current
    var img by remember { mutableStateOf(bmp) }
    var edited by remember { mutableStateOf(false) }
    LaunchedEffect(bmp) { if (!edited) img = bmp }
    var editing by remember { mutableStateOf(startEditing) }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var strokes by remember { mutableStateOf<List<MarkerStroke>>(emptyList()) }
    var liveStroke by remember { mutableStateOf<MarkerStroke?>(null) }
    var markerColor by remember { mutableStateOf(Color(0xFFFFB000)) }
    var widthFrac by remember { mutableStateOf(0.010f) }

    fun toast(msg: String) {
        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
    }
    fun finishEditing(apply: Boolean): Bitmap? {
        var result: Bitmap? = null
        if (apply && strokes.isNotEmpty()) {
            result = renderAnnotatedBitmap(img, strokes)
            img = result
            edited = true
        }
        strokes = emptyList()
        liveStroke = null
        editing = false
        scale = 1f
        offset = Offset.Zero
        return result
    }

    Dialog(
        onDismissRequest = { if (editing) finishEditing(false) else onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // Black fills the whole screen (including behind system bars). Controls live in a
        // regular Column flow inside the safe-drawing area: the image takes the remaining
        // height and the toolbars sit below it, so they can never be pushed off-screen.
        Box(modifier = Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.safeDrawing)) {
            if (!editing) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (scale > 1.02f) {
                            Text(
                                text = String.format(java.util.Locale.US, "%.1f×", scale),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(start = 10.dp)
                                    .clip(RoundedCornerShape(4.dp)).background(Color(0x99000000)).padding(horizontal = 7.dp, vertical = 4.dp)
                                    .clickable { scale = 1f; offset = Offset.Zero },
                            )
                        } else {
                            Spacer(Modifier.width(8.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = Color.White)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clipToBounds()
                            .pointerInput(img, editing) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val next = (scale * zoom).coerceIn(1f, 8f)
                                    scale = next
                                    offset = if (next <= 1.01f) Offset.Zero else offset + pan
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            bitmap = img.asImageBitmap(),
                            contentDescription = title.ifBlank { "Изображение" },
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = offset.x
                                    translationY = offset.y
                                },
                        )
                        if (loading) {
                            Row(
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)
                                    .clip(RoundedCornerShape(6.dp)).background(Color(0xCC101113)).padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.6.dp, color = AccentAmber)
                                Spacer(Modifier.width(8.dp))
                                Text("Загрузка полного изображения…", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }
                    }
                    // Bottom action bar: edit marker, save, share, attach to chat.
                    // Extra bottom margin keeps the tools visible above gesture bars even when
                    // dialog windows do not report system insets (common on Android 11–15).
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 56.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xDD101113),
                        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { editing = true; scale = 1f; offset = Offset.Zero }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Изменить", tint = Color.White)
                            }
                            IconButton(onClick = {
                                val uri = saveBitmapToGallery(context, img, "opencode_${System.currentTimeMillis()}.jpg")
                                toast(if (uri != null) "Сохранено в галерею" else "Не удалось сохранить")
                            }) {
                                Icon(Icons.Rounded.Download, contentDescription = "Скачать", tint = Color.White)
                            }
                            IconButton(onClick = { shareBitmap(context, img, title = title.ifBlank { "Изображение" }) }) {
                                Icon(Icons.Rounded.Share, contentDescription = "Поделиться", tint = Color.White)
                            }
                            if (onAttach != null) {
                                IconButton(onClick = {
                                    onAttach(img)
                                    if (closeOnAttach) onDismiss() else toast("Изображение добавлено в поле ввода")
                                }) {
                                    Icon(Icons.Rounded.Send, contentDescription = attachLabel, tint = AccentAmber)
                                }
                            }
                        }
                    }
                }
            } else {
                // Marker editor: image fitted in the available area, freehand strokes in normalized coords.
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { finishEditing(false) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Отменить изменения", tint = Color.White)
                        }
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "МАРКЕР ПОВЕРХ ФОТО",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.7f),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp)) {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val cw = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                            val ch = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                            val fit = minOf(cw / img.width.coerceAtLeast(1), ch / img.height.coerceAtLeast(1))
                            val dw = img.width * fit
                            val dh = img.height * fit
                            val left = (cw - dw) / 2f
                            val top = (ch - dh) / 2f
                            fun norm(pos: Offset): Pair<Float, Float> =
                                ((pos.x - left) / dw).coerceIn(0f, 1f) to ((pos.y - top) / dh).coerceIn(0f, 1f)
                            Image(
                                bitmap = img.asImageBitmap(),
                                contentDescription = title.ifBlank { "Изображение" },
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(img, markerColor, widthFrac) {
                                        detectDragGestures(
                                            onDragStart = { pos ->
                                                liveStroke = MarkerStroke(markerColor.toArgb(), widthFrac, listOf(norm(pos)))
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                val cur = liveStroke ?: return@detectDragGestures
                                                liveStroke = cur.copy(points = cur.points + norm(change.position))
                                            },
                                            onDragEnd = {
                                                liveStroke?.let { s -> if (s.points.isNotEmpty()) strokes = strokes + s }
                                                liveStroke = null
                                            },
                                            onDragCancel = { liveStroke = null },
                                        )
                                    },
                            ) {
                                fun drawStroke(s: MarkerStroke) {
                                    if (s.points.isEmpty()) return
                                    val c = Color(s.colorArgb)
                                    val w = (s.widthFraction * dw).coerceAtLeast(2f)
                                    if (s.points.size == 1) {
                                        val (nx, ny) = s.points[0]
                                        drawCircle(c, radius = w / 2f, center = Offset(left + nx * dw, top + ny * dh))
                                        return
                                    }
                                    val path = Path()
                                    val p0 = s.points[0]
                                    path.moveTo(left + p0.first * dw, top + p0.second * dh)
                                    for (i in 1 until s.points.size) {
                                        val p = s.points[i]
                                        path.lineTo(left + p.first * dw, top + p.second * dh)
                                    }
                                    drawPath(path, color = c, style = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                }
                                strokes.forEach(::drawStroke)
                                liveStroke?.let(::drawStroke)
                            }
                        }
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 56.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xDD101113),
                        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val palette = listOf(Color(0xFFFFB000), Color(0xFFE0654E), Color(0xFF7CD36B), Color(0xFF5B9CFF), Color(0xFFFFFFFF))
                                palette.forEach { col ->
                                    val active = col.toArgb() == markerColor.toArgb()
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(col)
                                            .border(if (active) 2.dp else 1.dp, if (active) Color.White else Color(0x66FFFFFF), RoundedCornerShape(12.dp))
                                            .clickable { markerColor = col },
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                val widths = listOf(0.006f to "ТОНК", 0.014f to "ТОЛСТ")
                                widths.forEach { (wf, label) ->
                                    val active = kotlin.math.abs(widthFrac - wf) < 0.0005f
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) AccentAmber else Color.White.copy(alpha = 0.75f),
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { widthFrac = wf }.padding(horizontal = 5.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "ОТМЕНА",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { strokes = strokes.dropLast(1) }.padding(horizontal = 8.dp, vertical = 7.dp),
                                )
                                Text(
                                    "ОЧИСТИТЬ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { strokes = emptyList() }.padding(horizontal = 8.dp, vertical = 7.dp),
                                )
                                Spacer(Modifier.weight(1f))
                                Text(
                                    "ОТМЕНИТЬ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { finishEditing(false) }.padding(horizontal = 8.dp, vertical = 7.dp),
                                )
                                Surface(
                                    onClick = {
                                        val result = finishEditing(true)
                                        // Opened straight from an attachment chip: "ГОТОВО" must
                                        // update that attachment, not just show the edited preview.
                                        if (startEditing && onAttach != null) {
                                            if (result != null) onAttach(result)
                                            if (closeOnAttach) onDismiss()
                                        }
                                    },
                                    shape = RoundedCornerShape(5.dp),
                                    color = AccentAmber,
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("ГОТОВО", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


/**
 * Image block in assistant markdown (![alt](src)). Loads data: URLs, remote URLs and local files
 * (the latter two through the PC relay when the address is local). Tap opens the full-screen viewer.
 */
@Composable
private fun ChatImage(vm: AppViewModel, alt: String, src: String, onAttach: ((Bitmap) -> Unit)? = null) {
    var bmp by remember(src) { mutableStateOf(vm.cachedImage(src, full = false)) }
    var loading by remember(src) { mutableStateOf(bmp == null) }
    var viewer by remember(src) { mutableStateOf(false) }
    var fullBmp by remember(src) { mutableStateOf<Bitmap?>(null) }
    var fullLoading by remember(src) { mutableStateOf(false) }
    LaunchedEffect(src) {
        if (bmp == null) {
            bmp = vm.loadImage(src, full = false)
            loading = false
        }
    }
    val b = bmp
    when {
        b != null -> {
            val ratio = (b.width.toFloat() / b.height.coerceAtLeast(1)).coerceIn(0.4f, 3.0f)
            Surface(
                onClick = { viewer = true },
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Image(
                    bitmap = b.asImageBitmap(),
                    contentDescription = alt.ifBlank { "Изображение" },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.widthIn(max = 300.dp).aspectRatio(ratio).clip(RoundedCornerShape(6.dp)),
                )
            }
            if (viewer) {
                // Fullscreen always shows the full-quality original (preview is shown while it loads).
                LaunchedEffect(src) {
                    fullLoading = true
                    fullBmp = vm.loadImage(src, full = true) ?: b
                    fullLoading = false
                }
                ImageViewerDialog(
                    bmp = fullBmp ?: b,
                    title = alt,
                    loading = fullLoading,
                    onDismiss = { viewer = false },
                    onAttach = onAttach,
                )
            }
        }
        loading -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
            CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.6.dp, color = AccentAmber)
            Spacer(Modifier.width(8.dp))
            Text("Загрузка изображения…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        else -> Row(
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
    }
}

/**
 * Distinct violet row for a used skill: "SKILL · readme-writing". Shown outside the collapsed
 * tools group so the user always sees which skill the agent loaded; tap opens the skill tool
 * details (the SKILL.md content).
 */
@Composable
private fun SkillRow(name: String, status: String, onClick: (() -> Unit)?) {
    val accent = AccentViolet
    val running = status == "running" || status == "streaming"
    val error = status == "error"
    val shape = RoundedCornerShape(6.dp)
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(8.dp))
            Text("SKILL", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(9.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            when {
                running -> CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.6.dp, color = accent)
                error -> Icon(Icons.Rounded.ErrorOutline, contentDescription = "Ошибка", tint = AccentRed, modifier = Modifier.size(14.dp))
                onClick != null -> Icon(Icons.Rounded.ChevronRight, contentDescription = "Открыть навык", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
        }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = accent.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) { content() }
    } else {
        Surface(
            shape = shape,
            color = accent.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) { content() }
    }
}

@Composable
private fun OtherMessage(msg: UiMessage, vm: AppViewModel) {
    val context = LocalContext.current
    val openLink: (String) -> Unit = { url ->
        if (vm.builtinBrowser) vm.browserUrl = url
        else runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    val statePrefix = (vm.currentSessionId ?: "") + "|"
    when (msg.type) {
        "shell" -> ShellMessage(msg)
        "compaction" -> {
            val stateKey = statePrefix + "compaction:" + msg.id
            CompactionMessage(
                msg = msg,
                onLink = openLink,
                expanded = vm.isChatNodeExpanded(stateKey, false),
                onToggle = { vm.toggleChatNodeExpanded(stateKey, false) },
            )
        }
        "skill" -> SkillRow(name = msg.meta ?: "skill", status = "completed", onClick = null)
        "system", "synthetic" -> {
            val lines = msg.text.trimStart().lines()
            val first = lines.firstOrNull()?.trim().orEmpty()
            val hasHeading = first.startsWith("INSTRUCTIONS UPDATED:", ignoreCase = true)
            val title = if (hasHeading) first else (msg.meta?.takeIf { it.isNotBlank() } ?: if (msg.type == "synthetic") "СИСТЕМНОЕ СООБЩЕНИЕ" else "СИСТЕМА")
            val body = if (hasHeading) lines.drop(1).joinToString("\n").trimStart() else msg.text
            val stateKey = statePrefix + "notice:" + msg.id
            NoticeMessage(
                title = title.uppercase(),
                text = body,
                accent = MaterialTheme.colorScheme.outline,
                onLink = openLink,
                expanded = vm.isChatNodeExpanded(stateKey, false),
                onToggle = { vm.toggleChatNodeExpanded(stateKey, false) },
            )
        }
        "agent-switched" -> DividerNotice("АГЕНТ · ${vm.agentName(msg.text).uppercase()}")
        "model-switched" -> DividerNotice("МОДЕЛЬ · ${vm.modelName(msg.model).uppercase()}" + (msg.model?.variant?.let { " · ${it.uppercase()}" } ?: ""))
        "location-switched" -> DividerNotice("ПАПКА · ${compactPath(msg.text, 44)}")
        "idle" -> if (!msg.error.isNullOrBlank()) {
            val errorKey = statePrefix + "idle_error:" + msg.id
            if (vm.inlineErrorVisible(errorKey)) {
                ErrorBanner(msg.error ?: "", onDismiss = { vm.dismissInlineError(errorKey) })
            }
        }
        else -> Unit
    }
}

/**
 * One assistant turn = everything the model did between two user messages.
 * Header (agent / model / total time), ONE collapsed activity group for the whole turn,
 * the final answer text, and aggregate tokens + speeds. Nothing inside the collapsed group
 * is composed until the user taps it.
 */
data class TurnDerived(
    val pluginTools: List<Pair<Int, ContentPart.Tool>>,
    val pluginIds: Set<String>,
    val segments: List<TurnSegment>,
    val visibleTexts: List<String>,
    val stats: pro.opencode.mobile.data.SessionSpeedStats,
    val allGroupParts: List<Pair<Int, ContentPart>>,
    val subsBySeg: Map<Int, List<Pair<Int, ContentPart.Tool>>>,
    val pluginsBySeg: Map<Int, List<Pair<Int, ContentPart.Tool>>>,
    val groupsBySeg: Map<Int, List<Pair<Int, ContentPart>>>,
    val todoBySeg: Map<Int, List<TodoItem>>,
    val toolsBySeg: Map<Int, Int>,
    val thoughtsBySeg: Map<Int, Int>,
    val busyBySeg: Map<Int, Boolean>,
    val errorBySeg: Map<Int, Boolean>,
    val hasGroup: Boolean,
    val groupBusy: Boolean,
    val liveText: Boolean,
    val streaming: Boolean,
    val lastModel: pro.opencode.mobile.data.ModelRef?,
    val lastAgent: String?,
    val errorText: String?,
)

private data class TurnFooterMetrics(
    val tokenLine: String,
    val speedLine: String,
    val costSum: Double,
)

/** Caches segments/group parts/stats on the row instance and updates incrementally per delta. */
class AssistantTurnRuntime {
    private var cached: TurnDerived? = null
    private var cachedTurn: List<UiMessage> = emptyList()
    private var cachedShowReasoning: Boolean? = null
    private var cachedPlugins: List<pro.opencode.mobile.data.AppPlugin>? = null

    /** Per-part plugin match memo; valid while the plugin list identity is unchanged. */
    private var pickPlugins: List<pro.opencode.mobile.data.AppPlugin>? = null
    private val pickCache = java.util.IdentityHashMap<ContentPart.Tool, Boolean>()
    /** Todo lists parsed from a tool part, keyed by immutable part identity. */
    private val todoCache = java.util.IdentityHashMap<ContentPart.Tool, List<TodoItem>>()

    /** Incremental scan for turnPluginTools: unchanged leading messages are not rescanned. */
    private var pluginToolsPlugins: List<pro.opencode.mobile.data.AppPlugin>? = null
    private var pluginToolsTurn: List<UiMessage> = emptyList()
    private var pluginToolsResult: List<Pair<Int, ContentPart.Tool>> = emptyList()

    private class ChainResult(
        val subs: List<Pair<Int, ContentPart.Tool>>,
        val pl: List<Pair<Int, ContentPart.Tool>>,
        val gp: List<Pair<Int, ContentPart>>,
    )

    private class ChainMemo(
        val msgIdxs: IntArray,
        val parts: Array<ContentPart>,
        val showReasoning: Boolean,
        val plugins: List<pro.opencode.mobile.data.AppPlugin>,
        val result: ChainResult,
    )

    private val chainMemo = HashMap<Int, MutableList<ChainMemo>>()
    private var chainMemoCount = 0

    private var statsTurn: List<UiMessage> = emptyList()
    private var statsResult: pro.opencode.mobile.data.SessionSpeedStats? = null

    fun derive(
        turn: List<UiMessage>,
        showReasoning: Boolean,
        plugins: List<pro.opencode.mobile.data.AppPlugin>,
    ): TurnDerived {
        cached?.let { prev ->
            if (cachedShowReasoning == showReasoning && cachedPlugins === plugins &&
                sameMessages(cachedTurn, turn)
            ) return prev
        }
        if (cachedTurn.isNotEmpty() && turn.isNotEmpty() && cachedTurn.first().id != turn.first().id) {
            // The row now shows a different turn: drop per-part identity caches to release old
            // tool copies (streaming tool outputs can be large).
            pickCache.clear()
            todoCache.clear()
            chainMemo.clear()
            chainMemoCount = 0
            pluginToolsPlugins = null
            pluginToolsTurn = emptyList()
            pluginToolsResult = emptyList()
        }
        if (cachedShowReasoning != showReasoning || cachedPlugins !== plugins) {
            chainMemo.clear()
            chainMemoCount = 0
        }
        if (pickPlugins !== plugins) {
            pickPlugins = plugins
            pickCache.clear()
        }
        val pluginTools = computePluginTools(turn, plugins)
        val pluginIds = if (pluginTools.isEmpty()) emptySet() else pluginTools.mapTo(HashSet()) { it.second.callId }
        val segments = buildTurnSegments(turn, showReasoning, pluginIds)
        val visibleTexts = ArrayList<String>()
        val allGroupParts = ArrayList<Pair<Int, ContentPart>>()
        val subsBySeg = HashMap<Int, List<Pair<Int, ContentPart.Tool>>>()
        val pluginsBySeg = HashMap<Int, List<Pair<Int, ContentPart.Tool>>>()
        val groupsBySeg = HashMap<Int, List<Pair<Int, ContentPart>>>()
        val todoBySeg = HashMap<Int, List<TodoItem>>()
        val toolsBySeg = HashMap<Int, Int>()
        val thoughtsBySeg = HashMap<Int, Int>()
        val busyBySeg = HashMap<Int, Boolean>()
        val errorBySeg = HashMap<Int, Boolean>()
        var groupBusy = false
        segments.forEachIndexed { idx, seg ->
            when (seg) {
                is TurnSegment.Message -> visibleTexts.add(seg.part.text)
                is TurnSegment.Chain -> {
                    val chain = chainResult(seg.parts, showReasoning, pluginIds, plugins)
                    if (chain.subs.isNotEmpty()) subsBySeg[idx] = chain.subs
                    if (chain.pl.isNotEmpty()) pluginsBySeg[idx] = chain.pl
                    val gp = chain.gp
                    if (gp.isNotEmpty()) {
                        groupsBySeg[idx] = gp
                        allGroupParts.addAll(gp)
                        var tools = 0
                        var thoughts = 0
                        var busy = false
                        var hasError = false
                        var latestTodo: List<TodoItem> = emptyList()
                        for ((_, p) in gp) {
                            when (p) {
                                is ContentPart.Tool -> {
                                    tools++
                                    if (p.status == "running" || p.status == "streaming") busy = true
                                    if (p.status == "error") hasError = true
                                    if (isTodoToolName(p.name)) {
                                        val list = if (isIncompleteTool(p)) {
                                            parseTodoItems(p.input, p.metadata)
                                        } else {
                                            todoCache[p] ?: parseTodoItems(p.input, p.metadata).also {
                                                if (todoCache.size >= 128) todoCache.clear()
                                                todoCache[p] = it
                                            }
                                        }
                                        if (list.isNotEmpty()) latestTodo = list
                                    }
                                }
                                is ContentPart.Reasoning -> {
                                    thoughts++
                                    if (p.streaming) busy = true
                                }
                                else -> Unit
                            }
                        }
                        toolsBySeg[idx] = tools
                        thoughtsBySeg[idx] = thoughts
                        // Once a later segment (next step text, tool chain, image, skill) exists,
                        // this chain is finished: only the very last chain of the turn can be busy.
                        if (busy && idx == segments.lastIndex) {
                            busyBySeg[idx] = true
                            groupBusy = true
                        }
                        if (hasError) errorBySeg[idx] = true
                        if (latestTodo.isNotEmpty()) todoBySeg[idx] = latestTodo
                    }
                }
                else -> Unit
            }
        }
        val stats = statsResult?.takeIf { _ -> sameMessages(statsTurn, turn) }
            ?: aggregateSpeeds(turn).also {
                statsResult = it
                statsTurn = turn
            }
        val derived = TurnDerived(
            pluginTools = pluginTools,
            pluginIds = pluginIds,
            segments = segments,
            visibleTexts = visibleTexts,
            stats = stats,
            allGroupParts = allGroupParts,
            subsBySeg = subsBySeg,
            pluginsBySeg = pluginsBySeg,
            groupsBySeg = groupsBySeg,
            todoBySeg = todoBySeg,
            toolsBySeg = toolsBySeg,
            thoughtsBySeg = thoughtsBySeg,
            busyBySeg = busyBySeg,
            errorBySeg = errorBySeg,
            hasGroup = allGroupParts.isNotEmpty(),
            groupBusy = groupBusy,
            liveText = visibleTexts.any { it.isNotBlank() },
            streaming = turn.any { it.streaming },
            lastModel = turn.lastOrNull { it.model != null }?.model,
            lastAgent = turn.lastOrNull { it.agent != null }?.agent,
            errorText = turn.lastOrNull { !it.error.isNullOrBlank() }?.error,
        )
        cached = derived
        cachedTurn = turn
        cachedShowReasoning = showReasoning
        cachedPlugins = plugins
        return derived
    }

    private fun sameMessages(a: List<UiMessage>, b: List<UiMessage>): Boolean {
        if (a.size != b.size) return false
        for (i in a.indices) if (a[i] !== b[i]) return false
        return true
    }

    private fun isIncompleteTool(tool: ContentPart.Tool): Boolean =
        tool.status == "running" || tool.status == "streaming"

    private fun computePluginTools(
        turn: List<UiMessage>,
        plugins: List<pro.opencode.mobile.data.AppPlugin>,
    ): List<Pair<Int, ContentPart.Tool>> {
        if (plugins.isEmpty()) {
            pluginToolsPlugins = plugins
            pluginToolsTurn = turn
            pluginToolsResult = emptyList()
            pickCache.clear()
            return emptyList()
        }
        val oldTurn = pluginToolsTurn
        val oldResult = pluginToolsResult
        var prefix = 0
        var reuse = pluginToolsPlugins === plugins && oldTurn.isNotEmpty()
        if (reuse) {
            val lim = minOf(oldTurn.size, turn.size)
            while (prefix < lim && oldTurn[prefix] === turn[prefix]) prefix++
            reuse = prefix >= oldTurn.size - 1
        }
        val out = ArrayList<Pair<Int, ContentPart.Tool>>()
        if (reuse) {
            for (e in oldResult) if (e.first < prefix && e.first < turn.size) out.add(e)
            for (mi in prefix until turn.size) scanPluginTools(turn[mi], mi, plugins, out)
        } else {
            for (mi in turn.indices) scanPluginTools(turn[mi], mi, plugins, out)
        }
        pluginToolsPlugins = plugins
        pluginToolsTurn = turn
        pluginToolsResult = out
        return out
    }

    private fun scanPluginTools(
        m: UiMessage,
        msgIdx: Int,
        plugins: List<pro.opencode.mobile.data.AppPlugin>,
        out: MutableList<Pair<Int, ContentPart.Tool>>,
    ) {
        if (plugins.isEmpty() || m.type != "assistant") return
        for (p in m.content) {
            if (p !is ContentPart.Tool) continue
            if (isSkillTool(p) || isSubagentTool(p) || isTodoToolName(p.name)) continue
            val picked = if (isIncompleteTool(p)) {
                pro.opencode.mobile.data.PluginEngine.pick(plugins, p) != null
            } else {
                pickCache[p] ?: (pro.opencode.mobile.data.PluginEngine.pick(plugins, p) != null).also {
                    if (pickCache.size >= 256) pickCache.clear()
                    pickCache[p] = it
                }
            }
            if (picked) out.add(msgIdx to p)
        }
    }

    private fun chainResult(
        parts: List<Pair<Int, ContentPart>>,
        showReasoning: Boolean,
        pluginIds: Set<String>,
        plugins: List<pro.opencode.mobile.data.AppPlugin>,
    ): ChainResult {
        val n = parts.size
        var hash = 1
        for (i in 0 until n) {
            hash = 31 * hash + parts[i].first
            hash = 31 * hash + System.identityHashCode(parts[i].second)
        }
        val bucket = chainMemo[hash]
        if (bucket != null) {
            for (m in bucket) {
                if (m.showReasoning != showReasoning || m.plugins !== plugins || m.parts.size != n) continue
                var same = true
                for (i in 0 until n) {
                    if (m.msgIdxs[i] != parts[i].first || m.parts[i] !== parts[i].second) {
                        same = false
                        break
                    }
                }
                if (same) return m.result
            }
        }
        val result = ChainResult(
            subs = chainSubagents(parts),
            pl = chainPluginTools(parts, pluginIds),
            gp = chainGroupParts(parts, showReasoning, pluginIds),
        )
        if (chainMemoCount >= 128) {
            chainMemo.clear()
            chainMemoCount = 0
        }
        val memo = ChainMemo(
            msgIdxs = IntArray(n) { parts[it].first },
            parts = Array(n) { parts[it].second },
            showReasoning = showReasoning,
            plugins = plugins,
            result = result,
        )
        chainMemo.getOrPut(hash) { ArrayList() }.add(memo)
        chainMemoCount++
        return result
    }
}

@Composable
private fun AssistantTurn(
    turn: List<UiMessage>,
    runtime: AssistantTurnRuntime,
    vm: AppViewModel,
    sessionModel: pro.opencode.mobile.data.ModelRef?,
    sessionAgent: String?,
    showReasoning: Boolean,
    autoExpandTools: Boolean,
    isLastTurn: Boolean,
    sessionRunning: Boolean,
    onOpenTool: (ContentPart.Tool) -> Unit,
    onLink: (String) -> Unit,
    onReset: (String) -> Unit = {},
    onUserScroll: () -> Unit = {},
) {
    if (turn.isEmpty()) return
    val context = LocalContext.current
    val first = turn.first()
    val last = turn.last()
    val statePrefix = (vm.currentSessionId ?: "") + "|"
    val resetId = first.id
    val plugins = LocalPlugins.current
    val derived = runtime.derive(turn, showReasoning, plugins)
    val modelRef = derived.lastModel ?: sessionModel
    val agentId = derived.lastAgent ?: sessionAgent
    val segments = derived.segments
    val visibleTexts = derived.visibleTexts
    var subagentTool by remember { mutableStateOf<ContentPart.Tool?>(null) }
    var subagentTab by remember { mutableStateOf("log") }
    val stats = derived.stats
    val hasGroup = derived.hasGroup
    val running = derived.streaming || derived.groupBusy || (isLastTurn && sessionRunning && last.completedAt == null)
    val liveText = derived.liveText
    val appForeground = vm.appInForeground
    val liveTimer = running && first.created > 0
    val staticTotalMs = remember(turn, first.created, last.completedAt, liveTimer) {
        when {
            liveTimer -> 0L
            first.created > 0 && last.completedAt != null -> (last.completedAt - first.created).coerceAtLeast(0)
            else -> turn.sumOf { it.durationMs ?: 0L }
        }
    }
    val turnSpeakId = remember(first.id) { "turn:" + first.id }
    val density = LocalDensity.current
    var turnMenu by remember(first.id) { mutableStateOf(false) }
    var turnMenuOffset by remember { mutableStateOf(DpOffset.Zero) }
    var selectable by remember(first.id) { mutableStateOf(false) }
    // Built only while the menu is open: joining a long streaming answer on every delta was
    // copying the whole transcript at ~30 fps even when the menu was closed.
    val menuText = remember(turn, visibleTexts, turnMenu) {
        if (turnMenu) visibleTexts.joinToString("\n\n").trim() else ""
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(first.id, selectable) {
                if (!selectable) {
                    detectTapGestures(onLongPress = { pos ->
                        turnMenuOffset = with(density) { DpOffset(pos.x.toDp(), pos.y.toDp()) }
                        turnMenu = true
                    })
                }
            },
    ) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = buildString {
                    append(vm.agentName(agentId).uppercase())
                    append(" / ")
                    append(vm.modelName(modelRef).uppercase())
                    modelRef?.variant?.let { append(" · ").append(it.uppercase()) }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TurnRunStatus(
                running = running,
                firstCreated = first.created,
                staticTotalMs = staticTotalMs,
                appForeground = appForeground,
            )
        }
        if (selectable && liveText) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ВЫДЕЛЕНИЕ ТЕКСТА", style = MaterialTheme.typography.labelSmall, color = AccentAmber, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text(
                    "ГОТОВО",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { selectable = false }.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
        // Chronological flow: tool/reasoning chains alternate with visible messages, image reads,
        // skill usages and compaction notices. Only those breakers close the current chain.
        segments.forEachIndexed { segIdx, seg ->
            when (seg) {
                is TurnSegment.Message -> MarkdownText(
                    text = seg.part.text,
                    onLink = onLink,
                    selectable = selectable && !seg.part.streaming,
                    streaming = seg.part.streaming,
                )
                is TurnSegment.Skill -> SkillRow(
                    name = skillToolName(seg.tool),
                    status = seg.tool.status,
                    onClick = { onOpenTool(seg.tool) },
                )
                is TurnSegment.Image -> {
                    val stateKey = statePrefix + "image:" + seg.tool.callId
                    ToolCard(
                        tool = seg.tool,
                        defaultExpanded = true,
                        onOpenDetail = onOpenTool,
                        onLink = onLink,
                        expanded = vm.isChatNodeExpanded(stateKey, true),
                        onToggleExpanded = { vm.toggleChatNodeExpanded(stateKey, true) },
                        onInterrupt = if (running) { { vm.stopCurrent() } } else null,
                    )
                }
                is TurnSegment.Compaction -> {
                    val stateKey = statePrefix + "compact_tool:" + seg.tool.callId
                    ToolCard(
                        tool = seg.tool,
                        defaultExpanded = false,
                        onOpenDetail = onOpenTool,
                        onLink = onLink,
                        expanded = vm.isChatNodeExpanded(stateKey, false),
                        onToggleExpanded = { vm.toggleChatNodeExpanded(stateKey, false) },
                        onInterrupt = if (running) { { vm.stopCurrent() } } else null,
                    )
                }
                is TurnSegment.Chain -> {
                    val chainSubs = derived.subsBySeg[segIdx].orEmpty()
                    val chainPlugins = derived.pluginsBySeg[segIdx].orEmpty()
                    val groupParts = derived.groupsBySeg[segIdx].orEmpty()
                    // Subagents get their own blue row; tap opens the child chat, long-press its task.
                    chainSubs.forEach { (_, tool) ->
                        val baseInfo = remember(tool) { subagentInfo(tool) }
                        val toolSessionId = baseInfo.childSessionId
                        val childActive = toolSessionId != null && toolSessionId in vm.activeSessions
                        val info = remember(baseInfo, childActive) {
                            if (baseInfo.childSessionId != null) baseInfo.copy(running = childActive) else baseInfo
                        }
                        val childId = info.childSessionId
                        LaunchedEffect(childId, info.running) {
                            if (childId != null) {
                                if (info.running) {
                                    if (vm.appInForeground) vm.ensureSubagentStats(childId, refresh = true)
                                } else {
                                    vm.ensureSubagentStats(childId, refresh = false)
                                }
                                while (info.running) {
                                    delay(5000)
                                    if (vm.appInForeground) vm.ensureSubagentStats(childId, refresh = true)
                                }
                            }
                        }
                        fun openSheet() {
                            subagentTab = "task"
                            subagentTool = tool
                        }
                        SubagentRow(
                            info = info,
                            tool = tool,
                            stats = childId?.let { vm.subagentStats[it] },
                            onClick = {
                                val childId = info.childSessionId
                                if (childId != null) {
                                    // Full chat window for the subagent: same transcript, composer, pickers.
                                    val parent = vm.currentSession
                                    val hintModel = runCatching {
                                        pro.opencode.mobile.data.ModelRef.parse(tool.input?.optJSONObject("model"))
                                    }.getOrNull()
                                    val hint = parent?.copy(
                                        id = childId,
                                        title = info.description.ifBlank { "${info.agent}: субагент" },
                                        agent = info.agent,
                                        parentID = parent.id,
                                        model = hintModel ?: parent.model,
                                    )
                                    vm.openSubagentSession(childId, hint)
                                } else {
                                    // No child session id yet: fall back to the task/result sheet.
                                    subagentTab = "log"
                                    subagentTool = tool
                                }
                            },
                            onLongClick = { openSheet() },
                        )
                    }
                    // MCP tool calls matched by an enabled display plugin: cards right in the flow.
                    chainPlugins.forEach { (_, tool) ->
                        val plugin = remember(tool, plugins) { pro.opencode.mobile.data.PluginEngine.pick(plugins, tool) }
                        if (plugin != null) {
                            val stateKey = statePrefix + "plugin:" + tool.callId
                            PluginToolCard(
                                tool = tool,
                                plugin = plugin,
                                defaultExpanded = false,
                                onOpenDetail = onOpenTool,
                                onLink = onLink,
                                expanded = vm.isChatNodeExpanded(stateKey, false),
                                onToggleExpanded = { vm.toggleChatNodeExpanded(stateKey, false) },
                            )
                        }
                    }
                    if (groupParts.isNotEmpty()) {
                        val tools = derived.toolsBySeg[segIdx] ?: 0
                        val thoughts = derived.thoughtsBySeg[segIdx] ?: 0
                        val chainBusy = derived.busyBySeg[segIdx] == true
                        val hasError = derived.errorBySeg[segIdx] == true
                        TurnGroup(
                            vm = vm,
                            statePrefix = statePrefix,
                            turn = turn,
                            parts = groupParts,
                            tools = tools,
                            thoughts = thoughts,
                            busy = chainBusy && running,
                            hasError = hasError,
                            groupKey = "turn_group_${first.id}_$segIdx",
                            defaultExpanded = autoExpandTools,
                            todoItems = derived.todoBySeg[segIdx].orEmpty(),
                            onOpenTool = onOpenTool,
                            onLink = onLink,
                            onUserScroll = onUserScroll,
                        )
                    }
                }
            }
        }
        if (running && !liveText && !hasGroup) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.6.dp, color = AccentAmber)
                Spacer(Modifier.width(8.dp))
                Text("MODEL RUNNING…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val errorText = derived.errorText
        if (!errorText.isNullOrBlank()) {
            val errorKey = statePrefix + "turn_error:" + first.id + ":" + errorText.hashCode()
            if (vm.inlineErrorVisible(errorKey)) {
                ErrorBanner(errorText, onDismiss = { vm.dismissInlineError(errorKey) })
            }
        }
        if (!running && (visibleTexts.isNotEmpty() || stats.hasData)) {
            val fullText = remember(turn, visibleTexts) { visibleTexts.joinToString("\n\n").trim() }
            val footer = remember(turn, modelRef, stats, vm.models, vm.defaultModel) {
                var tIn = 0L
                var tOut = 0L
                var tThink = 0L
                var tCache = 0L
                var costSum = 0.0
                turn.forEach { m ->
                    m.tokens?.let { t ->
                        tIn += t.input
                        tOut += t.output
                        tThink += t.reasoning
                        tCache += t.cacheRead
                    }
                    costSum += vm.messageCost(m, modelRef)
                }
                val tokenLine = if (tIn + tOut + tThink + tCache > 0) buildString {
                    append("↑${formatTokens(tIn)}")
                    append("  ↓${formatTokens(tOut)}")
                    if (tThink > 0) append("  МЫСЛЬ ${formatTokens(tThink)}")
                    if (tCache > 0) append("  КЭШ ${formatTokens(tCache)}")
                } else ""
                val speedLine = buildString {
                    stats.tps?.let { append(if (isNotEmpty()) "  ·  " else "").append("TPS ${formatRate(it)}") }
                    stats.pp?.let { append(if (isNotEmpty()) "  ·  " else "").append("PP ${formatRate(it)}") }
                    stats.avgTtftMs?.let { append(if (isNotEmpty()) "  ·  " else "").append("TTFT ${formatDuration(it)}") }
                }
                TurnFooterMetrics(tokenLine, speedLine, costSum)
            }
            val costSum = footer.costSum
            val tokenLine = footer.tokenLine
            val speedLine = footer.speedLine
            // Compact footer: action icons + cost on one line, counters/speeds in a single
            // multi-line Text (fewer text layouts per row while scrolling).
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (fullText.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.ContentCopy, contentDescription = "Скопировать ответ",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp).clickable { copyText(context, fullText) },
                        )
                        Spacer(Modifier.width(12.dp))
                        val speakingThis = vm.speakingId == turnSpeakId
                        Icon(
                            if (speakingThis) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = if (speakingThis) "Остановить озвучку" else "Озвучить ответ",
                            tint = if (speakingThis) AccentAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp).clickable { vm.toggleSpeak(fullText, turnSpeakId) },
                        )
                        Spacer(Modifier.width(12.dp))
                        Icon(
                            Icons.Rounded.Undo, contentDescription = "Сбросить до этого момента",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp).clickable { onReset(resetId) },
                        )
                        Spacer(Modifier.width(12.dp))
                        Icon(
                            Icons.Rounded.Share, contentDescription = "Поделиться ответом",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp).clickable { shareText(context, fullText) },
                        )
                        if (costSum > 0) {
                            Spacer(Modifier.width(14.dp))
                            Text(formatCost(costSum), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
                val statsLines = buildList {
                    if (fullText.isEmpty() && costSum > 0) add(formatCost(costSum))
                    if (tokenLine.isNotEmpty()) add(tokenLine)
                    if (speedLine.isNotEmpty()) add(speedLine)
                }
                if (statsLines.isNotEmpty()) {
                    Text(
                        text = statsLines.joinToString("\n"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = statsLines.size,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
    DropdownMenu(
        expanded = turnMenu,
        onDismissRequest = { turnMenu = false },
        offset = turnMenuOffset,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        if (menuText.isNotEmpty()) {
            DropdownMenuItem(
                text = { Text("Копировать ответ") },
                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(17.dp)) },
                onClick = { turnMenu = false; copyText(context, menuText) },
            )
            DropdownMenuItem(
                text = { Text("Поделиться") },
                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(17.dp)) },
                onClick = { turnMenu = false; shareText(context, menuText) },
            )
            val speaking = vm.speakingId == turnSpeakId
            DropdownMenuItem(
                text = { Text(if (speaking) "Остановить озвучку" else "Озвучить") },
                leadingIcon = { Icon(if (speaking) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(17.dp)) },
                onClick = { turnMenu = false; vm.toggleSpeak(menuText, turnSpeakId) },
            )
            DropdownMenuItem(
                text = { Text(if (selectable) "Завершить выделение" else "Выделить текст") },
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(17.dp)) },
                onClick = { turnMenu = false; selectable = !selectable },
            )
        }
        DropdownMenuItem(
            text = { Text("Сбросить до этого момента", color = AccentAmber) },
            leadingIcon = { Icon(Icons.Rounded.Undo, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(17.dp)) },
            onClick = { turnMenu = false; onReset(resetId) },
        )
    }
    }
    subagentTool?.let { t ->
        SubagentSheet(vm = vm, tool = t, initialTab = subagentTab, onDismiss = { subagentTool = null })
    }
}

/**
 * Ticking "RUN mm:ss" label isolated in its own composable so the 1 s timer only recomposes
 * this Text, not the whole AssistantTurn (footer, cards, expanded group).
 */
@Composable
private fun TurnRunStatus(
    running: Boolean,
    firstCreated: Long,
    staticTotalMs: Long,
    appForeground: Boolean,
) {
    if (running && firstCreated > 0) {
        var liveNow by remember(firstCreated) { mutableStateOf(System.currentTimeMillis()) }
        // Live timer only while the UI is actually visible: 1 s ticks, paused completely in background.
        LaunchedEffect(appForeground) {
            if (!appForeground) return@LaunchedEffect
            while (true) {
                liveNow = System.currentTimeMillis()
                delay(1000)
            }
        }
        Text(
            text = "RUN ${formatDuration((liveNow - firstCreated).coerceAtLeast(0))}",
            style = MaterialTheme.typography.labelSmall,
            color = AccentAmber,
            fontWeight = FontWeight.SemiBold,
        )
    } else {
        when {
            running -> Text(
                text = "RUN ${formatDuration(staticTotalMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = AccentAmber,
                fontWeight = FontWeight.SemiBold,
            )
            staticTotalMs > 0 -> Text(
                text = formatDuration(staticTotalMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The single summary line for an entire assistant turn: all tool calls, reasoning blocks and
 * intermediate narration of the turn live inside it. Collapsed by default; expanded content
 * is grouped by step ("STEP 2 · 3.8 с · TPS 95.4 · PP 930") and is not composed while collapsed.
 */
@Composable
private fun TurnGroup(
    vm: AppViewModel,
    statePrefix: String,
    turn: List<UiMessage>,
    parts: List<Pair<Int, ContentPart>>,
    tools: Int,
    thoughts: Int,
    busy: Boolean,
    hasError: Boolean,
    groupKey: String,
    defaultExpanded: Boolean,
    todoItems: List<TodoItem> = emptyList(),
    onOpenTool: (ContentPart.Tool) -> Unit,
    onLink: (String) -> Unit,
    onUserScroll: () -> Unit = {},
) {
    val groupStateKey = statePrefix + "group:" + groupKey
    val expanded = vm.isChatNodeExpanded(groupStateKey, defaultExpanded)
    val toggleExpanded = { vm.toggleChatNodeExpanded(groupStateKey, defaultExpanded) }
    val label = remember(tools, thoughts, todoItems) {
        turnGroupLabel(tools, thoughts) +
            if (todoItems.isNotEmpty() && todoItems.any { !it.isDone }) " · Todo ${todoItems.count { it.isDone }}/${todoItems.size}" else ""
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            onClick = { toggleExpanded() },
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.6.dp, color = AccentAmber)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (busy) AccentAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (hasError) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = "Есть ошибка", tint = AccentRed, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                    contentDescription = if (expanded) "Свернуть" else "Развернуть",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val byMsg = remember(parts) {
                    val map = LinkedHashMap<Int, MutableList<ContentPart>>()
                    parts.forEach { (msgIdx, p) -> map.getOrPut(msgIdx) { ArrayList() }.add(p) }
                    map
                }
                byMsg.forEach { (msgIdx, stepParts) ->
                    val msg = turn.getOrNull(msgIdx) ?: return@forEach
                    val reasoningParts = stepParts.filterIsInstance<ContentPart.Reasoning>()
                    val totalReasoningChars = reasoningParts.sumOf { it.text.length }
                    val msgReasoningTokens = msg.tokens?.reasoning
                    if (byMsg.size > 1) {
                        val m = remember(msg) { stepMetrics(msg) }
                        val stepMs = msg.durationMs
                            ?: if (msg.created > 0 && msg.completedAt != null) (msg.completedAt - msg.created).coerceAtLeast(0) else null
                        val stepLabel = buildString {
                            append("STEP ${msgIdx + 1}")
                            stepMs?.takeIf { it > 0 }?.let { append(" · ${formatDuration(it)}") }
                            m?.tps?.let { append(" · TPS ${formatRate(it)}") }
                            m?.pp?.let { append(" · PP ${formatRate(it)}") }
                        }
                        Text(
                            text = stepLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            modifier = Modifier.padding(start = 2.dp, top = 2.dp),
                        )
                    }
                    val entries = remember(stepParts) { groupStepEntries(stepParts) }
                    entries.forEach { entry ->
                        val i = entry.index
                        when (entry) {
                            is StepEntry.EditRun -> {
                                val stateKey = statePrefix + "tool:" + entry.tools.first().callId
                                MergedToolCard(
                                    tools = entry.tools,
                                    onLink = onLink,
                                    expanded = vm.isChatNodeExpanded(stateKey, false),
                                    onToggleExpanded = { vm.toggleChatNodeExpanded(stateKey, false) },
                                    onInterrupt = if (busy || vm.currentSessionId?.let { vm.isSessionActive(it) } == true) {
                                        { vm.stopCurrent() }
                                    } else null,
                                )
                            }
                            is StepEntry.Single -> {
                                val p = entry.part
                                when (p) {
                                    is ContentPart.Reasoning -> {
                                val partKey = "${msg.id}:r:$i"
                                val stateKey = statePrefix + "reasoning:" + partKey
                                val tokenInfo = if (vm.reasoningMetric == "tokens") {
                                    remember(p.text, totalReasoningChars, msgReasoningTokens) {
                                        reasoningPartTokens(p.text, totalReasoningChars, msgReasoningTokens)
                                    }
                                } else {
                                    ReasoningTokenInfo(0L, estimated = true)
                                }
                                ReasoningBlock(
                                    part = p,
                                    expanded = vm.isChatNodeExpanded(stateKey, false),
                                    onToggle = { vm.toggleChatNodeExpanded(stateKey, false) },
                                    metric = vm.reasoningMetric,
                                    tokenInfo = tokenInfo,
                                    onUserScroll = onUserScroll,
                                )
                            }
                            is ContentPart.Tool -> {
                                val stateKey = statePrefix + "tool:" + p.callId
                                ToolCard(
                                    tool = p,
                                    defaultExpanded = false,
                                    onOpenDetail = onOpenTool,
                                    onLink = onLink,
                                    expanded = vm.isChatNodeExpanded(stateKey, false),
                                    onToggleExpanded = { vm.toggleChatNodeExpanded(stateKey, false) },
                                    onInterrupt = if (busy || vm.currentSessionId?.let { vm.isSessionActive(it) } == true) {
                                        { vm.stopCurrent() }
                                    } else null,
                                )
                            }
                            is ContentPart.Text -> MarkdownText(
                                text = p.text,
                                onLink = onLink,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectable = !p.streaming,
                                streaming = p.streaming,
                            )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReasoningBlock(
    part: ContentPart.Reasoning,
    expanded: Boolean,
    onToggle: () -> Unit,
    metric: String = "chars",
    tokenInfo: ReasoningTokenInfo = ReasoningTokenInfo(0L, estimated = true),
    onUserScroll: () -> Unit = {},
) {
    val sizeLabel = if (metric == "tokens") {
        (if (tokenInfo.estimated) "≈ " else "") + formatCount(tokenInfo.tokens) + " ТОК."
    } else {
        formatCount(part.text.length.toLong()) + " СИМВ."
    }
    val label = if (part.streaming) {
        "THINKING… · $sizeLabel"
    } else {
        "THINKING" + (part.seconds?.takeIf { it > 0 }?.let { " · $it С" } ?: "") + " · $sizeLabel"
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onToggle() }.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = if (part.streaming) AccentViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (part.streaming) AccentViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (part.streaming) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                // Follow live reasoning while the user stays at the bottom (or just expanded a
                // streaming thought); any user drag releases the pin and also stops the outer
                // chat from auto-following, so scrolling up through an expanded thought works.
                val reasoningScroll = rememberScrollState()
                var stick by remember(reasoningScroll) { mutableStateOf(part.streaming) }
                val latestOnUserScroll by rememberUpdatedState(onUserScroll)
                LaunchedEffect(reasoningScroll) {
                    var wasScrolling = false
                    snapshotFlow {
                        Triple(reasoningScroll.value, reasoningScroll.maxValue, reasoningScroll.isScrollInProgress)
                    }.collectLatest { (value, max, scrolling) ->
                        if (max <= 0) return@collectLatest
                        if (scrolling) {
                            wasScrolling = true
                        } else {
                            if (wasScrolling) {
                                wasScrolling = false
                                stick = value >= max - 24
                            }
                            if (stick && value < max) {
                                // Coalesce growing-block scrolls to one per frame.
                                withFrameNanos { }
                                if (stick && !reasoningScroll.isScrollInProgress) {
                                    val end = reasoningScroll.maxValue
                                    if (reasoningScroll.value < end) reasoningScroll.scrollTo(end)
                                }
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        // Release the pin in the input phase on a real vertical drag; relying on
                        // isScrollInProgress from a snapshotFlow woke up too late and the next
                        // streaming delta pulled the block (and the chat) back to the bottom.
                        .pointerInput(reasoningScroll) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                var decided = false
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    if (!decided) {
                                        val dx = change.position.x - down.position.x
                                        val dy = change.position.y - down.position.y
                                        if (abs(dy) > viewConfiguration.touchSlop && abs(dy) > abs(dx)) {
                                            decided = true
                                            val canScroll = if (dy > 0) reasoningScroll.canScrollBackward else reasoningScroll.canScrollForward
                                            stick = false
                                            if (canScroll) latestOnUserScroll()
                                        }
                                    }
                                }
                            }
                        }
                        .verticalScroll(reasoningScroll)
                        .padding(12.dp),
                ) {
                    if (part.streaming) {
                        // While thoughts stream, keep it plain text: re-parsing Markdown on every
                        // token is expensive and the block is usually being read as fast notes.
                        Text(
                            text = part.text,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 24.sp,
                            ),
                        )
                    } else {
                        MarkdownText(
                            text = part.text,
                            onLink = {},
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectable = true,
                            streaming = false,
                            cacheScope = "reasoning",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShellMessage(msg: UiMessage) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Terminal, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(7.dp))
            Text("SHELL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (msg.exitCode != null) {
                Text("КОД ${msg.exitCode}", style = MaterialTheme.typography.labelSmall, color = if (msg.exitCode == 0) AccentGreen else AccentRed, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(6.dp))
        MonoBlock(msg.text, prefix = "$ ", maxLines = 6)
        if (!msg.output.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            MonoBlock(msg.output ?: "", maxLines = 14)
        }
    }
}

@Composable
private fun CompactionMessage(
    msg: UiMessage,
    onLink: (String) -> Unit = {},
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val running = msg.status == "running"
    val failed = msg.status == "failed"
    val accent = if (failed) AccentRed else AccentViolet
    val tokens = msg.tokens
    val hasTokens = tokens != null && (tokens.input + tokens.output + tokens.reasoning + tokens.cacheRead + tokens.cacheWrite) > 0
    val inTok = totalPromptTokens(tokens)
    val outTok = (tokens?.output ?: 0L) + (tokens?.reasoning ?: 0L)
    val label = when {
        running -> "СЖАТИЕ СЕССИИ · ИДЁТ"
        failed -> "СЖАТИЕ СЕССИИ · ОШИБКА"
        else -> "СЕССИЯ СЖАТА" + (msg.meta?.let { " · ${it.uppercase()}" } ?: "")
    }
    val compactLine = buildString {
        if (hasTokens && tokens != null) {
            append("ВХОД ${formatTokens(inTok)} → ВЫХОД ${formatTokens(outTok)}")
            msg.cost?.takeIf { it > 0 }?.let { append(" · ${formatCost(it)}") }
        } else if (failed && !msg.error.isNullOrBlank()) {
            append(msg.error)
        } else {
            append(if (msg.meta == "auto") "АВТО" else if (msg.meta != null) "ВРУЧНУЮ" else "Сводка сжатия")
        }
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            // Collapsed: one compact row like the subagent card; tap expands the full compaction.
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onToggle() }.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Compress, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(compactLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (running) CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.8.dp, color = accent)
                else Icon(
                    if (expanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                    contentDescription = if (expanded) "Свернуть" else "Подробнее",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasTokens && tokens != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("ВХОД", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatTokens(inTok), style = MaterialTheme.typography.titleMedium.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurface)
                                if (tokens.cacheRead + tokens.cacheWrite > 0) {
                                    Text(
                                        "НОВЫЕ ${formatTokens(tokens.input)} · КЭШ ${formatTokens(tokens.cacheRead)} / ${formatTokens(tokens.cacheWrite)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Text("→", style = MaterialTheme.typography.titleLarge, color = accent, modifier = Modifier.padding(horizontal = 10.dp))
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text("ВЫХОД", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatTokens(outTok), style = MaterialTheme.typography.titleMedium.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.onSurface)
                                if (tokens.reasoning > 0) {
                                    Text("МЫСЛИ ${formatTokens(tokens.reasoning)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        val cached = tokens.cacheRead + tokens.cacheWrite
                        Text(
                            "На вход ${formatTokens(inTok)} токенов" +
                                (if (cached > 0) " (новых ${formatTokens(tokens.input)} · из кэша ${formatTokens(cached)})" else "") +
                                " → на выход ${formatTokens(outTok)} токенов" +
                                ((msg.cost ?: 0.0).takeIf { it > 0 }?.let { " · ${formatCost(it)}" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (failed && !msg.error.isNullOrBlank()) {
                        Text(msg.error ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed)
                    }
                    if (msg.text.isNotBlank()) {
                        MarkdownText(text = msg.text, onLink = onLink, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** First readable line of a notice, with markdown markers stripped, for the collapsed preview. */
private fun compactNoticePreview(text: String): String {
    val first = text.lines().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith("```") } ?: return ""
    return first.replace(Regex("[`*_#>\\[\\]()|]"), " ").replace(Regex("\\s+"), " ").trim().take(140)
}

@Composable
private fun NoticeMessage(
    title: String,
    text: String,
    accent: Color,
    onLink: (String) -> Unit = {},
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val preview = remember(text) { compactNoticePreview(text) }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Collapsed: compact notice row; tap opens the full rendered Markdown body.
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onToggle() }.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (preview.isNotBlank()) {
                        Text(preview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Icon(
                    if (expanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                    contentDescription = if (expanded) "Свернуть" else "Подробнее",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind { drawRect(color = accent, topLeft = Offset.Zero, size = Size(2.dp.toPx(), size.height)) }
                        .padding(start = 13.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                ) {
                    if (text.isNotBlank()) {
                        MarkdownText(text = text, onLink = onLink, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun DividerNotice(text: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

