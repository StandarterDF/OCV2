package pro.opencode.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pro.opencode.mobile.data.AppPlugin
import pro.opencode.mobile.data.PluginEngine
import java.io.File

/** Every plugin in the repository `plugins/` folder must parse, have a sample, and match it. */
class PluginsFolderTest {
    private fun pluginsDir(): File {
        val candidates = listOf(File("../plugins"), File("plugins"), File("../../plugins"))
        return candidates.firstOrNull { it.isDirectory } ?: error("plugins folder not found")
    }

    @Test
    fun repositoryPluginsAreValidAndHaveSamples() {
        val files = pluginsDir().listFiles { f -> f.isFile && f.name.endsWith(".json") }?.sortedBy { it.name }.orEmpty()
        assertTrue("plugins folder has no JSON files", files.isNotEmpty())
        val ids = HashSet<String>()
        for (file in files) {
            val raw = file.readText(Charsets.UTF_8)
            val plugin = AppPlugin.parse(raw)
            assertNotNull("${file.name}: invalid plugin JSON", plugin)
            plugin!!
            assertTrue("${file.name}: duplicate id ${plugin.id}", ids.add(plugin.id))
            assertTrue("${file.name}: no tools or server", plugin.tools.isNotEmpty() || plugin.server.isNotBlank())
            val sample = plugin.sample
            assertNotNull("${file.name}: missing sample", sample)
            val tool = sample!!.optString("tool")
            assertTrue("${file.name}: sample.tool blank", tool.isNotBlank())
            assertTrue("${file.name}: sample tool '$tool' is not matched by plugin", plugin.matches(tool))
            assertTrue("${file.name}: sample tool not matched with mcp__ prefix", plugin.matches("mcp__${plugin.server}__$tool") || plugin.tools.any { it == tool })
            val toolPart = PluginEngine.sampleTool(plugin)
            assertNotNull("${file.name}: sample tool is null", toolPart)
            assertTrue("${file.name}: title is blank for sample", PluginEngine.title(plugin, toolPart!!).isNotBlank())
            val roundTrip = AppPlugin.parse(plugin.toJson().toString())
            assertNotNull("${file.name}: JSON round-trip failed", roundTrip)
            assertFalse("${file.name}: id empty after round-trip", roundTrip!!.id.isBlank())
        }
    }

    @Test
    fun appShipsNoDefaultPlugins() {
        // No bundled plugin text in production sources: only the test fixture has "kanban".
        val mainRoot = listOf(File("src/main"), File("app/src/main")).firstOrNull { it.isDirectory }
        if (mainRoot != null) {
            val offenders = mainRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }
                .filter { it.readText().contains("TestPlugins") || it.readText().contains("\"name\": \"Kanban MCP\"") }
                .map { it.name }.toList()
            assertEquals("production sources still reference bundled plugins: $offenders", emptyList<String>(), offenders)
        }
    }
}
