package pro.opencode.mobile.data

/**
 * Prices for transcription and speech models.
 *
 * `/api/model` reports only token prices, so per-minute transcription and per-character
 * speech models arrive with zero cost. Those prices live in the public OpenCode Console
 * model reference (`https://opencode.ai/docs/console/models.md`); this file parses that
 * markdown and keeps a fallback snapshot in case the page is unreachable or changes shape.
 */

private val voiceSpacesRegex = Regex("\\s+")
private val minuteSuffixRegex = Regex("\\s*/\\s*minute", RegexOption.IGNORE_CASE)
private val perHourRegex = Regex("\\$[0-9.]+\\s+per hour", RegexOption.IGNORE_CASE)
private val perHourSuffixRegex = Regex("\\s+per hour", RegexOption.IGNORE_CASE)
private val perMillionCharsRegex = Regex("\\s*/\\s*1M characters", RegexOption.IGNORE_CASE)
private val perMillionTokensRegex = Regex("\\s*per\\s+1M\\s+tokens", RegexOption.IGNORE_CASE)

private fun normalizeVoiceModelName(name: String): String =
    name.replace("**", "").trim().lowercase().replace(voiceSpacesRegex, " ")

private fun toRussianPrice(price: String, note: String): String? {
    val p = price.trim()
    val n = note.trim().trimEnd('.')
    return when {
        p.contains("/ minute", ignoreCase = true) -> {
            val perMin = p.replace(minuteSuffixRegex, " / мин")
            val perHour = perHourRegex
                .find(n)?.value
                ?.replace(perHourSuffixRegex, " / ч")
            if (perHour != null) "$perMin · $perHour" else perMin
        }
        p.contains("/ 1M characters", ignoreCase = true) ->
            p.replace(perMillionCharsRegex, " за 1M символов")
        p.contains("per 1M tokens", ignoreCase = true) -> {
            val tokens = p.replace(perMillionTokensRegex, " за 1M токенов")
            when {
                n.contains("Audio and text input", ignoreCase = true) -> "$tokens · аудио/текст → текст"
                n.contains("Input text / audio output", ignoreCase = true) -> "$tokens · текст → аудио"
                else -> tokens
            }
        }
        else -> null
    }
}

/** Parses model-name → price labels from the Console markdown price tables. */
fun parseVoicePrices(markdown: String): Map<String, String> {
    val out = LinkedHashMap<String, String>()
    for (line in markdown.lineSequence()) {
        val t = line.trim()
        if (!t.startsWith("|") || !t.endsWith("|")) continue
        val cells = t.trim('|').split('|').map { it.trim() }
        if (cells.size < 2) continue
        val name = cells[0].replace("**", "").trim()
        if (name.isBlank() || name.equals("Model", ignoreCase = true)) continue
        if (name.all { it == '-' || it == ':' || it.isWhitespace() }) continue
        val label = toRussianPrice(cells[1], cells.getOrNull(2).orEmpty()) ?: continue
        out[normalizeVoiceModelName(name)] = label
    }
    return out
}

/** Snapshot of OpenCode Console prices for voice models, keyed by model ID. */
val FALLBACK_VOICE_PRICES: Map<String, String> = mapOf(
    "gemini-transcribe-1" to "$1.25 / $7.50 за 1M токенов · аудио/текст → текст",
    "voxtral-mini-transcribe-3" to "$0.0035 / мин · $0.21 / ч",
    "voxtral-small-transcribe-3" to "$0.004 / мин · $0.24 / ч",
    "whisper-large-v3" to "$0.00045 / мин · $0.027 / ч",
    "whisper-large-v3-turbo" to "$0.0002 / мин · $0.012 / ч",
    "gpt-transcribe" to "$0.0045 / мин · $0.27 / ч",
    "grok-voice-transcribe-2.0" to "$0.0016667 / мин · $0.10 / ч",
    "grok-voice-tts-1.0" to "$15.00 за 1M символов",
    "sonic-3" to "$65.00 за 1M символов",
    "kokoro-82m" to "$0.99 за 1M символов",
    "voxtral-tts-3" to "$13.00 за 1M символов",
    "gemini-3.8-flash-tts" to "$0.50 / $9.00 за 1M токенов · текст → аудио",
    "gemini-3.8-flash-lite-tts" to "$0.50 / $6.00 за 1M токенов · текст → аудио",
)

/** Price label for a voice model: server token price, live docs price, then fallback snapshot. */
fun voiceModelPriceLabel(model: ModelInfo, docPrices: Map<String, String> = emptyMap()): String {
    if (model.costIn > 0.0 || model.costOut > 0.0) return formatModelPrice(model)
    docPrices[normalizeVoiceModelName(model.name)]?.let { return it }
    FALLBACK_VOICE_PRICES[model.modelID]?.let { return it }
    return "цена не указана"
}
