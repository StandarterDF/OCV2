package pro.opencode.mobile.ui

import pro.opencode.mobile.data.AgentInfo
import pro.opencode.mobile.data.CommandInfo
import pro.opencode.mobile.data.SkillInfo

/** The "/command" or "@mention" token currently being typed at the end of the composer text. */
data class ComposerTrigger(val start: Int, val end: Int, val char: Char, val query: String)

/** One row of the composer suggestion menu. */
sealed interface ComposerSuggestion {
    val title: String
    val subtitle: String
    /** Text inserted in place of the trigger token. */
    val insert: String

    data class Command(val info: CommandInfo) : ComposerSuggestion {
        override val title: String get() = "/${info.name}"
        override val subtitle: String get() = info.description
        override val insert: String get() = "/${info.name} "
    }

    data class Skill(val info: SkillInfo) : ComposerSuggestion {
        override val title: String get() = "@${info.id}"
        override val subtitle: String get() = info.description
        override val insert: String get() = "@${info.id} "
    }

    data class Subagent(val agent: AgentInfo) : ComposerSuggestion {
        override val title: String get() = "@${agent.id}"
        override val subtitle: String get() = agent.description
        override val insert: String get() = "@${agent.id} "
    }
}

private val triggerRegex = Regex("(?:^|\\s)([/@])([^\\s]*)$")

/** Finds a slash or at-sign token at the very end of [text] (where the cursor is while typing). */
fun findComposerTrigger(text: String): ComposerTrigger? {
    val m = triggerRegex.find(text) ?: return null
    val at = m.groups[1]?.range?.first ?: return null
    return ComposerTrigger(at, text.length, m.groupValues[1][0], m.groupValues[2])
}

/**
 * Suggestions for the composer: "/" at the start of the message lists built-in/plugin commands,
 * "@" anywhere lists skills and subagents. Matching is case-insensitive; prefix matches go first.
 */
fun buildComposerSuggestions(
    text: String,
    commands: List<CommandInfo>,
    skills: List<SkillInfo>,
    agents: List<AgentInfo>,
    limit: Int = 40,
): List<ComposerSuggestion> {
    val t = findComposerTrigger(text) ?: return emptyList()
    val q = t.query.lowercase()
    return when (t.char) {
        '/' -> {
            if (t.start != 0) return emptyList()
            commands
                .filter { q.isEmpty() || it.name.lowercase().contains(q) || it.description.lowercase().contains(q) }
                .sortedWith(compareBy({ if (it.name.lowercase().startsWith(q)) 0 else 1 }, { it.name }))
                .take(limit)
                .map { ComposerSuggestion.Command(it) }
        }
        '@' -> {
            val skillItems = skills
                .filter {
                    q.isEmpty() || it.id.lowercase().contains(q) || it.name.lowercase().contains(q) ||
                        it.description.lowercase().contains(q)
                }
                .sortedWith(compareBy({ if (it.id.lowercase().startsWith(q) || it.name.lowercase().startsWith(q)) 0 else 1 }, { it.id }))
                .map { ComposerSuggestion.Skill(it) }
            val subItems = agents
                .filter {
                    it.mode == "subagent" && !it.hidden && (
                        q.isEmpty() || it.id.lowercase().contains(q) || it.name.lowercase().contains(q) ||
                            it.description.lowercase().contains(q)
                        )
                }
                .sortedBy { it.id }
                .map { ComposerSuggestion.Subagent(it) }
            (skillItems + subItems).take(limit)
        }
        else -> emptyList()
    }
}

/** Replace the trigger token (e.g. "@bro") with the picked suggestion ("@browser "). */
fun applyComposerSuggestion(text: String, trigger: ComposerTrigger, suggestion: ComposerSuggestion): String {
    val start = trigger.start.coerceIn(0, text.length)
    val end = trigger.end.coerceIn(start, text.length)
    return text.substring(0, start) + suggestion.insert + text.substring(end)
}
