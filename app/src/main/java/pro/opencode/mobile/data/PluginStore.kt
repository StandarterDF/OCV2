package pro.opencode.mobile.data

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Phone-only storage for display plugins: each installed plugin is one JSON file in
 * `filesDir/plugins/<id>.json`. Nothing is read from or written to the computer — plugins only
 * change how tool calls are rendered in this app, and are enabled per project on the phone.
 */
class PluginStore(context: Context) {

    private val dir: File = File(context.applicationContext.filesDir, "plugins").apply { mkdirs() }

    private fun fileFor(id: String): File = File(dir, "$id.json")

    private fun validId(id: String): Boolean = id.isNotBlank() && id.matches(Regex("[A-Za-z0-9_.-]{1,64}"))

    /** All installed plugins (invalid files are skipped). Sorted by name. */
    fun list(): List<AppPlugin> {
        val files = dir.listFiles { f -> f.isFile && f.name.lowercase().endsWith(".json") } ?: return emptyList()
        return files.sortedBy { it.name.lowercase() }.mapNotNull { f ->
            runCatching { AppPlugin.parse(f.readText(Charsets.UTF_8)) }.getOrNull()
        }.sortedBy { it.name.lowercase() }
    }

    fun raw(id: String): String? = fileFor(id).takeIf { it.isFile }?.runCatching { readText(Charsets.UTF_8) }?.getOrNull()

    /**
     * Validate and save a plugin JSON. Replaces an installed plugin with the same id.
     * Throws IllegalArgumentException with a human-readable message when the JSON is invalid.
     */
    fun install(json: String): AppPlugin {
        val text = json.trim()
        if (text.isEmpty()) throw IllegalArgumentException("Пустой JSON")
        val obj = try {
            JSONObject(text)
        } catch (_: Exception) {
            throw IllegalArgumentException("Некорректный JSON: проверьте кавычки и запятые")
        }
        val plugin = AppPlugin.parse(obj)
            ?: throw IllegalArgumentException("Нужны поля \"id\" и хотя бы одно из \"tools\" или \"server\"")
        if (!validId(plugin.id)) throw IllegalArgumentException("id может содержать только латиницу, цифры, _ . - (до 64 символов)")
        dir.mkdirs()
        fileFor(plugin.id).writeText(obj.toString(2), Charsets.UTF_8)
        return plugin
    }

    fun remove(id: String) {
        runCatching { fileFor(id).delete() }
    }
}
