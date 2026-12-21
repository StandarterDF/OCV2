package pro.opencode.mobile.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val WAVE_BARS = 64

/**
 * Voice recording strip shown in place of the composer while the microphone is active.
 * The waveform is driven by the real MediaRecorder amplitude: newest samples sit in the
 * centre and older ones spread out symmetrically, in the console's amber palette
 * (no blue sheet, no gradient background). Auto-finishes at the provider's duration limit.
 */
@Composable
fun VoiceRecordingPanel(
    recorder: android.media.MediaRecorder?,
    providerLabel: String,
    maxDurationMs: Long,
    onCancel: () -> Unit,
    onFinish: () -> Unit,
    onLimitReached: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val levels = remember { FloatArray(WAVE_BARS) { i -> 0.10f + 0.08f * abs(sin(i * 0.37f)) } }
    var frame by remember { mutableIntStateOf(0) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    val pulseTransition = rememberInfiniteTransition(label = "recording-pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "recording-dot",
    )

    LaunchedEffect(recorder) {
        val startedAt = android.os.SystemClock.elapsedRealtime()
        var smooth = 0f
        var limitSent = false
        while (true) {
            delay(36)
            val now = android.os.SystemClock.elapsedRealtime()
            val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
            // MediaRecorder reports raw PCM peaks: ordinary speech is only a few thousand
            // out of 32767, so a linear/sqrt scale barely moves. Map the useful dB range
            // (-48..-14 dBFS) to 0..1 for a visible response on normal speech.
            val db = if (amp > 0) 20f * kotlin.math.log10(amp.coerceAtLeast(1) / 32767f) else -90f
            val norm = ((db + 48f) / 34f).coerceIn(0f, 1f)
            val shaped = norm * norm * (3f - 2f * norm) // smoothstep adds contrast without clipping
            smooth = maxOf(shaped, smooth * 0.80f)
            // Keep a faint breathing line in silence so the panel feels alive.
            val breathing = 0.06f + 0.03f * ((sin(frame * 0.28f) + 1f) / 2f)
            val level = maxOf(smooth, breathing).coerceIn(0.05f, 1f)
            for (i in 0 until WAVE_BARS - 1) levels[i] = levels[i + 1]
            levels[WAVE_BARS - 1] = level
            frame++
            elapsedMs = now - startedAt
            if (elapsedMs >= maxDurationMs && !limitSent) {
                limitSent = true
                onLimitReached()
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 10.dp, top = 9.dp, bottom = 7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .graphicsLayer { alpha = pulse }
                        .clip(CircleShape)
                        .background(AccentRed),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "ЗАПИСЬ · $providerLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = AccentRed,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                Text(
                    text = formatRecordingTime(elapsedMs),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.height(4.dp))
            VoiceWaveform(
                levels = levels,
                frame = frame,
                modifier = Modifier.fillMaxWidth().height(54.dp),
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Говорите — текст появится в поле ввода",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onCancel, modifier = Modifier.height(34.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Отмена", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(2.dp))
                Surface(
                    onClick = onFinish,
                    shape = RoundedCornerShape(5.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
                        Text(
                            "Распознать",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

/** Symmetric live waveform: newest level in the centre, older levels fading out to the sides. */
@Composable
private fun VoiceWaveform(levels: FloatArray, frame: Int, modifier: Modifier = Modifier) {
    val glow = rememberInfiniteTransition(label = "wave-shimmer")
    val phase by glow.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing)),
        label = "wave-phase",
    )
    Canvas(modifier = modifier) {
        // Read the frame so every new amplitude redraws the canvas.
        @Suppress("UNUSED_VARIABLE")
        val tick = frame
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val cy = h / 2f
        val pitch = 4.4.dp.toPx()
        val count = ((w / pitch).toInt() and 1).coerceIn(17, WAVE_BARS - 1)
        val mid = (count - 1) / 2
        val barWidth = 2.3.dp.toPx()
        val step = w / count
        val maxH = h * 0.88f
        for (i in 0 until count) {
            val age = abs(i - mid)
            val level = levels[(WAVE_BARS - 1 - age).coerceAtLeast(0)].coerceIn(0f, 1f)
            val xNorm = (i - mid).toFloat() / mid.toFloat()
            val envelope = (1f - 0.62f * xNorm * xNorm).coerceIn(0.30f, 1f)
            // Gentle travelling shimmer layered on top of the measured amplitude.
            val shimmer = 0.86f + 0.14f * sin(phase + i * 0.82f)
            val wave = 0.92f + 0.08f * cos(phase * 0.7f + age * 0.55f)
            val hNorm = (level * envelope * shimmer * wave).coerceIn(0.05f, 1f)
            val barH = (maxH * hNorm).coerceAtLeast(3.dp.toPx())
            val alpha = (0.30f + 0.70f * envelope * (0.35f + 0.65f * level)).coerceIn(0.22f, 1f)
            val x = (i + 0.5f) * step
            drawLine(
                color = AccentAmber.copy(alpha = alpha),
                start = Offset(x, cy - barH / 2f),
                end = Offset(x, cy + barH / 2f),
                strokeWidth = barWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun formatRecordingTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return String.format(Locale.US, "%02d:%02d", total / 60, total % 60)
}
