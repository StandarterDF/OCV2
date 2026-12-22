package pro.opencode.mobile.data

import java.util.Locale

/** Full prompt size for a step: uncached input plus prompt-cache read/write tokens. */
fun totalPromptTokens(tokens: TokenUsage?): Long {
    if (tokens == null) return 0L
    return tokens.input + tokens.cacheRead + tokens.cacheWrite
}

/**
 * Speed metrics for a single assistant step (one model request).
 *
 * - totalMs — how long the request took from start to completion (live while streaming);
 * - ttftMs  — time to first token (start → first streamed token);
 * - generationMs — first token → completion (decode phase);
 * - tps — generated tokens (output + reasoning) per second of the decode phase;
 * - pp  — prompt processing rate: uncached prompt tokens (input) per second of TTFT.
 *   TTFT also includes network/queue time, so PP here is an estimate (shown as PP).
 */
data class StepMetrics(
    val totalMs: Long?,
    val ttftMs: Long?,
    val generationMs: Long?,
    val generatedTokens: Long,
    val promptTokens: Long,
    val tps: Double?,
    val pp: Double?,
) {
    val hasSpeeds: Boolean get() = tps != null || pp != null || ttftMs != null
}

fun stepMetrics(msg: UiMessage, now: Long = System.currentTimeMillis()): StepMetrics? {
    if (msg.type != "assistant") return null
    val tokens = msg.tokens
    val created = msg.created.takeIf { it > 0 }
    val completed = msg.completedAt
    val first = msg.firstTokenAt
    val totalMs = when {
        created != null && completed != null -> (completed - created).coerceAtLeast(0)
        created != null && msg.streaming -> (now - created).coerceAtLeast(0)
        else -> msg.durationMs
    }
    val ttftMs = if (created != null && first != null) (first - created).coerceAtLeast(0) else null
    val generationMs = when {
        first != null && completed != null -> (completed - first).coerceAtLeast(0)
        created != null && completed != null -> (completed - created).coerceAtLeast(0)
        else -> null
    }
    val generated = (tokens?.output ?: 0L) + (tokens?.reasoning ?: 0L)
    val prompt = tokens?.input ?: 0L
    val done = !msg.streaming && tokens != null
    val tps = if (done && generationMs != null && generationMs > 0 && generated > 0) {
        generated * 1000.0 / generationMs
    } else null
    val pp = if (done && ttftMs != null && ttftMs > 0 && prompt > 0) {
        prompt * 1000.0 / ttftMs
    } else null
    if (totalMs == null && tokens == null && ttftMs == null) return null
    return StepMetrics(
        totalMs = totalMs,
        ttftMs = ttftMs,
        generationMs = generationMs,
        generatedTokens = generated,
        promptTokens = prompt,
        tps = tps,
        pp = pp,
    )
}

/** Weighted average speeds over all completed steps of a session. */
data class SessionSpeedStats(
    val steps: Int,
    val totalMs: Long,
    val tps: Double?,
    val pp: Double?,
    val avgTtftMs: Long?,
    val generatedTokens: Long,
    val promptTokens: Long,
) {
    val hasData: Boolean get() = steps > 0
}

fun aggregateSpeeds(messages: List<UiMessage>, now: Long = System.currentTimeMillis()): SessionSpeedStats {
    var steps = 0
    var totalMs = 0L
    var genTokens = 0L
    var genMs = 0L
    var promptTokens = 0L
    var ttftMsSum = 0L
    var ttftCount = 0
    var ttftTotalMs = 0L
    for (m in messages) {
        if (m.type != "assistant") continue
        val metrics = stepMetrics(m, now) ?: continue
        if (m.tokens == null) continue
        steps++
        totalMs += metrics.totalMs ?: 0L
        if (metrics.tps != null && metrics.generationMs != null && metrics.generationMs > 0) {
            genTokens += metrics.generatedTokens
            genMs += metrics.generationMs
        }
        if (metrics.ttftMs != null) {
            ttftCount++
            ttftMsSum += metrics.ttftMs
            ttftTotalMs += metrics.ttftMs
            if (metrics.pp != null) promptTokens += metrics.promptTokens
        }
    }
    val tps = if (genMs > 0 && genTokens > 0) genTokens * 1000.0 / genMs else null
    val pp = if (ttftTotalMs > 0 && promptTokens > 0) promptTokens * 1000.0 / ttftTotalMs else null
    return SessionSpeedStats(
        steps = steps,
        totalMs = totalMs,
        tps = tps,
        pp = pp,
        avgTtftMs = if (ttftCount > 0) ttftMsSum / ttftCount else null,
        generatedTokens = genTokens,
        promptTokens = promptTokens,
    )
}

