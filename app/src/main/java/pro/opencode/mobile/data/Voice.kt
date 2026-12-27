package pro.opencode.mobile.data

import org.json.JSONObject

/** Speech-to-text providers selectable in Settings → Чат → Распознавание речи. */
object VoiceProviders {
    const val TINYASR = "tinyasr"
    const val OPENCODE = "opencode"
    const val KIE = "kie"
    const val DEEPSEEK = "deepseek"
    const val GOOGLE = "google"

    val all = listOf(TINYASR, OPENCODE, KIE, DEEPSEEK, GOOGLE)

    fun normalize(id: String?): String =
        if (id != null && id in all) id else TINYASR
}

fun voiceProviderLabel(id: String?): String = when (VoiceProviders.normalize(id)) {
    VoiceProviders.KIE -> "KIE.AI"
    VoiceProviders.DEEPSEEK -> "DEEPSEEK ASR"
    VoiceProviders.GOOGLE -> "GOOGLE SPEECH"
    VoiceProviders.OPENCODE -> "OPENCODE"
    else -> "TINYASR"
}

fun voiceProviderTitle(id: String?): String = when (VoiceProviders.normalize(id)) {
    VoiceProviders.KIE -> "Kie.ai"
    VoiceProviders.DEEPSEEK -> "DeepSeek ASR"
    VoiceProviders.GOOGLE -> "Google Speech"
    VoiceProviders.OPENCODE -> "OpenCode (встроенный)"
    else -> "TinyASR (на устройстве)"
}

fun voiceProviderSubtitle(id: String?): String = when (VoiceProviders.normalize(id)) {
    VoiceProviders.KIE -> "api.kie.ai · Nemotron Transcribe · ключ KIE"
    VoiceProviders.DEEPSEEK -> "api.deepseek.com · ключ DeepSeek API"
    VoiceProviders.GOOGLE -> "Speech-to-Text · ключ Google Cloud"
    VoiceProviders.OPENCODE -> "Модель текущей сессии · без отдельного ключа"
    else -> "Офлайн на телефоне · модель ~33 МБ на язык"
}

/** Server model types accepted by /api/model?types=… for voice settings. */
const val VOICE_MODEL_TYPE_TRANSCRIPTION = "transcription"
const val VOICE_MODEL_TYPE_SPEECH = "speech"

/** Stable settings key for a model: "<providerID>/<modelID>". */
fun voiceModelKey(ref: ModelRef): String = "${ref.providerID}/${ref.id}"

/** Parses "<providerID>/<modelID>"; model IDs may contain slashes, provider IDs do not. */
fun parseVoiceModelKey(key: String?): ModelRef? {
    val s = key?.trim().orEmpty()
    val slash = s.indexOf('/')
    if (slash <= 0 || slash >= s.length - 1) return null
    return ModelRef(s.substring(slash + 1), s.substring(0, slash))
}

/** Provider-specific recording limit: Google sync recognition accepts clips up to ~1 minute. */
fun voiceMaxRecordingMs(id: String?): Long = when (VoiceProviders.normalize(id)) {
    VoiceProviders.GOOGLE -> 58_000L
    else -> 120_000L
}

/** Text-to-speech providers selectable in Settings → Чат → Озвучка ответов. */
object TtsProviders {
    const val OPENCODE = "opencode"
    const val KIE = "kie"
    const val DEEPSEEK = "deepseek"
    /** Android's built-in TextToSpeech engine (Google TTS on most phones): natural Russian. */
    const val SYSTEM = "system"

    val all = listOf(OPENCODE, KIE, DEEPSEEK, SYSTEM)

    fun normalize(id: String?): String =
        if (id != null && id in all) id else OPENCODE
}

/** Voices supported by DeepSeek TTS (POST /v1/tools/tts). */
object DeepSeekTtsVoices {
    const val STELLA = "stella"
    const val TIDE = "tide"

    val all = listOf(STELLA, TIDE)

    fun normalize(id: String?): String =
        if (id != null && id in all) id else STELLA
}

fun ttsProviderLabel(id: String?): String = when (TtsProviders.normalize(id)) {
    TtsProviders.KIE -> "KIE.AI"
    TtsProviders.DEEPSEEK -> "DEEPSEEK TTS"
    TtsProviders.SYSTEM -> "СИСТЕМНЫЙ TTS"
    else -> "OPENCODE"
}

