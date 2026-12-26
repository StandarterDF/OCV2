package pro.opencode.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** HSV + HEX picker for the user's custom signal accent colour. */
@Composable
fun AccentPickerDialog(
    initialHex: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val start = parseAccentHex(initialHex) ?: DefaultAccent
    val startHsv = remember(initialHex) { colorToHsv(start) }
    var hue by remember(initialHex) { mutableStateOf(startHsv[0]) }
    var saturation by remember(initialHex) { mutableStateOf(startHsv[1]) }
    var brightness by remember(initialHex) { mutableStateOf(startHsv[2]) }
    val color = hsvToColor(hue, saturation, brightness)
    val hex = colorToHex(color)
    var hexInput by remember(initialHex) { mutableStateOf(colorToHex(start)) }
    var hexError by remember(initialHex) { mutableStateOf(false) }

    fun applyHsv(h: Float, s: Float, v: Float) {
        hue = h
        saturation = s
        brightness = v
        hexError = false
        hexInput = colorToHex(hsvToColor(h, s, v))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Свой цвет акцента") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val ink = if (color.luminance() > 0.179f) Color(0xFF14110A) else Color.White
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = color,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().height(58.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = hex,
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = Mono),
                            color = ink,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Text(
                    "Подберите оттенок ползунками или введите HEX-код. Цвет применяется к меткам, кнопкам, спиннерам и выделениям.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PickerSlider("Оттенок", hue, 0f..360f, "${hue.roundToInt()}°") { applyHsv(it, saturation, brightness) }
                PickerSlider("Насыщенность", saturation, 0f..1f, "${(saturation * 100).roundToInt()}%") { applyHsv(hue, it, brightness) }
                PickerSlider("Яркость", brightness, 0f..1f, "${(brightness * 100).roundToInt()}%") { applyHsv(hue, saturation, it) }
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        val cleaned = raw.take(7)
                        hexInput = cleaned
                        val parsed = parseAccentHex(cleaned)
                        hexError = parsed == null
                        if (parsed != null) {
                            val hsv = colorToHsv(parsed)
                            hue = hsv[0]
                            saturation = hsv[1]
                            brightness = hsv[2]
                        }
                    },
                    label = { Text("HEX") },
                    placeholder = { Text("#FFB000") },
                    singleLine = true,
                    isError = hexError,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    shape = RoundedCornerShape(6.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (hexError) {
                    Text("Введите цвет в формате #RRGGBB", style = MaterialTheme.typography.bodySmall, color = AccentRed)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(hex) }, enabled = !hexError) { Text("Применить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}

@Composable
private fun PickerSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