/** 62.4 / 133 / 1.2k tokens per second. */
fun formatRate(value: Double): String = when {
    value >= 10_000 -> String.format(Locale.US, "%.0fk", value / 1000.0)
    value >= 1000 -> String.format(Locale.US, "%.1fk", value / 1000.0)
    value >= 100 -> String.format(Locale.US, "%.0f", value)
    else -> String.format(Locale.US, "%.1f", value)
}

/** Token count for a reasoning block, plus whether it is an estimate rather than server data. */
data class ReasoningTokenInfo(val tokens: Long, val estimated: Boolean)

/**
 * Tokenizer-independent estimate used while a reasoning block is still streaming
 * (or when the server did not report token usage).
 *
 * The weights are tokens per character, calibrated against reported reasoning token counts
 * of real OpenCode V2 sessions (BPE tokenizers of DeepSeek / Qwen / GPT-class models):
 * - Latin prose/code ≈ 4.2 chars per token (0.235);
 * - Cyrillic ≈ 2.3 chars per token (0.44);
 * - digits are usually split one by one (≈ 1.0);
 * - punctuation costs ~0.65 rather than a full token — most marks merge with a neighbour
 *   (`:`, `,`, `.`, quotes, markdown `*`/`` ` ``), which the old formula overcounted;
 * - newlines cost ~0.57; ordinary spaces are absorbed into the following token.
 * Median error on the calibration set is ~5% (the old heuristic overestimated by 12–14%
 * on average and by >20% on punctuation-heavy reasoning).
 */
fun estimateTokenCount(text: String): Long {
    if (text.isBlank()) return 0L
    var cyrillic = 0
    var latin = 0
    var digits = 0
    var punctuation = 0
    var newlines = 0
    for (ch in text) {
        when {
            ch == '\n' -> newlines++
            ch.isWhitespace() -> Unit
            ch in '\u0400'..'\u04FF' -> cyrillic++
            ch.isLetter() -> latin++
            ch.isDigit() -> digits++
            else -> punctuation++
        }
    }
    val raw = cyrillic * 0.44 + latin * 0.235 + digits * 1.05 + punctuation * 0.65 + newlines * 0.57
    return kotlin.math.ceil(raw).toLong().coerceAtLeast(1L)
}

/**
 * Tokens for one reasoning block of a message. When the server reported reasoning tokens
 * for the message, they are split between its blocks proportionally to text length;
 * otherwise the count is estimated from the text ([ReasoningTokenInfo.estimated] = true).
 */
fun reasoningPartTokens(text: String, totalReasoningChars: Int, messageReasoningTokens: Long?): ReasoningTokenInfo {
    if (text.isBlank()) return ReasoningTokenInfo(0L, estimated = messageReasoningTokens == null || messageReasoningTokens <= 0L)
    if (messageReasoningTokens != null && messageReasoningTokens > 0L && totalReasoningChars > 0) {
        val share = kotlin.math.round(messageReasoningTokens.toDouble() * text.length / totalReasoningChars)
            .toLong()
            .coerceAtLeast(1L)
        return ReasoningTokenInfo(share, estimated = false)
    }
    return ReasoningTokenInfo(estimateTokenCount(text), estimated = true)
}
