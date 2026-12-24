package pro.opencode.mobile.data

import org.json.JSONArray
import org.json.JSONObject

private fun TokenUsage.toJson(): JSONObject = JSONObject().apply {
    put("input", input)
    put("output", output)
    put("reasoning", reasoning)
    put("cache", JSONObject().put("read", cacheRead).put("write", cacheWrite))
}

fun SessionInfo.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("title", title)
    put("projectID", projectID)
    if (parentID != null) put("parentID", parentID)
    if (agent != null) put("agent", agent)
    if (model != null) put("model", model.toJson())
    put("cost", cost)
    put("tokens", tokens.toJson())
    put("time", JSONObject().apply {
        put("created", created)
        put("updated", updated)
        if (idle != null) put("idle", idle)
        if (viewed != null) put("viewed", viewed)
        if (archived != null) put("archived", archived)
    })
    put("location", JSONObject().put("directory", locationDir))
    if (outcome != null) put("outcome", outcome)
    if (subpath != null) put("subpath", subpath)
    if (autoApprove) put("permissions", JSONObject().put("action", "*").put("resource", "*").put("effect", "allow"))
}

fun ProjectInfo.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("name", name)
    put("canonical", canonical)
    if (iconColor != null) put("icon", JSONObject().put("color", iconColor))
    put("time", JSONObject().put("created", created).put("updated", updated).put("active", active))
}

fun ModelInfo.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("modelID", modelID)
    put("providerID", providerID)
    put("providerName", providerName)
    put("name", name)
    put("variants", JSONArray().apply { variants.forEach { put(JSONObject().put("id", it)) } })
    if (defaultVariant != null) put("experimental", JSONObject().put("defaultVariant", defaultVariant))
    put("enabled", enabled)
    put("status", status)
    put("limit", JSONObject().put("context", contextLimit).put("input", inputLimit).put("output", outputLimit))
    put("cost", JSONArray().put(JSONObject().put("input", costIn).put("output", costOut)
        .put("cache", JSONObject().put("read", costCacheRead).put("write", costCacheWrite))))
    put("capabilities", JSONObject().put("input", JSONArray(inputModalities)))
    put("type", type)
}

fun parseCachedModels(raw: String): List<ModelInfo> = runCatching {
    val arr = JSONArray(raw)
    (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        val providerName = o.str("providerName") ?: o.strOr("providerID")
        ModelInfo.parse(o, mapOf(o.strOr("providerID") to providerName))
    }
}.getOrDefault(emptyList())

fun AgentInfo.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("name", name)
    put("description", description)
    put("mode", mode)
    put("hidden", hidden)
    if (color != null) put("color", color)
    if (model != null) put("model", model.toJson())
}

fun parseCachedAgents(raw: String): List<AgentInfo> = runCatching {
    val arr = JSONArray(raw)
    (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(AgentInfo::parse) }
}.getOrDefault(emptyList())

fun McpServer.toJson(): JSONObject = JSONObject().apply {
    put("name", name)
    if (title != null) put("title", title)
    put("status", JSONObject().apply {
        put("status", status)
        if (error != null) put("error", error)
    })
}

fun parseCachedMcp(raw: String): List<McpServer> = runCatching {
    val arr = JSONArray(raw)
    (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(McpServer::parse) }
}.getOrDefault(emptyList())

fun List<SessionInfo>.sessionsToJson(): String = JSONArray().also { arr -> forEach { arr.put(it.toJson()) } }.toString()
fun parseCachedSessions(raw: String): List<SessionInfo> = runCatching {
    val arr = JSONArray(raw)
    (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(SessionInfo::parse) }
}.getOrDefault(emptyList())
fun List<ProjectInfo>.projectsToJson(): String = JSONArray().also { arr -> forEach { arr.put(it.toJson()) } }.toString()
fun parseCachedProjects(raw: String): List<ProjectInfo> = runCatching {
    val arr = JSONArray(raw)
    (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(ProjectInfo::parse) }
}.getOrDefault(emptyList())
fun List<SkillInfo>.skillsToJson(): String = JSONArray().also { arr ->
    forEach { s -> arr.put(JSONObject().put("id", s.id).put("name", s.name).put("description", s.description)) }
}.toString()

fun parseCachedSkills(raw: String): List<SkillInfo> = runCatching {
    val arr = JSONArray(raw)
    (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        SkillInfo(o.optString("id"), o.optString("name"), o.optString("description"))
    }
}.getOrDefault(emptyList())

fun List<CommandInfo>.commandsToJson(): String = JSONArray().also { arr ->
    forEach { c -> arr.put(JSONObject().put("name", c.name).put("description", c.description)) }
}.toString()

fun parseCachedCommands(raw: String): List<CommandInfo> = runCatching {
    val arr = JSONArray(raw)
    (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        CommandInfo(o.optString("name"), o.optString("description"))
    }
}.getOrDefault(emptyList())

fun List<ModelInfo>.modelsToJson(): String = JSONArray().also { arr -> forEach { arr.put(it.toJson()) } }.toString()
fun List<AgentInfo>.agentsToJson(): String = JSONArray().also { arr -> forEach { arr.put(it.toJson()) } }.toString()
fun List<McpServer>.mcpToJson(): String = JSONArray().also { arr -> forEach { arr.put(it.toJson()) } }.toString()
