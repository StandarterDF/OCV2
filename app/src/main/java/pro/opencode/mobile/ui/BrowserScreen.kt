package pro.opencode.mobile.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.runBlocking
import pro.opencode.mobile.AppViewModel
import pro.opencode.mobile.data.LocalSites
import pro.opencode.mobile.net.RelayHttpResponse
import java.io.ByteArrayInputStream

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(vm: AppViewModel, initialUrl: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val relayOn = rememberUpdatedState(vm.localSitesRelay)
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var address by remember { mutableStateOf(initialUrl) }
    var progress by remember { mutableIntStateOf(0) }
    var pageTitle by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var relayedPage by remember { mutableStateOf(false) }
    var addressFocused by remember { mutableStateOf(false) }

    fun load(input: String) {
        val target = LocalSites.normalizeAddress(input)
        if (target.isEmpty()) return
        focusManager.clearFocus()
        errorText = null
        address = target
        currentUrl = target
        webView?.loadUrl(target)
    }

    LaunchedEffect(Unit) {
        webView?.loadUrl(LocalSites.normalizeAddress(initialUrl))
    }

    BackHandler {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else onClose()
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.stopLoading()
            webView?.destroy()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .imePadding(),
    ) {
        // ---- top chrome: back button + rounded search/address bar with "Найти" ----
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                onClick = {
                    val wv = webView
                    if (wv != null && wv.canGoBack()) wv.goBack() else onClose()
                },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Назад",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    1.dp,
                    if (addressFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                        if (address.isBlank()) {
                            Text(
                                "Адрес или поиск",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BasicTextField(
                            value = address,
                            onValueChange = { address = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { load(address) }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { addressFocused = it.isFocused },
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        onClick = { load(address) },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.height(38.dp),
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                            Text(
                                "Найти",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.Transparent,
                drawStopIndicator = {},
            )
        } else {
            Spacer(Modifier.height(2.dp))
        }

        // ---- page ----
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.setSupportMultipleWindows(false)
                        settings.userAgentString = settings.userAgentString + " OCV2/2.0"
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }
                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                pageTitle = title ?: ""
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                loading = true
                                errorText = null
                                if (url != null) {
                                    currentUrl = url
                                    if (address != url) address = url
                                    relayedPage = relayOn.value && LocalSites.shouldRelay(url)
                                }
                            }
                            override fun onPageFinished(view: WebView?, url: String?) {
                                loading = false
                                canGoBack = view?.canGoBack() ?: false
                                canGoForward = view?.canGoForward() ?: false
                                if (url != null) {
                                    currentUrl = url
                                    address = url
                                    relayedPage = relayOn.value && LocalSites.shouldRelay(url)
                                }
                            }
                            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                                if (request?.isForMainFrame == true) {
                                    errorText = error?.description?.toString() ?: "Не удалось загрузить страницу"
                                    loading = false
                                }
                            }
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val uri = request?.url ?: return false
                                return if (uri.scheme == "http" || uri.scheme == "https") {
                                    false
                                } else {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    true
                                }
                            }
                            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                                val req = request ?: return null
                                val url = req.url?.toString() ?: return null
                                if (!relayOn.value) return null
                                if (!LocalSites.shouldRelay(url)) return null
                                val mainFrame = req.isForMainFrame
                                // A remote page must not reach localhost/LAN through the PC relay:
                                // only the main frame or subresources of an already-local page are allowed.
                                val pageLocal = LocalSites.shouldRelay(view?.url.orEmpty())
                                if (!mainFrame && !pageLocal) return null
                                return runCatching {
                                    relayWebResponse(
                                        relay = vm.relay,
                                        url = url,
                                        method = req.method ?: "GET",
                                        headers = req.requestHeaders ?: emptyMap(),
                                        mainFrame = mainFrame,
                                        onRedirect = { target -> view?.post { webView?.loadUrl(target) } },
                                    )
                                }.getOrElse { e ->
                                    val msg = (e.message ?: "ошибка").replace("<", "&lt;").take(240)
                                    if (mainFrame) {
                                        val html = "<html><body style=\"background:#000;color:#eee;font-family:monospace;padding:24px\">" +
                                            "<b>Не удалось открыть сайт через ПК</b><br><br>" + msg +
                                            "<br><br><small>Нужен Node.js на компьютере с OpenCode.</small></body></html>"
                                        WebResourceResponse("text/html", "utf-8", 502, "Relay error", mapOf("Cache-Control" to "no-store"), ByteArrayInputStream(html.toByteArray()))
                                    } else {
                                        WebResourceResponse("text/plain", "utf-8", 502, "Relay error", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                                    }
                                }
                            }
                        }
                        loadUrl(LocalSites.normalizeAddress(initialUrl))
                        webView = this
                    }
                },
                update = { wv ->
                    if (webView == null) webView = wv
                },
                modifier = Modifier.fillMaxSize(),
            )
            if (errorText != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, AccentRed.copy(alpha = 0.35f)),
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                ) {
                    Column(modifier = Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Страница не загрузилась", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(6.dp))
                        Text(errorText ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed)
                        Spacer(Modifier.height(12.dp))
                        Surface(onClick = { load(currentUrl) }, shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                            Text("Повторить", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                        }
                    }
                }
            }
        }

        // ---- floating bottom bar: history, title/host, PC relay toggle, refresh, open externally ----
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 6.dp,
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    BarIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        description = "Назад по истории",
                        enabled = canGoBack,
                        onClick = { webView?.goBack() },
                    )
                    BarIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowForward,
                        description = "Вперёд по истории",
                        enabled = canGoForward,
                        onClick = { webView?.goForward() },
                    )
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            text = pageTitle.ifBlank { currentUrl },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val https = currentUrl.startsWith("https://", true)
                            Icon(
                                if (https) Icons.Rounded.Lock else Icons.Rounded.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(11.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = buildString {
                                    append(LocalSites.hostLabel(currentUrl).ifBlank { currentUrl })
                                    if (relayedPage && vm.localSitesRelay) append("  ·  ПК")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (relayedPage && vm.localSitesRelay) AccentAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    // PC relay toggle: local/LAN sites are fetched by the computer running OpenCode.
                    BarIconButton(
                        icon = Icons.Rounded.Computer,
                        description = if (vm.localSitesRelay) "Локальные сайты через ПК: включено" else "Локальные сайты через ПК: выключено",
                        enabled = true,
                        tint = if (vm.localSitesRelay) AccentAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        background = if (vm.localSitesRelay) AccentAmber.copy(alpha = 0.16f) else Color.Transparent,
                        onClick = { vm.changeLocalSitesRelay(!vm.localSitesRelay) },
                    )
                    BarIconButton(
                        icon = Icons.Rounded.Refresh,
                        description = "Обновить",
                        enabled = true,
                        onClick = { webView?.reload() },
                    )
                    BarIconButton(
                        icon = Icons.Rounded.OpenInNew,
                        description = "Открыть в системном браузере",
                        enabled = true,
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        },
                    )
                }
            }
            Surface(
                onClick = onClose,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 6.dp,
                modifier = Modifier.size(56.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть браузер", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

/** Compact 36dp icon button for the floating browser bar. */
@Composable
private fun BarIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    tint: Color? = null,
    background: Color = Color.Transparent,
) {
    val color = tint ?: if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(background)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = color, modifier = Modifier.size(19.dp))
    }
}

