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

/** Pre-lowercased lookup lists so per-keystroke filtering does not lowercase every item. */
class ComposerIndex internal constructor(
    internal val commands: List<CommandEntry>,
    internal val skills: List<SkillEntry>,
    internal val subagents: List<SubagentEntry>,
) {
    internal class CommandEntry(val info: CommandInfo, val nameL: String, val descL: String)
    internal class SkillEntry(val info: SkillInfo, val idL: String, val nameL: String, val descL: String)
    internal class SubagentEntry(val info: AgentInfo, val idL: String, val nameL: String, val descL: String)
}

fun buildComposerIndex(
    commands: List<CommandInfo>,
    skills: List<SkillInfo>,
    agents: List<AgentInfo>,
): ComposerIndex = ComposerIndex(
    commands = commands.map {
        ComposerIndex.CommandEntry(it, it.name.lowercase(), it.description.lowercase())
    },
    skills = skills.map {
        ComposerIndex.SkillEntry(it, it.id.lowercase(), it.name.lowercase(), it.description.lowercase())
    },
    subagents = agents.asSequence()
        .filter { it.mode == "subagent" && !it.hidden }
        .map { ComposerIndex.SubagentEntry(it, it.id.lowercase(), it.name.lowercase(), it.description.lowercase()) }
        .toList(),
)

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
): List<ComposerSuggestion> =
    buildComposerSuggestions(text, buildComposerIndex(commands, skills, agents), limit)

fun buildComposerSuggestions(
    text: String,
    index: ComposerIndex,
    limit: Int = 40,
): List<ComposerSuggestion> {
    val t = findComposerTrigger(text) ?: return emptyList()
    val q = t.query.lowercase()
    return when (t.char) {
        '/' -> {
            if (t.start != 0) return emptyList()
            index.commands
                .filter { q.isEmpty() || it.nameL.contains(q) || it.descL.contains(q) }
                .sortedWith(compareBy({ if (it.nameL.startsWith(q)) 0 else 1 }, { it.info.name }))
                .take(limit)
                .map { ComposerSuggestion.Command(it.info) }
        }
        '@' -> {
            val skillItems = index.skills
                .filter {
                    q.isEmpty() || it.idL.contains(q) || it.nameL.contains(q) ||
                        it.descL.contains(q)
                }
                .sortedWith(compareBy({ if (it.idL.startsWith(q) || it.nameL.startsWith(q)) 0 else 1 }, { it.info.id }))
                .map { ComposerSuggestion.Skill(it.info) }
            val subItems = index.subagents
                .filter {
                    q.isEmpty() || it.idL.contains(q) || it.nameL.contains(q) ||
                        it.descL.contains(q)
                }
                .sortedBy { it.info.id }
                .map { ComposerSuggestion.Subagent(it.info) }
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

enum class ComposerTokenKind { Command, Skill, Subagent, Image }

/** A finished "/command" or "@skill"/"@subagent" token inside the composer text. */
data class ComposerToken(val start: Int, val end: Int, val kind: ComposerTokenKind, val id: String)

private val tokenRegex = Regex("(?:^|\\s)([/@])([\\p{L}\\p{N}_.-]+)")
private val imageTokenRegex = Regex("\\[Image (\\d+)]")

/** Finds known command and mention tokens in [text] so the composer can highlight them. */
fun findComposerTokens(
    text: String,
    commands: List<CommandInfo>,
    skills: List<SkillInfo>,
    agents: List<AgentInfo>,
): List<ComposerToken> {
    val out = ArrayList<ComposerToken>()
    tokenRegex.findAll(text).forEach { m ->
        val sigil = m.groupValues[1][0]
        val token = m.groupValues[2]
        val start = m.groups[1]?.range?.first ?: return@forEach
        val end = start + 1 + token.length
        if (sigil == '/') {
            if (start == 0 && commands.any { it.name == token }) {
                out.add(ComposerToken(start, end, ComposerTokenKind.Command, token))
            }
        } else {
            val skill = skills.firstOrNull { it.id == token || it.name == token }
            if (skill != null) {
                out.add(ComposerToken(start, end, ComposerTokenKind.Skill, skill.id))
            } else {
                val ag = agents.firstOrNull { it.id == token && !it.hidden }
                if (ag != null) out.add(ComposerToken(start, end, ComposerTokenKind.Subagent, ag.id))
            }
        }
    }
    imageTokenRegex.findAll(text).forEach { m ->
        out.add(ComposerToken(m.range.first, m.range.last + 1, ComposerTokenKind.Image, m.groupValues[1]))
    }
    return out.sortedBy { it.start }
}

/** Result of collapsing a deletion that touched a mention/command/image token. */
data class ComposerDeletion(val text: String, val cursor: Int, val removed: ComposerToken? = null)

/**
 * Deleting any character of a finished mention/command token removes the whole token
 * instead of leaving a broken "@brows" fragment. Returns null for ordinary edits.
 */
fun wholeTokenDeletion(oldText: String, newText: String, tokens: List<ComposerToken>): ComposerDeletion? {
    if (newText.length >= oldText.length) return null
    var prefix = 0
    while (prefix < oldText.length && prefix < newText.length && oldText[prefix] == newText[prefix]) prefix++
    var suffix = 0
    while (suffix < oldText.length - prefix && suffix < newText.length - prefix &&
        oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
    ) suffix++
    val delStart = prefix
    val delEnd = oldText.length - suffix
    val token = tokens.firstOrNull { delStart < it.end && delEnd > it.start } ?: return null
    return ComposerDeletion(oldText.removeRange(token.start, token.end), token.start, token)
}
