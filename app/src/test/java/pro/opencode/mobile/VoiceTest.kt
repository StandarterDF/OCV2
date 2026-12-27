package pro.opencode.mobile

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pro.opencode.mobile.data.DeepSeekTtsVoices
import pro.opencode.mobile.data.DEEPSEEK_ASR_MAX_BYTES
import pro.opencode.mobile.data.KIE_DEFAULT_ELEVEN_VOICE
import pro.opencode.mobile.data.KIE_DEFAULT_GEMINI_VOICE
import pro.opencode.mobile.data.ModelInfo
import pro.opencode.mobile.data.ModelRef
import pro.opencode.mobile.data.isSupportedKieTtsModel
import pro.opencode.mobile.data.kieSpeechInput
import pro.opencode.mobile.data.parseKieModels
import pro.opencode.mobile.data.parseKieTask
import pro.opencode.mobile.data.parseVoicePrices
import pro.opencode.mobile.data.voiceModelPriceLabel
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
import pro.opencode.mobile.data.parseVoiceModelKey
import pro.opencode.mobile.data.resamplePcm16Mono
import pro.opencode.mobile.data.voiceModelKey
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
        assertEquals(VoiceProviders.TINYASR, VoiceProviders.normalize(null))
        assertEquals(VoiceProviders.TINYASR, VoiceProviders.normalize("unknown"))
        assertEquals(VoiceProviders.DEEPSEEK, VoiceProviders.normalize("deepseek"))
        assertEquals("TINYASR", voiceProviderLabel(null))
        assertEquals("DEEPSEEK ASR", voiceProviderLabel("deepseek"))
        assertEquals("GOOGLE SPEECH", voiceProviderLabel("google"))
        assertEquals("OPENCODE", voiceProviderLabel("opencode"))
        assertEquals("KIE.AI", voiceProviderLabel("kie"))
        assertEquals("TinyASR (на устройстве)", voiceProviderTitle(null))
        assertEquals("DeepSeek ASR", voiceProviderTitle("deepseek"))
        assertNotNull(VoiceProviders.all.firstOrNull { it == VoiceProviders.GOOGLE })
        assertNotNull(VoiceProviders.all.firstOrNull { it == VoiceProviders.KIE })
        assertNotNull(VoiceProviders.all.firstOrNull { it == VoiceProviders.OPENCODE })
        assertEquals(VoiceProviders.TINYASR, VoiceProviders.all.first())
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
        assertEquals("KIE.AI", ttsProviderLabel("kie"))
        assertEquals(listOf("opencode", "kie", "deepseek", "system"), TtsProviders.all)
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
    fun voiceModelKeyRoundTrip() {
        val ref = ModelRef("whisper-large-v3-turbo", "opencode")
        assertEquals("opencode/whisper-large-v3-turbo", voiceModelKey(ref))
        assertEquals(ref, parseVoiceModelKey("opencode/whisper-large-v3-turbo"))
        assertEquals(ModelRef("meta/model", "commandcode"), parseVoiceModelKey("commandcode/meta/model"))
        assertEquals(null, parseVoiceModelKey(""))
        assertEquals(null, parseVoiceModelKey("no-provider"))
        assertEquals(null, parseVoiceModelKey("/model"))
        assertEquals(null, parseVoiceModelKey("provider/"))
    }

    @Test
    fun voicePricesParseFromConsoleMarkdownAndFallback() {
        val md = """
            | Model | Price | Notes |
            | --- | --- | --- |
            | Whisper Large v3 Turbo | $0.0002 / minute | $0.012 per hour. |
            | Sonic 3 | $65.00 / 1M characters | |
            | Gemini 3.8 Flash TTS | $0.50 / $9.00 per 1M tokens | Input text / audio output. Prices double on January 1, 2027. |
            | GPT Image 2.5 Sunburst | $1.00 / image | |
        """.trimIndent()
        val parsed = parseVoicePrices(md)
        assertEquals("$0.0002 / мин · $0.012 / ч", parsed["whisper large v3 turbo"])
        assertEquals("$65.00 за 1M символов", parsed["sonic 3"])
        assertEquals("$0.50 / $9.00 за 1M токенов · текст → аудио", parsed["gemini 3.8 flash tts"])
        assertEquals(null, parsed["gpt image 2.5 sunburst"])

        val sonic = ModelInfo.parse(JSONObject("""{"id":"sonic-3","providerID":"opencode","name":"Sonic 3","cost":[{"input":0,"output":0}]}"""))
        assertEquals("$65.00 за 1M символов", voiceModelPriceLabel(sonic))
        val unknown = ModelInfo.parse(JSONObject("""{"id":"x","providerID":"opencode","name":"Unknown","cost":[{"input":0,"output":0}]}"""))
        assertEquals("цена не указана", voiceModelPriceLabel(unknown))
    }

    @Test
    fun kieCatalogAndTaskParsers() {
        val raw = """
            {"code":200,"msg":"success","data":{"total":2,"models":[
              {"model":"elevenlabs/text-to-speech-v4-turbo","title":"Elevenlabs Eleven V4 Turbo","provider":"Elevenlabs","taskType":["Text to Speech"],"pricingDesc":"ElevenLabs Eleven v4 Turbo: 5.6 credits per 1,000 characters.\n\nHigh-tier top-ups."},
              {"model":"nvidia/nemotron-3-5-transcribe","title":"Nemotron 3.5 Transcribe","provider":"NVIDIA","taskType":["Speech to Text"],"pricingDesc":"0.3 credits per minute."}
            ]}}
        """.trimIndent()
        val models = parseKieModels(raw)
        assertEquals(2, models.size)
        assertEquals("Elevenlabs Eleven V4 Turbo", models[0].displayTitle)
        assertEquals("ElevenLabs Eleven v4 Turbo: 5.6 credits per 1,000 characters.", models[0].priceLabel)
        assertEquals("Speech to Text", models[1].taskTypes.single())
        assertTrue(isSupportedKieTtsModel("elevenlabs/text-to-speech-v4"))
        assertTrue(isSupportedKieTtsModel("google/gemini-3-8-flash-tts"))
        assertTrue(!isSupportedKieTtsModel("gemini-omni-audio"))

        val stt = parseKieTask(JSONObject("""{"state":"success","taskId":"t1","resultJson":"{\"resultObject\":{\"text\":\"Привет\"}}"}"""))
        assertEquals("Привет", stt.text)
        val tts = parseKieTask(JSONObject("""{"state":"success","response":{"resultUrls":["https://a/b.mp3"]}}"""))
        assertEquals(listOf("https://a/b.mp3"), tts.urls)
        val fail = parseKieTask(JSONObject("""{"state":"fail","failCode":"500","failMsg":"boom"}"""))
        assertEquals("boom", fail.failMsg)
    }

    @Test
    fun kieSpeechInputsFollowModelSchemas() {
        val eleven = kieSpeechInput("elevenlabs/text-to-speech-v4", " Привет ")
        assertEquals("Привет", eleven.getString("text"))
        assertEquals(KIE_DEFAULT_ELEVEN_VOICE, eleven.getString("voice"))

        val dialogue = kieSpeechInput("elevenlabs/text-to-dialogue-v3", "Привет")
        val line = dialogue.getJSONArray("dialogue").getJSONObject(0)
        assertEquals("Привет", line.getString("text"))
        assertEquals(KIE_DEFAULT_ELEVEN_VOICE, line.getString("voice"))

        val gemini = kieSpeechInput("google/gemini-3-8-flash-tts", "Привет")
        val speaker = gemini.getJSONArray("speakers").getJSONObject(0)
        assertEquals("Speaker 1", speaker.getString("speaker_id"))
        assertEquals(KIE_DEFAULT_GEMINI_VOICE, speaker.getString("voice_name"))
        val turn = gemini.getJSONArray("dialogue_turns").getJSONObject(0)
        assertEquals("Speaker 1", turn.getString("speaker_id"))
        assertEquals("Привет", turn.getString("text"))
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
