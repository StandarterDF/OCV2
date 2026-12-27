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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import kotlinx.coroutines.delay
import pro.opencode.mobile.AppViewModel
import pro.opencode.mobile.data.DeepSeekTtsVoices
import pro.opencode.mobile.data.KIE_DEFAULT_TTS_MODEL
import pro.opencode.mobile.data.TinyAsrCatalog
import pro.opencode.mobile.data.TtsProviders
import pro.opencode.mobile.data.VoiceProviders
import pro.opencode.mobile.data.deepSeekTtsVoiceSubtitle
import pro.opencode.mobile.data.deepSeekTtsVoiceTitle
import pro.opencode.mobile.data.voiceModelPriceLabel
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
    var modelKey by remember { mutableStateOf(vm.ttsModel) }
    var kieModelKey by remember { mutableStateOf(vm.kieTtsModel) }
    var deepseekKey by remember { mutableStateOf(vm.deepseekApiKey) }
    var kieKey by remember { mutableStateOf(vm.kieApiKey) }
    var showDeepseek by remember { mutableStateOf(false) }
    var showKie by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        vm.loadSpeechModels()
        if (provider == TtsProviders.KIE && kieKey.isNotBlank()) vm.loadKieSpeechModels(kieKey)
    }
    LaunchedEffect(vm.speechModels) {
        val list = vm.speechModels
        if (list.isNotEmpty() && (modelKey.isBlank() || list.none { it.key == modelKey })) {
            modelKey = list.first().key
        }
    }
    LaunchedEffect(provider, kieKey) {
        if (provider == TtsProviders.KIE && kieKey.isNotBlank()) {
            delay(650)
            vm.loadKieSpeechModels(kieKey)
        }
    }
    LaunchedEffect(vm.kieSpeechModels) {
        val list = vm.kieSpeechModels
        if (list.isNotEmpty() && (kieModelKey.isBlank() || list.none { it.model == kieModelKey })) {
            kieModelKey = list.firstOrNull { it.model == KIE_DEFAULT_TTS_MODEL }?.model ?: list.first().model
        }
    }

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

            when (provider) {
            TtsProviders.DEEPSEEK -> {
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
            }
            TtsProviders.SYSTEM -> {
                Text(
                    "Озвучка системным движком Android (обычно Google TTS): русский голос звучит естественно и без ключа. Голос и скорость меняются в настройках Android → Специальные возможности → Синтез речи.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            TtsProviders.KIE -> {
                OutlinedTextField(
                    value = kieKey,
                    onValueChange = { kieKey = it; error = null },
                    label = { Text("API-ключ KIE") },
                    placeholder = { Text("kie-…") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(17.dp)) },
                    trailingIcon = {
                        IconButton(onClick = { showKie = !showKie }) {
                            Icon(if (showKie) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "Показать ключ", modifier = Modifier.size(17.dp))
                        }
                    },
                    visualTransformation = if (showKie) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(6.dp),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                VoiceModelPicker(
                    label = "МОДЕЛЬ ОЗВУЧКИ",
                    options = vm.kieSpeechModels.map {
                        VoicePickOption(
                            key = it.model,
                            title = it.displayTitle,
                            subtitle = "${it.provider.ifBlank { "KIE" }} · ${it.model}".uppercase(),
                            price = it.priceLabel,
                        )
                    },
                    selectedKey = kieModelKey,
                    loading = vm.kieSpeechModelsLoading,
                    error = vm.kieSpeechModelsError,
                    onSelect = { kieModelKey = it; error = null },
                    onRetry = { vm.loadKieSpeechModels(kieKey) },
                    emptyHint = "Введите API-ключ KIE — список моделей загрузится с api.kie.ai",
                )
                Text(
                    "Kie.ai TTS: ElevenLabs (голос Sarah) и Gemini TTS, задача создаётся через api.kie.ai и результат скачивается в приложение. Ключ KIE общий для озвучки и распознавания, хранится только на телефоне.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            else -> {
                VoiceModelPicker(
                    label = "МОДЕЛЬ ОЗВУЧКИ",
                    options = vm.speechModels.map {
                        VoicePickOption(
                            key = it.key,
                            title = it.name,
                            subtitle = "${it.providerName} · ${it.modelID}".uppercase(),
                            price = voiceModelPriceLabel(it, vm.voicePrices),
                        )
                    },
                    selectedKey = modelKey,
                    loading = vm.speechModelsLoading,
                    error = vm.speechModelsError,
                    onSelect = { modelKey = it; error = null },
                    onRetry = { vm.loadSpeechModels() },
                )
                Text(
                    "Запрос уходит на ваш сервер OpenCode (POST /api/experimental/generate/speech) с выбранной моделью озвучки. Список моделей загружается с сервера (GET /api/model?types=speech).",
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
                            TtsProviders.DEEPSEEK -> if (deepseekKey.isBlank()) {
                                error = "Укажите API-ключ DeepSeek"
                                return@Button
                            }
                            TtsProviders.KIE -> if (kieKey.isBlank()) {
                                error = "Укажите API-ключ KIE"
                                return@Button
                            }
                            TtsProviders.OPENCODE -> if (modelKey.isBlank()) {
                                error = "Загрузите список и выберите модель озвучки"
                                return@Button
                            }
                        }
                        vm.saveTtsSettings(provider, voice, deepseekKey, modelKey, kieKey, kieModelKey)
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
    var modelKey by remember { mutableStateOf(vm.voiceModel) }
    var kieModelKey by remember { mutableStateOf(vm.kieVoiceModel) }
    var deepseekKey by remember { mutableStateOf(vm.deepseekApiKey) }
    var googleKey by remember { mutableStateOf(vm.googleApiKey) }
    var googleLanguage by remember { mutableStateOf(vm.googleSpeechLanguage) }
    var tinyLang by remember { mutableStateOf(TinyAsrCatalog.normalizeLanguage(vm.tinyAsrLanguage)) }
    var tinyLangExpanded by remember { mutableStateOf(false) }
    var kieKey by remember { mutableStateOf(vm.kieApiKey) }
    var showDeepseek by remember { mutableStateOf(false) }
    var showGoogle by remember { mutableStateOf(false) }
    var showKie by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        vm.loadTranscriptionModels()
        if (provider == VoiceProviders.KIE && kieKey.isNotBlank()) vm.loadKieTranscriptionModels(kieKey)
    }
    LaunchedEffect(vm.transcriptionModels) {
        val list = vm.transcriptionModels
        if (list.isNotEmpty() && (modelKey.isBlank() || list.none { it.key == modelKey })) {
            modelKey = list.first().key
        }
    }
    LaunchedEffect(provider, kieKey) {
        if (provider == VoiceProviders.KIE && kieKey.isNotBlank()) {
            delay(650)
            vm.loadKieTranscriptionModels(kieKey)
        }
    }
    LaunchedEffect(vm.kieTranscriptionModels) {
        val list = vm.kieTranscriptionModels
        if (list.isNotEmpty() && (kieModelKey.isBlank() || list.none { it.model == kieModelKey })) {
            kieModelKey = list.first().model
        }
    }
    val transcriptionChoices = remember(vm.transcriptionModels, vm.models) {
        (vm.transcriptionModels + vm.models.filter { "audio" in it.inputModalities }).distinctBy { it.key }
    }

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
                VoiceProviders.TINYASR -> {
                    val selectedLang = TinyAsrCatalog.language(tinyLang)
                    val modelBytes = TinyAsrCatalog.models[selectedLang.modelId] ?: 0L
                    val sizeMb = ((modelBytes + 1024 * 1024 - 1) / (1024 * 1024)).coerceAtLeast(1)
                    val downloaded = selectedLang.modelId in vm.tinyAsrDownloadedModels
                    Text(
                        "ЯЗЫК РАСПОЗНАВАНИЯ",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                    )
                    Surface(
                        onClick = { tinyLangExpanded = !tinyLangExpanded },
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    selectedLang.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    "${selectedLang.code} · tinyasr · ${selectedLang.modelId} · $sizeMb МБ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                )
                            }
                            Text(
                                if (tinyLangExpanded) "Свернуть" else "Изменить",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    if (tinyLangExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(240.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            TinyAsrCatalog.languages.forEach { lang ->
                                val isSelected = lang.code == selectedLang.code
                                Surface(
                                    onClick = {
                                        if (!vm.tinyAsrDownloading) {
                                            tinyLang = lang.code
                                            tinyLangExpanded = false
                                            error = null
                                        }
                                    },
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else Color.Transparent,
                                    border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            lang.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            lang.code.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    when {
                        vm.tinyAsrDownloading -> {
                            LinearProgressIndicator(
                                progress = { vm.tinyAsrProgress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                "Загрузка модели… ${(vm.tinyAsrProgress * 100).toInt()}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        downloaded -> {
                            Text(
                                "Модель скачана · распознавание работает без интернета",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        else -> {
                            Button(
                                onClick = { vm.downloadTinyAsrModel(tinyLang) },
                                shape = RoundedCornerShape(5.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            ) {
                                Text("Скачать модель · $sizeMb МБ", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (vm.tinyAsrError != null) {
                        Text(vm.tinyAsrError ?: "", style = MaterialTheme.typography.bodySmall, color = AccentRed)
                    }
                    Text(
                        "TinyASR распознаёт речь прямо на телефоне: аудио никуда не отправляется. Модель языка (~$sizeMb МБ) скачивается один раз с GitHub; для работы нужны только она и встроенные VAD/абзацы (~3 МБ). Лицензия библиотеки и моделей — GPL-3.0.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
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
                VoiceProviders.KIE -> {
                    OutlinedTextField(
                        value = kieKey,
                        onValueChange = { kieKey = it; error = null },
                        label = { Text("API-ключ KIE") },
                        placeholder = { Text("kie-…") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(17.dp)) },
                        trailingIcon = {
                            IconButton(onClick = { showKie = !showKie }) {
                                Icon(if (showKie) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "Показать ключ", modifier = Modifier.size(17.dp))
                            }
                        },
                        visualTransformation = if (showKie) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(6.dp),
                        colors = fieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    VoiceModelPicker(
                        label = "МОДЕЛЬ РАСПОЗНАВАНИЯ",
                        options = vm.kieTranscriptionModels.map {
                            VoicePickOption(
                                key = it.model,
                                title = it.displayTitle,
                                subtitle = "${it.provider.ifBlank { "KIE" }} · ${it.model}".uppercase(),
                                price = it.priceLabel,
                            )
                        },
                        selectedKey = kieModelKey,
                        loading = vm.kieTranscriptionModelsLoading,
                        error = vm.kieTranscriptionModelsError,
                        onSelect = { kieModelKey = it; error = null },
                        onRetry = { vm.loadKieTranscriptionModels(kieKey) },
                        emptyHint = "Введите API-ключ KIE — список моделей загрузится с api.kie.ai",
                    )
                    Text(
                        "Kie.ai ASR: запись загружается во временное хранилище KIE, затем задача Nemotron 3.5 Transcribe расшифровывает её (до 120 секунд за запись). Ключ KIE общий для озвучки и распознавания, хранится только на телефоне.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
                else -> {
                    VoiceModelPicker(
                        label = "МОДЕЛЬ РАСПОЗНАВАНИЯ",
                        options = transcriptionChoices.map {
                            VoicePickOption(
                                key = it.key,
                                title = it.name,
                                subtitle = "${it.providerName} · ${it.modelID}".uppercase(),
                                price = voiceModelPriceLabel(it, vm.voicePrices),
                            )
                        },
                        selectedKey = modelKey,
                        loading = vm.transcriptionModelsLoading,
                        error = vm.transcriptionModelsError,
                        onSelect = { modelKey = it; error = null },
                        onRetry = { vm.loadTranscriptionModels() },
                    )
                    Text(
                        "Запись отправляется на ваш сервер OpenCode (POST /api/experimental/generate/transcription) с выбранной моделью распознавания. Список моделей загружается с сервера (GET /api/model?types=transcription).",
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
                            VoiceProviders.KIE -> if (kieKey.isBlank()) {
                                error = "Укажите API-ключ KIE"
                                return@Button
                            }
                            VoiceProviders.OPENCODE -> if (modelKey.isBlank()) {
                                error = "Загрузите список и выберите модель распознавания"
                                return@Button
                            }
                            VoiceProviders.TINYASR -> {
                                val lang = TinyAsrCatalog.language(tinyLang)
                                if (lang.modelId !in vm.tinyAsrDownloadedModels) {
                                    error = "Скачайте модель языка «${lang.title}»"
                                    return@Button
                                }
                            }
                        }
                        vm.saveVoiceSettings(provider, deepseekKey, googleKey, googleLanguage, modelKey, kieKey, kieModelKey, tinyLang)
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

private data class VoicePickOption(
    val key: String,
    val title: String,
    val subtitle: String,
    val price: String,
)

@Composable
private fun VoiceModelPicker(
    label: String,
    options: List<VoicePickOption>,
    selectedKey: String,
    loading: Boolean,
    error: String?,
    onSelect: (String) -> Unit,
    onRetry: () -> Unit,
    emptyHint: String? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp, start = 4.dp),
        )
        if (loading) {
            Text(
                "Загружаем модели…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        if (error != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    error,
                    style = MaterialTheme.typography.bodySmall,
                    color = AccentRed,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                )
                TextButton(onClick = onRetry) { Text("Повторить") }
            }
        } else if (!loading && options.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    emptyHint ?: "Список моделей пуст",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                )
                TextButton(onClick = onRetry) { Text("Загрузить") }
            }
        }
        options.forEach { option ->
            val selected = option.key == selectedKey
            val price = option.price
            Surface(
                onClick = { onSelect(option.key) },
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
                            option.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        )
                        Text(
                            option.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                        )
                        Text(
                            price,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (price != "цена не указана") MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                        )
                    }
                    if (selected) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Выбран", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
    }
}
