package pro.opencode.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Bottom sheet that closes only after a deliberate downward drag (35% of its height)
 * or a scrim tap. A short downward flick snaps back instead of dismissing.
 */
@Stable
class AppSheetState internal constructor() {
    internal var visible by mutableStateOf(true)

    suspend fun hide() {
        visible = false
    }

    suspend fun expand() {
        visible = true
    }

    val isVisible: Boolean
        get() = visible
}

@Composable
fun rememberModalBottomSheetState(skipPartiallyExpanded: Boolean = false): AppSheetState {
    return remember { AppSheetState() }
}

@Composable
fun ModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: AppSheetState = rememberModalBottomSheetState(),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    shape: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    scrimColor: Color = Color.Black.copy(alpha = 0.32f),
    content: @Composable ColumnScope.() -> Unit,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var sheetHeight by remember { mutableIntStateOf(0) }
    var closing by remember { mutableStateOf(false) }
    var nestedDrag by remember { mutableStateOf(false) }
    var animationJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) {
        (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        onDispose {
            animationJob?.cancel()
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
        ) {
            val maxHeightPx = with(LocalDensity.current) { maxHeight.toPx() }
            var offsetY by remember { mutableFloatStateOf(maxHeightPx) }

            LaunchedEffect(Unit) {
                animationJob = launch {
                    animate(
                        initialValue = offsetY,
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 240),
                    ) { value, _ ->
                        offsetY = value
                    }
                }
            }

            fun animateBack() {
                animationJob?.cancel()
                animationJob = scope.launch {
                    animate(
                        initialValue = offsetY,
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 220),
                    ) { value, _ ->
                        offsetY = value
                    }
                }
            }

            fun dismiss() {
                if (closing) return
                closing = true
                animationJob?.cancel()
                val target = if (sheetHeight > 0) sheetHeight.toFloat() else maxHeightPx
                animationJob = scope.launch {
                    animate(
                        initialValue = offsetY,
                        targetValue = target,
                        animationSpec = tween(durationMillis = 190),
                    ) { value, _ ->
                        offsetY = value
                    }
                    onDismissRequest()
                }
            }

            fun finishDrag() {
                if (closing) return
                val threshold = if (sheetHeight > 0) sheetHeight * 0.35f else maxHeightPx * 0.35f
                if (offsetY >= threshold) {
                    dismiss()
                } else {
                    animateBack()
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // Draw-phase alpha: dragging/dismissing must not recompose the whole sheet.
                    .graphicsLayer {
                        alpha = if (sheetHeight > 0) {
                            (1f - offsetY / sheetHeight.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                    }
                    .background(scrimColor)
                    .pointerInput(Unit) {
                        detectTapGestures { dismiss() }
                    },
            )

            Surface(
                modifier = modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .graphicsLayer { translationY = offsetY }
                    .onSizeChanged { sheetHeight = it.height }
                    .nestedScroll(
                        object : NestedScrollConnection {
                            override fun onPostScroll(
                                consumed: Offset,
                                available: Offset,
                                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
                            ): Offset {
                                if (closing || available.y <= 0f) return Offset.Zero
                                nestedDrag = true
                                animationJob?.cancel()
                                offsetY = (offsetY + available.y).coerceAtLeast(0f)
                                return Offset(0f, available.y)
                            }

                            override fun onPreScroll(
                                available: Offset,
                                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
                            ): Offset {
                                if (closing || !nestedDrag || available.y >= 0f || offsetY <= 0f) return Offset.Zero
                                animationJob?.cancel()
                                val consumed = maxOf(available.y, -offsetY)
                                offsetY += consumed
                                return Offset(0f, consumed)
                            }

                            override suspend fun onPreFling(available: Velocity): Velocity {
                                if (nestedDrag) {
                                    nestedDrag = false
                                    if (!closing && offsetY > 0f) finishDrag()
                                }
                                return Velocity.Zero
                            }

                            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                                if (nestedDrag) {
                                    nestedDrag = false
                                    if (!closing && offsetY > 0f) finishDrag()
                                }
                                return Velocity.Zero
                            }
                        },
                    )
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                if (!closing && !nestedDrag) animationJob?.cancel()
                            },
                            onVerticalDrag = { change, dragAmount ->
                                if (!closing && !nestedDrag) {
                                    change.consume()
                                    offsetY = (offsetY + dragAmount).coerceAtLeast(0f)
                                }
                            },
                            onDragEnd = { if (!nestedDrag) finishDrag() },
                            onDragCancel = { if (!nestedDrag) finishDrag() },
                        )
                    },
                shape = shape,
                color = containerColor,
                contentColor = contentColor,
                tonalElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 40.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp, bottom = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 32.dp, height = 4.dp)
                                .background(
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    RoundedCornerShape(2.dp),
                                ),
                        )
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        content = content,
                    )
                }
            }
        }
    }
}
