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