fun ttsProviderTitle(id: String?): String = when (TtsProviders.normalize(id)) {
    TtsProviders.KIE -> "Kie.ai"
    TtsProviders.DEEPSEEK -> "DeepSeek TTS"
    TtsProviders.SYSTEM -> "Системный (Android)"
    else -> "OpenCode (встроенный)"
}

fun ttsProviderSubtitle(id: String?): String = when (TtsProviders.normalize(id)) {
    TtsProviders.KIE -> "api.kie.ai · ElevenLabs / Gemini TTS · ключ KIE"
    TtsProviders.DEEPSEEK -> "api.deepseek.com · голоса Stella / Tide"
    TtsProviders.SYSTEM -> "Голос устройства · русский без акцента · без ключа"
    else -> "Модель текущей сессии · без отдельного ключа"
}

fun deepSeekTtsVoiceTitle(id: String?): String = when (DeepSeekTtsVoices.normalize(id)) {
    DeepSeekTtsVoices.TIDE -> "Tide"
    else -> "Stella"
}

fun deepSeekTtsVoiceSubtitle(id: String?): String = when (DeepSeekTtsVoices.normalize(id)) {
    DeepSeekTtsVoices.TIDE -> "Мужской голос"
    else -> "Женский голос · по умолчанию"
}

/** JSON body for DeepSeek TTS: text, voice_id and WAV output (Markdown is stripped by the API). */
fun deepSeekTtsRequest(text: String, voiceId: String?, filterMarkdown: Boolean = true): String =
    JSONObject()
        .put("text", text)
        .put("voice_id", DeepSeekTtsVoices.normalize(voiceId))
        .put("format", "wav")
        .put("filter_markdown", filterMarkdown)
        .toString()

/** DeepSeek TTS accepts at most 10 000 billed characters and a 64 KiB request body. */
fun deepSeekTtsTextLimit(text: String): String = text.take(8000)

/**
 * Checks that [bytes] are a complete RIFF/WAVE file: the response is streamed and can be cut off
 * mid-way on synthesis errors, which MediaPlayer reports as an unhelpful "Prepare failed".
 */
