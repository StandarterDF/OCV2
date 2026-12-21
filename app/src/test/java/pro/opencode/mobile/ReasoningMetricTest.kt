package pro.opencode.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pro.opencode.mobile.data.ReasoningTokenInfo
import pro.opencode.mobile.data.estimateTokenCount
import pro.opencode.mobile.data.reasoningPartTokens

class ReasoningMetricTest {
    @Test
    fun estimateTokensGrowsWithText() {
        assertEquals(0L, estimateTokenCount("   "))
        val short = estimateTokenCount("Привет, мир")
        val long = estimateTokenCount("Привет, мир! ".repeat(20))
        assertTrue(short in 1..12)
        assertTrue(long > short)
        // Cyrillic is denser in tokens than Latin for the same character count.
        assertTrue(estimateTokenCount("привет".repeat(20)) > estimateTokenCount("hello".repeat(20)))
    }

    @Test
    fun estimateTokensDoesNotOvercountPunctuationAndDigits() {
        // Markdown/punctuation-heavy Russian: 20 chars of punctuation merged with words
        // must not cost 20 full tokens.
        val heavy = "**Важно:** `SettingsScreen.kt` — добавить секцию «Плагины» (около 850 строк)."
        val est = estimateTokenCount(heavy)
        assertTrue("estimate=$est", est in 22L..36L)
        // Digits are split by modern BPE tokenizers, so a long number is not one token.
        assertTrue(estimateTokenCount("1234567890") >= 8L)
        // Newlines add tokens, plain spaces do not inflate the estimate.
        assertTrue(estimateTokenCount("один\nдва\nтри") > estimateTokenCount("один два три"))
    }

    @Test
    fun splitsServerReasoningTokensBetweenBlocks() {
        val first = reasoningPartTokens("abcd", 8, 100)
        val second = reasoningPartTokens("efgh", 8, 100)
        assertFalse(first.estimated)
        assertEquals(50L, first.tokens)
        assertEquals(50L, second.tokens)
        assertEquals(100L, first.tokens + second.tokens)

        // A single reasoning block gets the exact server token count.
        val single = reasoningPartTokens("hello world", 11, 42)
        assertEquals(ReasoningTokenInfo(42L, estimated = false), single)

        // Streaming/unreported usage falls back to an estimate flagged as such.
        val estimate = reasoningPartTokens("думаю", 5, null)
        assertTrue(estimate.estimated)
        assertEquals(estimateTokenCount("думаю"), estimate.tokens)

        // Blank blocks stay zero.
        assertEquals(ReasoningTokenInfo(0L, estimated = false), reasoningPartTokens("   ", 10, 20))
    }
}
