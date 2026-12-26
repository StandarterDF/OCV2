package pro.opencode.mobile.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pro.opencode.mobile.data.CsvTables
import pro.opencode.mobile.data.DocHtml
import pro.opencode.mobile.data.DocxParser
import pro.opencode.mobile.data.ExplorerFiles
import pro.opencode.mobile.data.ExplorerKind
import pro.opencode.mobile.data.OdsParser
import pro.opencode.mobile.data.OdtParser
import pro.opencode.mobile.data.PptxParser
import pro.opencode.mobile.data.RichDocument
import pro.opencode.mobile.data.RtfParser
import pro.opencode.mobile.data.SheetHtml
import pro.opencode.mobile.data.SlideDeck
import pro.opencode.mobile.data.WorkbookDoc
import pro.opencode.mobile.data.XlsxParser
import java.io.File

/** Off-screen document builders (pure Kotlin, safe for Dispatchers.Default). */
private sealed interface BuiltDoc {
    data class Html(val html: String, val wideViewport: Boolean = false, val title: String? = null) : BuiltDoc
}

private fun buildDocument(kind: ExplorerKind, relPath: String, bytes: ByteArray, dark: Boolean): BuiltDoc {
    val name = ExplorerFiles.fileName(relPath)
    return when (kind) {
        ExplorerKind.DOCX -> {
            val doc = DocxParser.parse(bytes)
            BuiltDoc.Html(DocHtml.document(doc, dark), title = doc.title)
        }
        ExplorerKind.ODT -> {
            val doc = OdtParser.parse(bytes)
            BuiltDoc.Html(DocHtml.document(doc, dark), title = doc.title)
        }
        ExplorerKind.RTF -> {
            val doc: RichDocument = RtfParser.parse(bytes)
            BuiltDoc.Html(DocHtml.document(doc, dark))
        }
        ExplorerKind.PPTX -> {
            val deck: SlideDeck = PptxParser.parse(bytes)
            BuiltDoc.Html(PptxParser.deckHtml(deck, dark), wideViewport = true, title = deck.title)
        }
        ExplorerKind.XLSX -> {
            val wb: WorkbookDoc = XlsxParser.parse(bytes)
            BuiltDoc.Html(SheetHtml.workbook(wb, dark))
        }
        ExplorerKind.ODS -> {
            val wb: WorkbookDoc = OdsParser.parse(bytes)
            BuiltDoc.Html(SheetHtml.workbook(wb, dark))
        }
        ExplorerKind.CSV -> {
            val wb = CsvTables.toWorkbook(bytes, name)
            BuiltDoc.Html(SheetHtml.workbook(wb, dark))
        }
        else -> throw IllegalArgumentException("Неподдерживаемый тип документа")
    }
}

/**
 * Renders DOCX / ODT / RTF / PPTX / XLSX / ODS / CSV by parsing the file into a self-contained
 * HTML page (no remote assets) and showing it in a WebView.
 */
@Composable
fun ExplorerDocumentPreview(
    relPath: String,
    kind: ExplorerKind,
    bytes: ByteArray,
    onOpenUrl: (String) -> Unit,
) {
    val dark = LocalIsDark.current
    var built by remember(relPath, bytes, dark) { mutableStateOf<BuiltDoc?>(null) }
    var error by remember(relPath, bytes, dark) { mutableStateOf<String?>(null) }
    var loading by remember(relPath, bytes, dark) { mutableStateOf(true) }

    LaunchedEffect(relPath, bytes, dark) {
        loading = true
        error = null
        built = null
        val result = withContext(Dispatchers.Default) {
            runCatching { buildDocument(kind, relPath, bytes, dark) }
        }
        result.onSuccess { built = it }
        result.onFailure { error = it.message ?: "Не удалось разобрать документ" }
        loading = false
    }

    val doc = built
    when {
        loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                Spacer(Modifier.height(10.dp))
                Text("Открываем документ…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        error != null -> DocumentError(error ?: "")
        doc is BuiltDoc.Html -> GeneratedHtmlView(
            html = doc.html,
            dark = dark,
            wideViewport = doc.wideViewport,
            onOpenUrl = onOpenUrl,
        )
        else -> DocumentError("Не удалось показать документ")
    }
}

@Composable
private fun DocumentError(message: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AccentRed, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(8.dp))
        Text("Не удалось открыть документ", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Text(message, style = MaterialTheme.typography.bodySmall, color = AccentRed, textAlign = TextAlign.Center)
    }
}

