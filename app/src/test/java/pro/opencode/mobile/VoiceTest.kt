package pro.opencode.mobile

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pro.opencode.mobile.data.DEEPSEEK_ASR_MAX_BYTES
import pro.opencode.mobile.data.VoiceProviders
import pro.opencode.mobile.data.googleSpeechRequest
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
}
