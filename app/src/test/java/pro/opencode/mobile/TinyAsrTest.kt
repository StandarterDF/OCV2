package pro.opencode.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pro.opencode.mobile.data.TinyAsrCatalog
import pro.opencode.mobile.data.VoiceProviders
import pro.opencode.mobile.data.pcm16ToWav
import pro.opencode.mobile.data.voiceProviderLabel
import pro.opencode.mobile.data.voiceProviderTitle
import pro.opencode.mobile.data.wavPcm16ToFloat

class TinyAsrTest {
    @Test
    fun tinyAsrIsDefaultVoiceProvider() {
        assertEquals(VoiceProviders.TINYASR, VoiceProviders.normalize(null))
        assertEquals(VoiceProviders.TINYASR, VoiceProviders.normalize("unknown-provider"))
        assertEquals(VoiceProviders.TINYASR, VoiceProviders.all.first())
        assertEquals("TINYASR", voiceProviderLabel(null))
        assertTrue(voiceProviderTitle(null).contains("TinyASR"))
    }

    @Test
    fun tinyAsrCatalogIsConsistent() {
        assertEquals("ru", TinyAsrCatalog.DEFAULT_LANGUAGE)
        assertEquals("ru", TinyAsrCatalog.normalizeLanguage(null))
        assertEquals("ru", TinyAsrCatalog.normalizeLanguage("xx"))
        assertEquals("en", TinyAsrCatalog.normalizeLanguage("EN"))
        for (lang in TinyAsrCatalog.languages) {
            assertTrue("no model for ${lang.code}", TinyAsrCatalog.models.containsKey(lang.modelId))
            assertTrue("bad size for ${lang.modelId}", (TinyAsrCatalog.models[lang.modelId] ?: 0L) > 10_000_000L)
        }
        assertEquals(TinyAsrCatalog.languages.size, TinyAsrCatalog.languages.map { it.code }.distinct().size)
        assertEquals("en-ru-uk", TinyAsrCatalog.language("ru").modelId)
    }

    @Test
    fun wavPcm16ConvertsToFloatRange() {
        val pcm = ByteArray(8)
        fun putShort(off: Int, v: Int) {
            pcm[off] = (v and 0xFF).toByte()
            pcm[off + 1] = ((v ushr 8) and 0xFF).toByte()
        }
        putShort(0, -32768)
        putShort(2, 0)
        putShort(4, 32767)
        putShort(6, 16384)
        val wav = pcm16ToWav(pcm, 16_000)
        val floats = wavPcm16ToFloat(wav)
        assertEquals(4, floats.size)
        assertEquals(-1f, floats[0], 0.0001f)
        assertEquals(0f, floats[1], 0.0001f)
        assertEquals(32767f / 32768f, floats[2], 0.0001f)
        assertEquals(0.5f, floats[3], 0.0001f)
    }

    @Test
    fun wavPcm16RejectsNonWav() {
        assertEquals(0, wavPcm16ToFloat(ByteArray(10)).size)
        assertEquals(0, wavPcm16ToFloat(ByteArray(100)).size)
    }
}