/** WebView for generated HTML (documents, spreadsheets, slides). External links go to the app browser. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun GeneratedHtmlView(
    html: String,
    dark: Boolean,
    wideViewport: Boolean,
    onOpenUrl: (String) -> Unit,
) {
    val bg = if (dark) AndroidColor.parseColor("#101113") else AndroidColor.parseColor("#efeae0")
    val onOpen by rememberUpdatedState(onOpenUrl)
    val webView = remember { mutableStateOf<WebView?>(null) }
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(bg)
                settings.javaScriptEnabled = false
                settings.domStorageEnabled = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.setSupportMultipleWindows(false)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val u = request?.url?.toString() ?: return false
                        if (u.startsWith("http://document.local/", true)) return false
                        if (u.startsWith("http://", true) || u.startsWith("https://", true)) {
                            onOpen(u)
                            return true
                        }
                        if (u.startsWith("mailto:", true)) {
                            onOpen(u)
                            return true
                        }
                        return true
                    }
                }
                webView.value = this
            }
        },
        update = { wv ->
            wv.setBackgroundColor(bg)
            val key = html.hashCode().toString() + (if (wideViewport) "w" else "n") + (if (dark) "d" else "l")
            if (wv.tag != key) {
                wv.tag = key
                wv.loadDataWithBaseURL("http://document.local/", html, "text/html", "utf-8", null)
            }
        },
        modifier = Modifier.fillMaxSize().background(if (dark) MaterialTheme.colorScheme.background else Color(0xFFEFEAE0)),
    )
}

@Composable
private fun rememberUpdatedState(newValue: (String) -> Unit): androidx.compose.runtime.State<(String) -> Unit> {
    val state = remember { mutableStateOf(newValue) }
    state.value = newValue
    return state
}

// ---------------------------------------------------------------------------
// PDF via platform android.graphics.pdf.PdfRenderer (no third-party libraries)
// ---------------------------------------------------------------------------

private class PdfDocumentState {
    private val lock = Any()
    private var renderer: PdfRenderer? = null
    private var descriptor: ParcelFileDescriptor? = null
    private var cacheFile: File? = null
    var pageCount: Int = 0
        private set

    fun open(context: Context, bytes: ByteArray): String? {
        close()
        return try {
            val dir = File(context.cacheDir, "pdf_preview").apply { mkdirs() }
            val file = File(dir, "document.pdf")
            file.writeBytes(bytes)
            cacheFile = file
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            descriptor = pfd
            val r = PdfRenderer(pfd)
            renderer = r
            pageCount = r.pageCount
            if (pageCount <= 0) {
                close()
                "В PDF нет страниц"
            } else null
        } catch (e: SecurityException) {
            close()
            "PDF защищён паролем"
        } catch (e: Exception) {
            close()
            e.message ?: "Не удалось открыть PDF"
        }
    }

    /** Renders page [index] at [widthPx] CSS pixels (scaled to a bitmap of that width). */
    fun renderPage(index: Int, widthPx: Int): Bitmap? = synchronized(lock) {
        val r = renderer ?: return null
        if (index < 0 || index >= r.pageCount) return null
        var page: PdfRenderer.Page? = null
        try {
            page = r.openPage(index)
            val srcW = page.width.coerceAtLeast(1)
            val srcH = page.height.coerceAtLeast(1)
            val targetW = widthPx.coerceIn(240, 1400)
            val targetH = (targetW.toLong() * srcH / srcW).toInt().coerceAtLeast(1).coerceAtMost(4000)
            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(AndroidColor.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
        } catch (e: Exception) {
            null
        } finally {
            runCatching { page?.close() }
        }
    }

    fun close() {
        synchronized(lock) {
            runCatching { renderer?.close() }
            renderer = null
            runCatching { descriptor?.close() }
            descriptor = null
            runCatching { cacheFile?.delete() }
            cacheFile = null
            pageCount = 0
        }
    }
}

@Composable
fun PdfPreview(bytes: ByteArray) {
    val context = LocalContext.current
    val state = remember(bytes) { PdfDocumentState() }
    var error by remember(bytes) { mutableStateOf<String?>(null) }
    var pageCount by remember(bytes) { mutableStateOf(0) }

    LaunchedEffect(bytes) {
        val err = withContext(Dispatchers.IO) { state.open(context, bytes) }
        error = err
        pageCount = state.pageCount
    }
    DisposableEffect(bytes) {
        onDispose { state.close() }
    }

    if (error != null) {
        DocumentError(error ?: "")
        return
    }
    if (pageCount == 0) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val renderWidth = (maxWidthPx * 1.15f).toInt().coerceIn(360, 1400)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Text(
                    text = "PDF · $pageCount ${pageWord(pageCount)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items((0 until pageCount).toList(), key = { it }) { index ->
                PdfPageItem(state, index, renderWidth)
            }
        }
    }
}

private fun pageWord(n: Int): String {
    val mod100 = n % 100
    if (mod100 in 11..14) return "страниц"
    return when (n % 10) {
        1 -> "страница"
        2, 3, 4 -> "страницы"
        else -> "страниц"
    }
}

@Composable
private fun PdfPageItem(state: PdfDocumentState, index: Int, widthPx: Int) {
    var bitmap by remember(index, widthPx) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(index, widthPx) { mutableStateOf(false) }
    LaunchedEffect(index, widthPx) {
        bitmap = withContext(Dispatchers.IO) { state.renderPage(index, widthPx) }
        failed = bitmap == null
    }
    val bmp = bitmap
    when {
        bmp != null -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White, RoundedCornerShape(4.dp))
                .padding(0.dp),
        ) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Страница ${index + 1}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().aspectRatio(bmp.width.toFloat() / bmp.height.coerceAtLeast(1)),
            )
        }
        failed -> Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().height(160.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(
                    "Не удалось отрисовать страницу ${index + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        else -> Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(0.707f).background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(
                text = "${index + 1}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.Transparent,
            )
        }
    }
}
