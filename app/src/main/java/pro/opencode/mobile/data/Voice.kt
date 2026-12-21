package pro.opencode.mobile.data

import org.json.JSONObject

/** Speech-to-text providers selectable in Settings → Чат → Распознавание речи. */
object VoiceProviders {
    const val OPENCODE = "opencode"
    const val DEEPSEEK = "deepseek"
    const val GOOGLE = "google"

    val all = listOf(OPENCODE, DEEPSEEK, GOOGLE)

    fun normalize(id: String?): String =
        if (id != null && id in all) id else OPENCODE
}

fun voiceProviderLabel(id: String?): String = when (VoiceProviders.normalize(id)) {
    VoiceProviders.DEEPSEEK -> "DEEPSEEK ASR"
    VoiceProviders.GOOGLE -> "GOOGLE SPEECH"
    else -> "OPENCODE"
}

fun voiceProviderTitle(id: String?): String = when (VoiceProviders.normalize(id)) {
    VoiceProviders.DEEPSEEK -> "DeepSeek ASR"
    VoiceProviders.GOOGLE -> "Google Speech"
    else -> "OpenCode (встроенный)"
}

fun voiceProviderSubtitle(id: String?): String = when (VoiceProviders.normalize(id)) {
    VoiceProviders.DEEPSEEK -> "api.deepseek.com · ключ DeepSeek API"
    VoiceProviders.GOOGLE -> "Speech-to-Text · ключ Google Cloud"
    else -> "Модель текущей сессии · без отдельного ключа"
}

/** Provider-specific recording limit: Google sync recognition accepts clips up to ~1 minute. */
fun voiceMaxRecordingMs(id: String?): Long = when (VoiceProviders.normalize(id)) {
    VoiceProviders.GOOGLE -> 58_000L
    else -> 120_000L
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
