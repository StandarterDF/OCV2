package pro.opencode.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import pro.opencode.mobile.data.ContentPart

/** One question asked by the agent's `question` tool. */
data class QuestionToolItem(
    val header: String,
    val question: String,
    val options: List<QuestionToolOption>,
    val multiple: Boolean,
)

data class QuestionToolOption(val label: String, val description: String)

private fun questionText(obj: JSONObject): QuestionToolItem? {
    fun firstNonBlank(vararg keys: String): String {
        for (k in keys) {
            val v = obj.optString(k).trim()
            if (v.isNotEmpty() && v != "null") return v
        }
        return ""
    }
    val header = firstNonBlank("header", "title", "name")
    val question = firstNonBlank("question", "prompt", "text", "message", "description")
    val options = ArrayList<QuestionToolOption>()
    val arr = obj.optJSONArray("options") ?: obj.optJSONArray("choices")
    if (arr != null) {
        for (i in 0 until arr.length()) {
            val o = arr.opt(i)
            when (o) {
                is JSONObject -> {
                    val label = o.optString("label").trim().ifBlank { o.optString("value").trim() }
                    val desc = o.optString("description").trim().ifBlank { o.optString("hint").trim() }
                    if (label.isNotEmpty() || desc.isNotEmpty()) {
                        options.add(QuestionToolOption(label.ifBlank { desc }, if (label.isNotEmpty()) desc else ""))
                    }
                }
                is String -> if (o.isNotBlank()) options.add(QuestionToolOption(o.trim(), ""))
            }
        }
    }
    if (header.isEmpty() && question.isEmpty() && options.isEmpty()) return null
    val multiple = obj.optBoolean("multiple", false) || obj.optBoolean("multiSelect", false) || obj.optBoolean("multi_select", false)
    return QuestionToolItem(header, question, options, multiple)
}

/** Parses the `questions` array of the `question` tool input; tolerant to partial/streaming JSON. */
fun parseQuestionTool(input: JSONObject?): List<QuestionToolItem> {
    if (input == null) return emptyList()
    val arr: JSONArray = input.optJSONArray("questions")
        ?: input.optJSONArray("items")
        ?: (if (input.has("question") || input.has("header")) JSONArray().put(input) else return emptyList())
    val out = ArrayList<QuestionToolItem>()
    for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        questionText(obj)?.let { out.add(it) }
    }
    return out
}

/** Questions of a tool call: parsed `input` object, or parsed `inputText` while it is still streaming. */
fun questionToolItems(tool: ContentPart.Tool): List<QuestionToolItem> {
    tool.input?.let { parsed ->
        val fromInput = parseQuestionTool(parsed)
        if (fromInput.isNotEmpty()) return fromInput
    }
    if (tool.inputText.isBlank()) return emptyList()
    return runCatching { parseQuestionTool(JSONObject(tool.inputText)) }.getOrDefault(emptyList())
}

private val answerRegex = Regex("<<([\\s\\S]*?)>>")

/**
 * Human-readable answer of the `question` tool: turns OpenCode's
 * "User has answered your questions: \"<<Option>>\"" into just "Option".
 */
fun parseQuestionAnswer(output: String): String {
    val raw = output.trim()
    if (raw.isEmpty()) return ""
    if (raw.contains("dismiss", ignoreCase = true)) return "Вопрос закрыт без ответа"
    val matches = answerRegex.findAll(raw).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.toList()
    if (matches.isNotEmpty()) return matches.joinToString(", ")
    var text = raw
    text = text.replace(Regex("^User has answered your questions:\\s*", RegexOption.IGNORE_CASE), "")
    text = text.replace(Regex("\\s*You can now continue[\\s\\S]*$", RegexOption.IGNORE_CASE), "")
    text = text.trim().removeSurrounding("\"").trim()
    return text
}

@Composable
fun QuestionToolBody(
    tool: ContentPart.Tool,
    items: List<QuestionToolItem>,
    modifier: Modifier = Modifier,
) {
    val answer = parseQuestionAnswer(tool.output)
    val running = tool.status == "running" || tool.status == "streaming"
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEachIndexed { index, item ->
            if (index > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                ) {}
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (item.header.isNotEmpty()) {
                    Text(
                        text = item.header.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentAmber,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (item.question.isNotEmpty()) {
                    Text(
                        text = item.question,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    )
                }
                if (item.options.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        item.options.forEach { option ->
                            val selected = answer.isNotEmpty() && answer.contains(option.label, ignoreCase = true)
                            val borderColor = if (selected) AccentGreen.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
                            val bg = if (selected) AccentGreen.copy(alpha = 0.08f) else Color.Transparent
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = bg,
                                border = BorderStroke(1.dp, borderColor),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Icon(
                                        imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (selected) AccentGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 1.dp).size(16.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = option.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        )
                                        if (option.description.isNotEmpty() && option.description != option.label) {
                                            Text(
                                                text = option.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        when {
            answer.isNotEmpty() -> {
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "ОТВЕТ ПОЛЬЗОВАТЕЛЯ",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = answer,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            running && tool.status == "running" -> {
                Text(
                    text = "Ожидает ответа пользователя…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
        }
        if (tool.status == "error" && !tool.error.isNullOrBlank()) {
            Row(modifier = Modifier.fillMaxWidth().background(AccentRed.copy(alpha = 0.10f)), verticalAlignment = Alignment.Top) {
                Spacer(Modifier.width(2.dp))
                Text(
                    text = tool.error,
                    color = AccentRed,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(9.dp),
                )
            }
        }
    }
}
