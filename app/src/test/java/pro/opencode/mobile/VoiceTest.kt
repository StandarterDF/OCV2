package pro.opencode.mobile

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pro.opencode.mobile.data.DeepSeekTtsVoices
import pro.opencode.mobile.data.DEEPSEEK_ASR_MAX_BYTES
import pro.opencode.mobile.data.TtsProviders
import pro.opencode.mobile.data.VoiceProviders
import pro.opencode.mobile.data.deepSeekTtsRequest
import pro.opencode.mobile.data.deepSeekTtsTextLimit
import pro.opencode.mobile.data.deepSeekTtsVoiceTitle
import pro.opencode.mobile.data.googleSpeechRequest
import pro.opencode.mobile.data.ttsProviderLabel
import pro.opencode.mobile.data.parseDeepSeekAsr
import pro.opencode.mobile.data.parseGoogleSpeech
import pro.opencode.mobile.data.pcm16ToWav
import pro.opencode.mobile.data.resamplePcm16Mono
import pro.opencode.mobile.data.voiceMaxRecordingMs
import pro.opencode.mobile.data.voiceProviderLabel
import pro.opencode.mobile.data.voiceProviderTitle
import java.nio.ByteBuffer
import java.nio.ByteOrder

class VoiceTest {
    @Test
    fun wavContainerHeader() {
        val pcm = byteArrayOf(0x01, 0x00, 0x02, 0x00, 0x03, 0x00, 0x04, 0x00)
        val wav = pcm16ToWav(pcm, 16_000)
        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
        val buf = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(36 + pcm.size, buf.getInt(4))
        assertEquals(1, buf.getShort(20).toInt()) // PCM
        assertEquals(1, buf.getShort(22).toInt()) // mono
        assertEquals(16_000, buf.getInt(24))
        assertEquals(32_000, buf.getInt(28)) // byte rate
        assertEquals(2, buf.getShort(32).toInt()) // block align
        assertEquals(16, buf.getShort(34).toInt())
        assertEquals(pcm.size, buf.getInt(40))
        assertEquals(1, wav[44].toInt())
        assertEquals(4, wav[50].toInt())
    }

    @Test
    fun resampleKeepsMono16LengthAndRateBudget() {
        // 1 second of 32 kHz silence -> 16 kHz -> 1 second
        val src = ByteArray(32_000 * 2)
        val out = resamplePcm16Mono(src, 32_000, 16_000)
        assertEquals(16_000 * 2, out.size)
        assertEquals(out.size, resamplePcm16Mono(out, 16_000, 16_000).size)

        // A 120 s 44.1 kHz mono recording fits DeepSeek's 8 MiB limit after 16 kHz conversion.
        val wav120s = pcm16ToWav(ByteArray(16_000 * 2 * 120), 16_000)
        assertTrue(wav120s.size < DEEPSEEK_ASR_MAX_BYTES)
    }

    @Test
    fun rmsLevelAndWavDecode() {
        // Silence maps to 0, a loud 1 kHz-ish square wave maps near the top.
        assertEquals(0f, pro.opencode.mobile.data.pcm16RmsLevel(ByteArray(640), 640))
        val loud = ByteArray(640) { i -> if (i % 2 == 0) 0x00.toByte() else 0x60.toByte() } // ±24576
        val lv = pro.opencode.mobile.data.pcm16RmsLevel(loud, loud.size)
        assertTrue(lv > 0.8f)
        // WAV produced by VoiceCapture decodes without a MediaCodec round-trip.
        val pcm = ByteArray(32_000) { i -> if (i % 2 == 0) 0x00.toByte() else 0x10.toByte() }
        val wav = pcm16ToWav(pcm, 16_000)
        val decoded = pro.opencode.mobile.data.decodeWavTo16k(wav)
        assertNotNull(decoded)
        assertEquals(16_000, decoded!!.sampleRate)
        assertEquals(wav.size, decoded.bytes.size)
        // Streamed WAV with unknown RIFF/data sizes (0xFFFFFFFF), like DeepSeek TTS.
        val streamed = wav.copyOf()
        for (i in 4..7) streamed[i] = 0xFF.toByte()
        for (i in 40..43) streamed[i] = 0xFF.toByte()
        val decodedStreamed = pro.opencode.mobile.data.decodeWavTo16k(streamed)
        assertNotNull(decodedStreamed)
        assertEquals(16_000, decodedStreamed!!.sampleRate)
        assertEquals(pcm.size, decodedStreamed.bytes.size - 44)
        // Non-RIFF data is rejected.
        assertEquals(null, pro.opencode.mobile.data.decodeWavTo16k(ByteArray(64)))
    }

