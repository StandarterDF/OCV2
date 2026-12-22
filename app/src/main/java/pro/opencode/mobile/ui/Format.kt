package pro.opencode.mobile.ui

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun formatRelativeTime(ts: Long, now: Long = System.currentTimeMillis()): String {
    if (ts <= 0L) return ""
    val diff = now - ts
    if (diff < 0) return "только что"
    val min = diff / 60_000
    val hours = diff / 3_600_000
    val days = diff / 86_400_000
    return when {
        min < 1 -> "только что"
        min < 60 -> "$min мин назад"
        hours < 24 -> "$hours ч назад"
        days == 1L -> "вчера"
        days < 7 -> "$days дн назад"
        days < 30 -> "${days / 7} нед назад"
        else -> SimpleDateFormat("d MMM", Locale("ru")).format(Date(ts))
    }
}

/** Compact relative time for feed rows: "сейчас", "1 мин", "3 ч", "2 дн". */
fun formatShortRelativeTime(ts: Long, now: Long = System.currentTimeMillis()): String {
    if (ts <= 0L) return ""
    val diff = (now - ts).coerceAtLeast(0L)
    val min = diff / 60_000L
    val hours = diff / 3_600_000L
    val days = diff / 86_400_000L
    return when {
        min < 1 -> "сейчас"
        min < 60 -> "$min мин"
        hours < 24 -> "$hours ч"
        else -> "$days дн"
    }
}

/** Compact timestamp for the ledger gutter: 14:02 / вчера / 19.01 / 19.01.25. */
fun formatLedgerTime(ts: Long, now: Long = System.currentTimeMillis()): String {
    if (ts <= 0L) return ""
    val calNow = Calendar.getInstance().apply { timeInMillis = now }
    val calTs = Calendar.getInstance().apply { timeInMillis = ts }
    val sameDay = calNow.get(Calendar.YEAR) == calTs.get(Calendar.YEAR) && calNow.get(Calendar.DAY_OF_YEAR) == calTs.get(Calendar.DAY_OF_YEAR)
    if (sameDay) return SimpleDateFormat("HH:mm", Locale("ru")).format(Date(ts))
    val calYesterday = Calendar.getInstance().apply {
        timeInMillis = now
        add(Calendar.DAY_OF_YEAR, -1)
    }
    val isYesterday = calYesterday.get(Calendar.YEAR) == calTs.get(Calendar.YEAR) &&
        calYesterday.get(Calendar.DAY_OF_YEAR) == calTs.get(Calendar.DAY_OF_YEAR)
    if (isYesterday) return "вчера"
    val sameYear = calNow.get(Calendar.YEAR) == calTs.get(Calendar.YEAR)
    return SimpleDateFormat(if (sameYear) "dd.MM" else "dd.MM.yy", Locale("ru")).format(Date(ts))
}

fun formatClock(ts: Long): String {
    if (ts <= 0L) return ""
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = ts }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    return if (sameDay) SimpleDateFormat("HH:mm", Locale("ru")).format(Date(ts))
    else SimpleDateFormat("d MMM, HH:mm", Locale("ru")).format(Date(ts))
}

fun formatDuration(ms: Long?): String {
    if (ms == null || ms < 0) return ""
    return when {
        ms < 1000 -> "${ms} мс"
        ms < 60_000 -> String.format(Locale.US, "%.1f с", ms / 1000.0)
        else -> "${ms / 60_000} мин ${(ms % 60_000) / 1000} с"
    }
}

/** Grouped integer for counters: 1234 -> "1 234" (non-breaking spaces, mono-friendly). */
fun formatCount(n: Long): String = String.format(Locale.US, "%,d", n).replace(',', '\u00A0')

fun formatTokens(n: Long): String = when {
    n >= 1_000_000_000 -> String.format(Locale.US, "%.1fB", n / 1_000_000_000.0)
    n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000.0)
    n >= 10_000 -> String.format(Locale.US, "%.0fK", n / 1_000.0)
    n >= 1_000 -> String.format(Locale.US, "%.1fK", n / 1_000.0)
    else -> n.toString()
}

/** Russian plural form: pluralRu(5, "инструмент", "инструмента", "инструментов"). */
fun pluralRu(n: Int, one: String, few: String, many: String): String {
    val n10 = n % 10
    val n100 = n % 100
    return when {
        n10 == 1 && n100 != 11 -> one
        n10 in 2..4 && n100 !in 12..14 -> few
        else -> many
    }
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1_048_576 -> String.format(Locale.US, "%.1f МБ", bytes / 1_048_576.0)
    bytes >= 1024 -> String.format(Locale.US, "%.0f КБ", bytes / 1024.0)
    else -> "$bytes Б"
}

fun shortPath(path: String, maxSegments: Int = 2): String {
    val parts = path.split('\\', '/').filter { it.isNotEmpty() }
    if (parts.size <= maxSegments) return path
    return "…" + parts.takeLast(maxSegments).joinToString("\\")
}

fun compactPath(path: String, maxChars: Int = 44): String {
    if (path.length <= maxChars) return path
    val head = path.take(12)
    val tail = path.takeLast(maxChars - 13)
    return "$head…$tail"
}