/**
 * Fetch a local/LAN URL through the server's shell relay and wrap it into a WebResourceResponse.
 * Redirects are followed internally (up to 5 hops). When the main frame redirects to another URL,
 * the WebView is asked to load the final URL and an empty meta-refresh page is returned for this hop.
 */
private fun relayWebResponse(
    relay: pro.opencode.mobile.net.LocalRelay,
    url: String,
    method: String,
    headers: Map<String, String>,
    mainFrame: Boolean,
    onRedirect: (String) -> Unit,
): WebResourceResponse {
    var target = url
    var currentMethod = method
    var resp: RelayHttpResponse? = null
    for (hop in 0..5) {
        val r = runBlocking { relay.fetch(target, currentMethod, headers) }
        resp = r
        val location = r.header("location")
        if (r.status in 300..399 && !location.isNullOrBlank()) {
            target = resolveLocation(target, location)
            if (r.status == 303 || r.status == 301 || r.status == 302) currentMethod = "GET"
            continue
        }
        break
    }
    val r = resp ?: throw IllegalStateException("Пустой ответ")
    if (mainFrame && target != url) {
        onRedirect(target)
        val esc = target.replace("&", "&amp;").replace("\"", "%22").replace("<", "&lt;")
        val html = "<html><head><meta http-equiv=\"refresh\" content=\"0;url=$esc\"></head><body></body></html>"
        return WebResourceResponse("text/html", "utf-8", 200, "OK", mapOf("Cache-Control" to "no-store"), ByteArrayInputStream(html.toByteArray()))
    }
    val contentType = r.header("content-type") ?: "application/octet-stream"
    val mime = contentType.substringBefore(';').trim().lowercase().ifBlank { "application/octet-stream" }
    val charset = Regex("charset=([^;]+)", RegexOption.IGNORE_CASE).find(contentType)?.groupValues?.getOrNull(1)?.trim()?.trim('"')
    val isText = mime.startsWith("text/") || mime.contains("json") || mime.contains("javascript") ||
        mime.contains("xml") || mime.contains("svg") || mime.contains("x-www-form-urlencoded") || mime == "application/xhtml+xml"
    val encoding = if (isText) charset?.ifBlank { null } ?: "utf-8" else null
    val outHeaders = HashMap<String, String>()
    r.headers.forEach { (k, v) ->
        val lk = k.lowercase()
        if (lk != "content-encoding" && lk != "content-length" && lk != "transfer-encoding" && lk != "connection" && lk != "set-cookie") {
            outHeaders[k] = v
        }
    }
    val data = if (r.status == 204 || r.status == 304) null else ByteArrayInputStream(r.body)
    return WebResourceResponse(mime, encoding, r.status, r.statusText.ifBlank { reasonPhrase(r.status) }, outHeaders, data)
}

private fun resolveLocation(base: String, location: String): String {
    return try {
        val l = java.net.URI(location)
        if (l.isAbsolute) location else java.net.URI(base).resolve(l).toString()
    } catch (_: Exception) {
        location
    }
}

private fun reasonPhrase(code: Int): String = when (code) {
    200 -> "OK"
    201 -> "Created"
    204 -> "No Content"
    301 -> "Moved Permanently"
    302 -> "Found"
    304 -> "Not Modified"
    400 -> "Bad Request"
    401 -> "Unauthorized"
    403 -> "Forbidden"
    404 -> "Not Found"
    500 -> "Internal Server Error"
    502 -> "Bad Gateway"
    else -> "HTTP $code"
}
