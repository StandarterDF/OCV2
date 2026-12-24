@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package pro.opencode.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import pro.opencode.mobile.AppViewModel
import pro.opencode.mobile.data.DeepSeekTtsVoices
import pro.opencode.mobile.data.TtsProviders
import pro.opencode.mobile.data.VoiceProviders
import pro.opencode.mobile.data.deepSeekTtsVoiceSubtitle
import pro.opencode.mobile.data.deepSeekTtsVoiceTitle
import pro.opencode.mobile.data.ttsProviderSubtitle
import pro.opencode.mobile.data.ttsProviderTitle
import pro.opencode.mobile.data.voiceProviderSubtitle
import pro.opencode.mobile.data.voiceProviderTitle

/**
 * Text-to-speech provider picker: OpenCode (server model) or DeepSeek TTS with a voice.
 * The DeepSeek API key is shared with speech recognition and stored only on the phone.
 */
@Composable
fun TtsProviderSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var provider by remember { mutableStateOf(TtsProviders.normalize(vm.ttsProvider)) }
    var voice by remember { mutableStateOf(DeepSeekTtsVoices.normalize(vm.ttsVoice)) }
    var deepseekKey by remember { mutableStateOf(vm.deepseekApiKey) }
    var showDeepseek by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Озвучка ответов", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "Чем читать сообщения ассистента вслух",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            TtsProviders.all.forEach { id ->
                val selected = provider == id
                Surface(
                    onClick = { provider = id; error = null },
                    shape = RoundedCornerShape(6.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent,
                    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                ttsProviderTitle(id),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            )
                            Text(
                                ttsProviderSubtitle(id).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                        if (selected) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Выбран", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }

            if (provider == TtsProviders.DEEPSEEK) {
                Text(
                    "ГОЛОС",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                )
                DeepSeekTtsVoices.all.forEach { id ->
                    val selected = voice == id
                    Surface(
                        onClick = { voice = id; error = null },
                        shape = RoundedCornerShape(6.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent,
                        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    deepSeekTtsVoiceTitle(id),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                )
                                Text(
                                    deepSeekTtsVoiceSubtitle(id).uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (selected) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Выбран", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = deepseekKey,
                    onValueChange = { deepseekKey = it; error = null },
                    label = { Text("API-ключ DeepSeek") },
                    placeholder = { Text("sk-…") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(17.dp)) },
                    trailingIcon = {
                        IconButton(onClick = { showDeepseek = !showDeepseek }) {
                            Icon(if (showDeepseek) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "Показать ключ", modifier = Modifier.size(17.dp))
                        }
                    },
                    visualTransformation = if (showDeepseek) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(6.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "DeepSeek TTS: POST api.deepseek.com/v1/tools/tts · WAV, голоса Stella и Tide, до 10 000 символов. Используется тот же ключ, что и для распознавания речи. Ключ хранится только на телефоне и уходит лишь на api.deepseek.com. Русский текст API читает с заметным акцентом — для русского выберите «Системный (Android)».",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            } else if (provider == TtsProviders.SYSTEM) {
                Text(
                    "Озвучка системным движком Android (обычно Google TTS): русский голос звучит естественно и без ключа. Голос и скорость меняются в настройках Android → Специальные возможности → Синтез речи.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            } else {
                Text(
                    "Запрос уходит на ваш сервер OpenCode (POST /api/experimental/generate/speech) с моделью текущей сессии. Если модель не поддерживает озвучку, выберите системный TTS или DeepSeek TTS.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            if (error != null) {
                Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text("Отмена") }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        if (provider == TtsProviders.DEEPSEEK && deepseekKey.isBlank()) {
                            error = "Укажите API-ключ DeepSeek"
                            return@Button
                        }
                        vm.saveTtsSettings(provider, voice, deepseekKey)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(5.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text("Сохранить", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Speech-to-text provider picker: OpenCode (server model), DeepSeek ASR and Google Cloud
 * Speech-to-Text. Keys are stored locally and sent only to the selected provider.
 */
@Composable
fun VoiceProviderSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var provider by remember { mutableStateOf(VoiceProviders.normalize(vm.voiceProvider)) }
    var deepseekKey by remember { mutableStateOf(vm.deepseekApiKey) }
    var googleKey by remember { mutableStateOf(vm.googleApiKey) }
    var googleLanguage by remember { mutableStateOf(vm.googleSpeechLanguage) }
    var showDeepseek by remember { mutableStateOf(false) }
    var showGoogle by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Распознавание речи", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "Куда отправлять запись с микрофона для расшифровки в текст",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            VoiceProviders.all.forEach { id ->
                val selected = provider == id
                Surface(
                    onClick = { provider = id; error = null },
                    shape = RoundedCornerShape(6.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent,
                    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                voiceProviderTitle(id),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            )
                            Text(
                                voiceProviderSubtitle(id).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                        if (selected) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Выбран", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }

            when (provider) {
                VoiceProviders.DEEPSEEK -> {
                    OutlinedTextField(
                        value = deepseekKey,
                        onValueChange = { deepseekKey = it; error = null },
                        label = { Text("API-ключ DeepSeek") },
                        placeholder = { Text("sk-…") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(17.dp)) },
                        trailingIcon = {
                            IconButton(onClick = { showDeepseek = !showDeepseek }) {
                                Icon(if (showDeepseek) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "Показать ключ", modifier = Modifier.size(17.dp))
                            }
                        },
                        visualTransformation = if (showDeepseek) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(6.dp),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "DeepSeek ASR: POST api.deepseek.com/v1/tools/asr · WAV 16 кГц или Ogg Opus, до 8 МБ и 120 секунд. Язык определяется автоматически (русский поддерживается). Ключ хранится только на телефоне и уходит лишь на api.deepseek.com.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
                VoiceProviders.GOOGLE -> {
                    OutlinedTextField(
                        value = googleKey,
                        onValueChange = { googleKey = it; error = null },
                        label = { Text("API-ключ Google Cloud") },
                        placeholder = { Text("AIza…") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(17.dp)) },
                        trailingIcon = {
                            IconButton(onClick = { showGoogle = !showGoogle }) {
                                Icon(if (showGoogle) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "Показать ключ", modifier = Modifier.size(17.dp))
                            }
                        },
                        visualTransformation = if (showGoogle) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(6.dp),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = googleLanguage,
                        onValueChange = { googleLanguage = it; error = null },
                        label = { Text("Язык распознавания") },
                        placeholder = { Text("ru-RU") },
                        singleLine = true,
                        shape = RoundedCornerShape(6.dp),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Google Speech (Cloud Speech-to-Text): POST speech.googleapis.com/v1/speech:recognize с LINEAR16 WAV 16 кГц. Нужен ключ API с включённым Speech-to-Text API и биллингом; запись до ~58 секунд. Язык — код BCP-47, например ru-RU.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
                else -> {
                    Text(
                        "Запись отправляется на ваш сервер OpenCode (POST /api/experimental/generate/transcription) и расшифровывается моделью текущей сессии. Если выбранная модель не принимает аудио, переключитесь на DeepSeek ASR или Google Speech.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            if (error != null) {
                Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text("Отмена") }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        when (provider) {
                            VoiceProviders.DEEPSEEK -> if (deepseekKey.isBlank()) {
                                error = "Укажите API-ключ DeepSeek"
                                return@Button
                            }
                            VoiceProviders.GOOGLE -> {
                                if (googleKey.isBlank()) {
                                    error = "Укажите API-ключ Google"
                                    return@Button
                                }
                                if (googleLanguage.isBlank()) {
                                    error = "Укажите язык, например ru-RU"
                                    return@Button
                                }
                            }
                        }
                        vm.saveVoiceSettings(provider, deepseekKey, googleKey, googleLanguage)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(5.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text("Сохранить", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