    @Test
    fun providerParsers() {
        assertEquals("Привет, мир", parseDeepSeekAsr("""{"request_id":"r1","text":"Привет, мир","duration_ms":1200}"""))
        assertEquals("", parseDeepSeekAsr("not json"))
        assertEquals("", parseDeepSeekAsr(""))

        assertEquals(
            "Привет мир",
            parseGoogleSpeech("""{"results":[{"alternatives":[{"transcript":"Привет"},{"transcript":"другое"}]},{"alternatives":[{"transcript":"мир"}]}]}"""),
        )
        assertEquals("", parseGoogleSpeech("""{"results":[]}"""))
        assertEquals("", parseGoogleSpeech("broken"))

        val req = JSONObject(googleSpeechRequest("QUJD", "ru-RU", 16_000))
        assertEquals("LINEAR16", req.getJSONObject("config").getString("encoding"))
        assertEquals(16_000, req.getJSONObject("config").getInt("sampleRateHertz"))
        assertEquals("ru-RU", req.getJSONObject("config").getString("languageCode"))
        assertEquals("QUJD", req.getJSONObject("audio").getString("content"))
    }

    @Test
    fun providerCatalog() {
        assertEquals(VoiceProviders.OPENCODE, VoiceProviders.normalize(null))
        assertEquals(VoiceProviders.OPENCODE, VoiceProviders.normalize("unknown"))
        assertEquals(VoiceProviders.DEEPSEEK, VoiceProviders.normalize("deepseek"))
        assertEquals("DEEPSEEK ASR", voiceProviderLabel("deepseek"))
        assertEquals("GOOGLE SPEECH", voiceProviderLabel("google"))
        assertEquals("OPENCODE", voiceProviderLabel("opencode"))
        assertEquals("DeepSeek ASR", voiceProviderTitle("deepseek"))
        assertNotNull(VoiceProviders.all.firstOrNull { it == VoiceProviders.GOOGLE })
        assertEquals(120_000L, voiceMaxRecordingMs("deepseek"))
        assertEquals(58_000L, voiceMaxRecordingMs("google"))
    }

    @Test
    fun ttsProviderCatalogAndRequest() {
        assertEquals(TtsProviders.OPENCODE, TtsProviders.normalize(null))
        assertEquals(TtsProviders.OPENCODE, TtsProviders.normalize("unknown"))
        assertEquals(TtsProviders.DEEPSEEK, TtsProviders.normalize("deepseek"))
        assertEquals("DEEPSEEK TTS", ttsProviderLabel("deepseek"))
        assertEquals("OPENCODE", ttsProviderLabel("opencode"))
        assertEquals(listOf("opencode", "deepseek", "system"), TtsProviders.all)
        assertEquals("СИСТЕМНЫЙ TTS", ttsProviderLabel("system"))

        assertEquals(DeepSeekTtsVoices.STELLA, DeepSeekTtsVoices.normalize(null))
        assertEquals(DeepSeekTtsVoices.TIDE, DeepSeekTtsVoices.normalize("tide"))
        assertEquals(DeepSeekTtsVoices.STELLA, DeepSeekTtsVoices.normalize("other"))
        assertEquals("Stella", deepSeekTtsVoiceTitle("stella"))
        assertEquals("Tide", deepSeekTtsVoiceTitle("tide"))

        val req = JSONObject(deepSeekTtsRequest("Привет, мир", "tide"))
        assertEquals("Привет, мир", req.getString("text"))
        assertEquals("tide", req.getString("voice_id"))
        assertEquals("wav", req.getString("format"))
        assertEquals(true, req.getBoolean("filter_markdown"))
        val defaults = JSONObject(deepSeekTtsRequest("Текст", null))
        assertEquals("stella", defaults.getString("voice_id"))

        val long = "я".repeat(10_000)
        assertEquals(8000, deepSeekTtsTextLimit(long).length)
    }

    @Test
    fun detectsTruncatedWav() {
        val wav = pcm16ToWav(ByteArray(640) { 1 }, 24_000)
        assertTrue(pro.opencode.mobile.data.isCompleteWav(wav))
        assertEquals(false, pro.opencode.mobile.data.isCompleteWav(wav.copyOf(wav.size - 100)))
        assertEquals(false, pro.opencode.mobile.data.isCompleteWav(ByteArray(0)))
        assertEquals(false, pro.opencode.mobile.data.isCompleteWav("{\"error\":\"busy\"}".toByteArray()))
    }
}
