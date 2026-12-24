package pro.opencode.mobile.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import pro.opencode.mobile.data.QrDecoder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Full-screen QR scanner (CameraX + ZXing) with a gallery fallback.
 * Used to scan the pairing QR that `opencode pair` prints on the computer.
 */
@Composable
fun QrScannerDialog(
    onResult: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var asked by remember { mutableStateOf(false) }
    var galleryError by remember { mutableStateOf<String?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            val text = QrDecoder.decodeImage(context, uri)
            if (text != null) onResult(text) else galleryError = "На картинке не найден QR-код"
        }
    }
    val pickFromGallery = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    LaunchedEffect(Unit) {
        if (!granted && !asked) {
            asked = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (granted) {
                CameraScanner(onResult = onResult, onPickImage = pickFromGallery, onClose = onDismiss, galleryError = galleryError)
            } else {
                PermissionPlaceholder(
                    onRequest = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    onPickImage = pickFromGallery,
                    onClose = onDismiss,
                    galleryError = galleryError,
                )
            }
        }
    }
}

@Composable
private fun CameraScanner(
    onResult: (String) -> Unit,
    onPickImage: () -> Unit,
    onClose: () -> Unit,
    galleryError: String?,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val executor = remember { Executors.newSingleThreadExecutor() }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torch by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var noFrames by remember { mutableStateOf(false) }
    val delivered = remember { AtomicBoolean(false) }
    val frameCount = remember { AtomicInteger(0) }

    LaunchedEffect(Unit) {
        delay(5000)
        if (frameCount.get() == 0 && camera != null) noFrames = true
    }

    DisposableEffect(Unit) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                val provider = future.get()
                val preview = Preview.Builder().build().apply { setSurfaceProvider(previewView.surfaceProvider) }
                val resolution = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            android.util.Size(1280, 720),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                        )
                    )
                    .build()
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolution)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { proxy ->
                    frameCount.incrementAndGet()
                    decodeFrame(proxy)?.let { text ->
                        if (delivered.compareAndSet(false, true)) {
                            previewView.post { onResult(text) }
                        }
                    }
                }
                provider.unbindAll()
                camera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }.onFailure {
                error = it.message ?: it.javaClass.simpleName
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
            executor.shutdownNow()
        }
    }

    LaunchedEffect(torch) {
        runCatching { camera?.cameraControl?.enableTorch(torch) }
    }

    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
    FinderOverlay()

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(16.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Сканирование QR-кода", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text("Наведите камеру на QR из «opencode pair»", color = Color(0xFFB8C0D0), fontSize = 11.sp)
            }
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = Color.White) }
        }

        Spacer(Modifier.weight(1f))

        if (galleryError != null) {
            Text(
                galleryError,
                color = AccentRed,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 10.dp),
            )
        }
        if (noFrames && error == null) {
            Text(
                "Камера не отдаёт картинку. Проверьте доступ к камере или откройте QR из галереи.",
                color = Color(0xFFB8C0D0), fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 10.dp),
            )
        }
        if (error != null) {
            Text(
                "Камера недоступна: $error\nОткройте QR-код из галереи.",
                color = Color(0xFFB8C0D0), fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 10.dp),
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(28.dp)).padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            OutlinedButton(onClick = { torch = !torch }, enabled = camera != null) {
                Icon(if (torch) Icons.Rounded.FlashOff else Icons.Rounded.FlashOn, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (torch) "Выключить свет" else "Фонарик", fontSize = 12.sp)
            }
            OutlinedButton(onClick = onPickImage) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Из галереи", fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(56.dp))
    }
}

@Composable
private fun PermissionPlaceholder(onRequest: () -> Unit, onPickImage: () -> Unit, onClose: () -> Unit, galleryError: String?) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp)) {
        IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd)) {
            Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.align(Alignment.Center).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Нужен доступ к камере", color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Разрешите съёмку, чтобы отсканировать QR-код подключения с компьютера. Без камеры можно открыть готовую картинку с кодом из галереи.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, textAlign = TextAlign.Center,
            )
            if (galleryError != null) {
                Spacer(Modifier.height(8.dp))
                Text(galleryError, color = AccentRed, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRequest, shape = RoundedCornerShape(14.dp)) { Text("Разрешить камеру") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onPickImage, shape = RoundedCornerShape(14.dp)) { Text("Открыть картинку с QR-кодом") }
        }
    }
}

@Composable
private fun FinderOverlay() {
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val side = size.minDimension * 0.68f
            val left = (size.width - side) / 2f
            val top = (size.height - side) / 2f
            val stroke = 4.dp.toPx()
            val arm = side * 0.18f
            val color = AccentBlue

            val dim = Color.Black.copy(alpha = 0.45f)
            drawRect(dim, topLeft = Offset.Zero, size = Size(size.width, top))
            drawRect(dim, topLeft = Offset(0f, top + side), size = Size(size.width, size.height - top - side))
            drawRect(dim, topLeft = Offset(0f, top), size = Size(left, side))
            drawRect(dim, topLeft = Offset(left + side, top), size = Size(size.width - left - side, side))

            val corners = listOf(
                Offset(left, top) to Pair(1f, 1f),
                Offset(left + side, top) to Pair(-1f, 1f),
                Offset(left, top + side) to Pair(1f, -1f),
                Offset(left + side, top + side) to Pair(-1f, -1f),
            )
            corners.forEach { (point, dir) ->
                drawLine(color, point, Offset(point.x + arm * dir.first, point.y), strokeWidth = stroke)
                drawLine(color, point, Offset(point.x, point.y + arm * dir.second), strokeWidth = stroke)
            }
            drawRect(color.copy(alpha = 0.25f), topLeft = Offset(left, top), size = Size(side, side), style = Stroke(width = 1.dp.toPx()))
        }
    }
}

private fun decodeFrame(proxy: ImageProxy): String? = try {
    val plane = proxy.planes.firstOrNull()
    if (plane == null) {
        null
    } else {
        QrDecoder.decodeYuvPlane(
            buffer = plane.buffer,
            width = proxy.width,
            height = proxy.height,
            rowStride = plane.rowStride,
            pixelStride = plane.pixelStride,
        )
    }
} finally {
    proxy.close()
}