fun isCompleteWav(bytes: ByteArray): Boolean {
    if (bytes.size < 44) return false
    if (String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF") return false
    if (String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE") return false
    fun u32(off: Int): Long =
        (bytes[off].toLong() and 0xFF) or
            ((bytes[off + 1].toLong() and 0xFF) shl 8) or
            ((bytes[off + 2].toLong() and 0xFF) shl 16) or
            ((bytes[off + 3].toLong() and 0xFF) shl 24)
    var pos = 12
    while (pos + 8 <= bytes.size) {
        val id = String(bytes, pos, 4, Charsets.US_ASCII)
        val size = u32(pos + 4)
        val body = pos + 8
        if (id == "data") {
            if (size == 0L || size == 0xFFFFFFFFL) return body < bytes.size
            return body.toLong() + size <= bytes.size.toLong()
        }
        val step = size and 0xFFFFFFFFL
        if (step > bytes.size.toLong()) return false
        pos = body + step.toInt() + (if ((step and 1L) == 1L) 1 else 0)
    }
    return false
}

/** DeepSeek ASR accepts a single audio file up to 8 MiB. */
const val DEEPSEEK_ASR_MAX_BYTES = 8 * 1024 * 1024
const val VOICE_WAV_SAMPLE_RATE = 16_000

/** Result of decoding a recording to mono 16-bit PCM WAV. */
data class WavAudio(val bytes: ByteArray, val sampleRate: Int)

/**
 * Canonical RIFF/WAVE header + PCM payload (16-bit, little-endian).
 * [channels] is normally 1; [bitsPerSample] is fixed at 16 like the ASR services expect.
 */
fun pcm16ToWav(pcm: ByteArray, sampleRate: Int, channels: Int = 1): ByteArray {
    val ch = channels.coerceAtLeast(1)
    val rate = sampleRate.coerceAtLeast(1)
    val blockAlign = ch * 2
    val byteRate = rate * blockAlign
    val out = ByteArray(44 + pcm.size)
    fun putAscii(offset: Int, s: String) {
        for (i in s.indices) out[offset + i] = s[i].code.toByte()
    }
    fun putIntLe(offset: Int, v: Int) {
        out[offset] = (v and 0xFF).toByte()
        out[offset + 1] = ((v ushr 8) and 0xFF).toByte()
        out[offset + 2] = ((v ushr 16) and 0xFF).toByte()
        out[offset + 3] = ((v ushr 24) and 0xFF).toByte()
    }
    fun putShortLe(offset: Int, v: Int) {
        out[offset] = (v and 0xFF).toByte()
        out[offset + 1] = ((v ushr 8) and 0xFF).toByte()
    }
    putAscii(0, "RIFF")
    putIntLe(4, 36 + pcm.size)
    putAscii(8, "WAVE")
    putAscii(12, "fmt ")
    putIntLe(16, 16)
    putShortLe(20, 1) // PCM
    putShortLe(22, ch)
    putIntLe(24, rate)
    putIntLe(28, byteRate)
    putShortLe(32, blockAlign)
    putShortLe(34, 16) // bits per sample
    putAscii(36, "data")
    putIntLe(40, pcm.size)
    System.arraycopy(pcm, 0, out, 44, pcm.size)
    return out
}

/**
 * Linear-interpolation resampler for mono 16-bit little-endian PCM.
 * ASR services work best at 16 kHz, and it keeps a 120 s recording well under 8 MiB.
 */
fun resamplePcm16Mono(pcm: ByteArray, fromRate: Int, toRate: Int): ByteArray {
    if (fromRate <= 0 || toRate <= 0 || pcm.size < 2) return ByteArray(0)
    val frames = pcm.size / 2
    if (fromRate == toRate || frames == 0) return pcm.copyOf(frames * 2)
    val outFrames = ((frames.toLong() * toRate) / fromRate).toInt().coerceAtLeast(1)
    val out = ByteArray(outFrames * 2)
    val ratio = fromRate.toDouble() / toRate.toDouble()
    for (i in 0 until outFrames) {
        val pos = i * ratio
        val i0 = pos.toInt().coerceIn(0, frames - 1)
        val i1 = (i0 + 1).coerceAtMost(frames - 1)
        val frac = pos - i0
        val s0 = ((pcm[i0 * 2].toInt() and 0xFF) or (pcm[i0 * 2 + 1].toInt() shl 8)).toShort().toInt()
        val s1 = ((pcm[i1 * 2].toInt() and 0xFF) or (pcm[i1 * 2 + 1].toInt() shl 8)).toShort().toInt()
        val v = (s0 + (s1 - s0) * frac).toInt().coerceIn(-32768, 32767)
        out[i * 2] = (v and 0xFF).toByte()
        out[i * 2 + 1] = ((v ushr 8) and 0xFF).toByte()
    }
    return out
}

/**
 * RMS level of a mono 16-bit PCM chunk (0..1), mapped from the useful speech dBFS range
 * (-55..-12 dB) with a smoothstep curve. Works on live AudioRecord chunks, so the
 * waveform reflects real microphone loudness instead of MediaRecorder's flaky maxAmplitude.
 */
fun pcm16RmsLevel(pcm: ByteArray, length: Int = pcm.size): Float {
    val frames = (length.coerceAtMost(pcm.size)) / 2
    if (frames <= 0) return 0f
    var sum = 0.0
    for (i in 0 until frames) {
        val s = ((pcm[i * 2].toInt() and 0xFF) or (pcm[i * 2 + 1].toInt() shl 8)).toShort().toInt()
        sum += s.toDouble() * s.toDouble()
    }
    val rms = kotlin.math.sqrt(sum / frames) / 32768.0
    return rmsToLevel(rms)
}

/** Maps linear RMS (0..1 of full scale) to a 0..1 visual level. */
fun rmsToLevel(rms: Double): Float {
    if (rms <= 0.0) return 0f
    val db = 20.0 * kotlin.math.log10(rms.coerceAtLeast(1e-5))
    val norm = ((db + 55.0) / 43.0).coerceIn(0.0, 1.0)
    return (norm * norm * (3.0 - 2.0 * norm)).toFloat()
}

/**
 * Parses a RIFF/WAVE PCM16 file and returns a 16 kHz mono WAV (resampling/downmixing when
 * needed). Returns null if the bytes are not a PCM16 WAV.
 */
fun decodeWavTo16k(bytes: ByteArray): WavAudio? {
    if (bytes.size < 44) return null
    if (String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF") return null
    if (String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE") return null
    var pos = 12
    var channels = 1
    var sampleRate = VOICE_WAV_SAMPLE_RATE
    var bits = 16
    var dataOffset = -1
    var dataSize = 0
    while (pos + 8 <= bytes.size) {
        val id = String(bytes, pos, 4, Charsets.US_ASCII)
        val size = (bytes[pos + 4].toInt() and 0xFF).toLong() or
            ((bytes[pos + 5].toInt() and 0xFF).toLong() shl 8) or
            ((bytes[pos + 6].toInt() and 0xFF).toLong() shl 16) or
            ((bytes[pos + 7].toInt() and 0xFF).toLong() shl 24)
        val body = pos + 8
        if (id == "fmt " && body + 16 <= bytes.size) {
            val format = (bytes[body].toInt() and 0xFF) or ((bytes[body + 1].toInt() and 0xFF) shl 8)
            if (format != 1) return null
            channels = ((bytes[body + 2].toInt() and 0xFF) or ((bytes[body + 3].toInt() and 0xFF) shl 8)).coerceAtLeast(1)
            sampleRate = ((bytes[body + 4].toInt() and 0xFF) or
                ((bytes[body + 5].toInt() and 0xFF) shl 8) or
                ((bytes[body + 6].toInt() and 0xFF) shl 16) or
                ((bytes[body + 7].toInt() and 0xFF) shl 24)).coerceAtLeast(1)
            bits = ((bytes[body + 14].toInt() and 0xFF) or ((bytes[body + 15].toInt() and 0xFF) shl 8))
        } else if (id == "data") {
            dataOffset = body
            val remaining = bytes.size - body
            // Streamed WAV (e.g. DeepSeek TTS) uses 0xFFFFFFFF as an unknown data size;
            // treat it as "the rest of the response body".
            dataSize = if (size == 0xFFFFFFFFL || size > remaining.toLong()) remaining else size.toInt()
            break
        }
        if (size > (bytes.size - body).toLong()) break
        pos = body + size.toInt() + (size and 1L).toInt()
    }
    if (dataOffset < 0 || dataSize <= 0 || bits != 16) return null
    var pcm = bytes.copyOfRange(dataOffset, dataOffset + dataSize)
    if (channels > 1) {
        val frames = pcm.size / (2 * channels)
        val mono = ByteArray(frames * 2)
        for (f in 0 until frames) {
            var sum = 0
            for (c in 0 until channels) {
                val idx = (f * channels + c) * 2
                sum += ((pcm[idx].toInt() and 0xFF) or (pcm[idx + 1].toInt() shl 8)).toShort().toInt()
            }
            val v = (sum / channels).coerceIn(-32768, 32767)
            mono[f * 2] = (v and 0xFF).toByte()
            mono[f * 2 + 1] = ((v ushr 8) and 0xFF).toByte()
        }
        pcm = mono
    }
    if (sampleRate == VOICE_WAV_SAMPLE_RATE) return WavAudio(pcm16ToWav(pcm, VOICE_WAV_SAMPLE_RATE), VOICE_WAV_SAMPLE_RATE)
    val mono16k = resamplePcm16Mono(pcm, sampleRate, VOICE_WAV_SAMPLE_RATE)
    if (mono16k.isEmpty()) return null
    return WavAudio(pcm16ToWav(mono16k, VOICE_WAV_SAMPLE_RATE), VOICE_WAV_SAMPLE_RATE)
}

/** DeepSeek ASR response: {"request_id":"…","text":"…","duration_ms":3200}. */
fun parseDeepSeekAsr(raw: String): String {
    if (raw.isBlank()) return ""
    return runCatching { JSONObject(raw).optString("text") }.getOrDefault("")
}

/** Google Cloud Speech-to-Text response: {"results":[{"alternatives":[{"transcript":"…"}]}]}. */
fun parseGoogleSpeech(raw: String): String {
    if (raw.isBlank()) return ""
    return runCatching {
        val results = JSONObject(raw).optJSONArray("results") ?: return ""
        val parts = ArrayList<String>()
        for (i in 0 until results.length()) {
            val alt = results.optJSONObject(i)?.optJSONArray("alternatives")?.optJSONObject(0) ?: continue
            val t = alt.optString("transcript").trim()
            if (t.isNotEmpty()) parts.add(t)
        }
        parts.joinToString(" ")
    }.getOrDefault("")
}

/** Request body for Google Cloud Speech-to-Text `speech:recognize` with inline LINEAR16 WAV. */
fun googleSpeechRequest(contentBase64: String, language: String, sampleRate: Int): String {
    val config = JSONObject()
        .put("encoding", "LINEAR16")
        .put("sampleRateHertz", sampleRate.coerceAtLeast(1))
        .put("languageCode", language.ifBlank { "ru-RU" })
        .put("enableAutomaticPunctuation", true)
    return JSONObject()
        .put("config", config)
        .put("audio", JSONObject().put("content", contentBase64))
        .toString()
}
