package pro.opencode.mobile.data

/**
 * Pure helpers for the "Придумать заголовок" button in the rename dialog: build a compact prompt
 * from the conversation and clean up whatever the model returns into a one-line title.
 */
object TitleGen {

    private const val MAX_FIRST_USER = 700
    private const val MAX_LAST_USER = 300
    private const val MAX_ASSISTANT = 400
    private const val MAX_TITLE = 60

    /**
     * [userTexts] and [assistantTexts] are in chronological order. The prompt includes the first
     * user request (the topic), the last user message and the latest assistant replies.
     */
    fun buildPrompt(userTexts: List<String>, assistantTexts: List<String>): String {
        val users = userTexts.map { it.trim() }.filter { it.isNotEmpty() }
        val assistants = assistantTexts.map { it.trim() }.filter { it.isNotEmpty() }
        val sb = StringBuilder()
        sb.append("Придумай короткий заголовок для этого диалога с ИИ-агентом.\n")
        sb.append("Правила: ответь только заголовком, без кавычек, без точки в конце, без пояснений; ")
        sb.append("2–4 слова, не длиннее 40 символов; на языке диалога; по сути задачи, а не общие слова.\n\n")
        sb.append("Диалог:\n")
        users.firstOrNull()?.let { sb.append("Пользователь: ").append(clip(it, MAX_FIRST_USER)).append('\n') }
        if (users.size > 1) {
            users.last().let { sb.append("Пользователь (последнее): ").append(clip(it, MAX_LAST_USER)).append('\n') }
        }
        assistants.takeLast(2).forEach { sb.append("Ассистент: ").append(clip(it, MAX_ASSISTANT)).append('\n') }
        sb.append("\nЗаголовок:")
        return sb.toString()
    }

    /** Turn the model's reply into a clean single-line title ("" when nothing usable is left). */
    fun cleanTitle(raw: String): String {
        val lines = raw.replace("\r\n", "\n").replace('\r', '\n').split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        for (line in lines) {
            var t = line
            // Drop markdown bullets/headings and bold wrappers, then "Заголовок:" prefixes.
            t = t.replace(Regex("^#{1,6}\\s*"), "")
            t = t.replace(Regex("^[-*•]\\s+"), "")
            t = t.replace("**", "").replace("__", "").trim()
            val lower = t.lowercase()
            for (prefix in listOf("заголовок", "название", "title")) {
                if (lower.startsWith(prefix)) {
                    val rest = t.substring(prefix.length).trimStart()
                    if (rest.startsWith(":") || rest.startsWith("-") || rest.startsWith("—")) {
                        t = rest.substring(1).trimStart()
                    }
                    break
                }
            }
            t = t.replace("**", "").replace("__", "").trim()
            // Strip wrapping quotes and trailing sentence punctuation (in any order: «Title». -> Title).
            var changed = true
            while (changed) {
                val before = t
                t = t.trim('"', '\'', '«', '»', '“', '”', '„', '`', ' ', '\t')
                t = t.trimEnd('.', '!', '…', ',', ';', ':', ' ', '\t')
                if (t == before) changed = false
            }
            // Collapse inner whitespace.
            t = t.replace(Regex("\\s+"), " ")
            if (t.isEmpty()) continue
            if (t.length > MAX_TITLE) {
                val cut = t.take(MAX_TITLE)
                val lastSpace = cut.lastIndexOf(' ')
                t = (if (lastSpace > 24) cut.substring(0, lastSpace) else cut).trim()
            }
            if (t.any { it.isLetterOrDigit() }) return t
        }
        return ""
    }

    private fun clip(text: String, max: Int): String {
        val oneLine = text.replace(Regex("\\s+"), " ").trim()
        return if (oneLine.length <= max) oneLine else oneLine.take(max).trimEnd() + "…"
    }
}
