package pro.opencode.mobile

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pro.opencode.mobile.data.AppPlugin
import pro.opencode.mobile.data.ContentPart
import pro.opencode.mobile.data.PluginEngine
import pro.opencode.mobile.ui.turnGroupParts
import pro.opencode.mobile.ui.turnPluginTools
import pro.opencode.mobile.data.UiMessage

class ExecuteWrapperTest {
    private val deepseek = AppPlugin.parse(
        """
        {
          "id": "deepseek-search",
          "name": "DeepSeek Search",
          "server": "deepseek-search",
          "tools": ["deepseek_*", "mcp__deepseek-search__*"],
          "icon": "search",
          "accent": "blue",
          "title": "{input.query|Поиск DeepSeek}",
          "subtitle": "DeepSeek Search · до {input.count|10} источников",
          "badge": "search",
          "fields": [{"label": "Запрос", "path": "input.query"}, {"label": "Результатов", "path": "input.count"}]
        }
        """.trimIndent(),
    )!!

    private fun executeCall(vararg calls: JSONObject): ContentPart.Tool {
        val arr = org.json.JSONArray()
        calls.forEach { arr.put(it) }
        return ContentPart.Tool(
            callId = "exec_1",
            name = "execute",
            status = "completed",
            created = 1000,
            ran = 1000,
            completed = 1500,
            input = JSONObject().put("code", "const r = await tools[\"deepseek-search\"].deepseek_search(...); return r;"),
            inputText = "",
            metadata = JSONObject().put("toolCalls", arr),
            output = "Found result...",
        )
    }

    @Test
    fun nestedMcpCallInsideExecuteIsRenderedByPlugin() {
        val exec = executeCall(
            JSONObject()
                .put("tool", "deepseek-search.deepseek_search")
                .put("status", "completed")
                .put("input", JSONObject().put("query", "OpenCode V2 MCP плагины").put("count", 5)),
        )
        val picked = PluginEngine.pick(listOf(deepseek), exec)
        assertNotNull("execute wrapper should resolve to the deepseek plugin", picked)
        assertEquals("deepseek-search", picked!!.id)
        assertEquals("OpenCode V2 MCP плагины", PluginEngine.title(deepseek, exec))
        assertEquals("DeepSeek Search · до 5 источников", PluginEngine.subtitle(deepseek, exec))
        assertEquals("search", PluginEngine.badge(deepseek, exec))
        assertEquals(listOf("Запрос" to "OpenCode V2 MCP плагины", "Результатов" to "5"), PluginEngine.fields(deepseek, exec))

        // The wrapper leaves the collapsed group as a plugin card, not a raw "execute" row.
        val turn = listOf(
            UiMessage(id = "a", type = "assistant", created = 1, content = listOf(exec, ContentPart.Text("Готово"))),
        )
        val inline = turnPluginTools(turn, listOf(deepseek))
        assertEquals(listOf("exec_1"), inline.map { it.second.callId })
        assertTrue(turnGroupParts(turn, showReasoning = true, inlineToolIds = setOf("exec_1")).isEmpty())
    }

    @Test
    fun executeWithMultipleMcpCallsPicksFirstMatchingPlugin() {
        val exec = executeCall(
            JSONObject().put("tool", "other-server.other_tool").put("input", JSONObject()),
            JSONObject()
                .put("tool", "deepseek-search.deepseek_search")
                .put("status", "completed")
                .put("input", JSONObject().put("query", "второй запрос").put("count", 3)),
        )
        assertEquals("deepseek-search", PluginEngine.pick(listOf(deepseek), exec)?.id)
        assertEquals("второй запрос", PluginEngine.title(deepseek, exec))
        // A plain non-execute tool still works exactly as before.
        val plain = ContentPart.Tool(
            callId = "c1", name = "deepseek_search", status = "completed", created = 1,
            input = JSONObject().put("query", "обычный вызов"),
        )
        assertEquals("обычный вызов", PluginEngine.title(deepseek, plain))
    }
}
