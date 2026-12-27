package pro.opencode.mobile.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("ocv2_settings", Context.MODE_PRIVATE)

    init {
        // DeepSeek TTS reads Russian with a strong accent (no Russian in its API): move the
        // old saved choice once to Android's system TTS; DeepSeek stays selectable in Settings.
        if (!prefs.getBoolean("tts_deepseek_migrated_v1", false)) {
            val old = prefs.getString("tts_provider", null)
            val edit = prefs.edit().putBoolean("tts_deepseek_migrated_v1", true)
            if (old == TtsProviders.DEEPSEEK) edit.putString("tts_provider", TtsProviders.SYSTEM)
            edit.apply()
        }
        migrateSecrets()
    }

    /** Re-encrypts legacy plaintext secrets once after upgrading. */
    private fun migrateSecrets() {
        val secretKeys = listOf("password", "deepseek_api_key", "google_api_key", "kie_api_key", "server_profiles")
        val edit = prefs.edit()
        var changed = false
        for (key in secretKeys) {
            val raw = prefs.getString(key, null)
            if (!raw.isNullOrEmpty() && !SecretCodec.isEncrypted(raw)) {
                edit.putString(key, SecretCodec.encrypt(raw))
                changed = true
            }
        }
        if (changed) edit.apply()
    }

    private fun secret(key: String): String = SecretCodec.decrypt(prefs.getString(key, null))
    private fun setSecret(key: String, value: String) {
        prefs.edit().putString(key, if (value.isEmpty()) "" else SecretCodec.encrypt(value)).apply()
    }

    var serverUrl: String
        get() = prefs.getString("server_url", "") ?: ""
        set(v) = prefs.edit().putString("server_url", v).apply()

    /** Saved connection profiles (name/URL/password) for quick switching between servers. */
    var serverProfiles: List<ServerProfile>
        get() = parseProfiles(secret("server_profiles"))
        set(v) = setSecret("server_profiles", profilesToJson(v))

    var activeProfileId: String
        get() = prefs.getString("active_profile", "") ?: ""
        set(v) = prefs.edit().putString("active_profile", v).apply()

    var password: String
        get() = secret("password")
        set(v) = setSecret("password", v)

    var themeMode: String
        get() = prefs.getString("theme_mode", "amoled") ?: "amoled"
        set(v) = prefs.edit().putString("theme_mode", v).apply()

    /** Accent palette key: amber | blue | orange | green | custom. */
    var accentKey: String
        get() = prefs.getString("accent_key", "amber") ?: "amber"
        set(v) = prefs.edit().putString("accent_key", v).apply()

    /** Custom accent colour in "#RRGGBB" form. */
    var customAccent: String
        get() = prefs.getString("custom_accent", "#FFB000") ?: "#FFB000"
        set(v) = prefs.edit().putString("custom_accent", v).apply()

    var showReasoning: Boolean
        get() = prefs.getBoolean("show_reasoning", true)
        set(v) = prefs.edit().putBoolean("show_reasoning", v).apply()

    var autoExpandTools: Boolean
        get() = prefs.getBoolean("auto_expand_tools", false)
        set(v) = prefs.edit().putBoolean("auto_expand_tools", v).apply()

    var builtinBrowser: Boolean
        get() = prefs.getBoolean("builtin_browser", true)
        set(v) = prefs.edit().putBoolean("builtin_browser", v).apply()

    /** Relay requests to localhost/LAN hosts through the computer that runs the server. */
    var localSitesRelay: Boolean
        get() = prefs.getBoolean("local_sites_relay", true)
        set(v) = prefs.edit().putBoolean("local_sites_relay", v).apply()

    var sendOnEnter: Boolean
        get() = prefs.getBoolean("send_on_enter", false)
        set(v) = prefs.edit().putBoolean("send_on_enter", v).apply()

    /** Show reasoning block size in characters (default) or tokens. */
    var reasoningMetric: String
        get() = if (prefs.getString("reasoning_metric", "chars") == "tokens") "tokens" else "chars"
        set(v) = prefs.edit().putString("reasoning_metric", if (v == "tokens") "tokens" else "chars").apply()

    /** One-time cleanup flag: older builds installed a bundled Kanban test plugin by default. */
    var legacyBuiltinPluginCleaned: Boolean
        get() = prefs.getBoolean("legacy_builtin_plugin_cleaned", false)
        set(v) = prefs.edit().putBoolean("legacy_builtin_plugin_cleaned", v).apply()

    /** Show the microphone button in the chat composer. */
    var voiceInputEnabled: Boolean
        get() = prefs.getBoolean("voice_input_enabled", true)
        set(v) = prefs.edit().putBoolean("voice_input_enabled", v).apply()

    /** Speech-to-text provider: "tinyasr" (on-device, default), "opencode" (server), "deepseek", "google" or "kie". */
    var voiceProvider: String
        get() = VoiceProviders.normalize(prefs.getString("voice_provider", VoiceProviders.TINYASR))
        set(v) = prefs.edit().putString("voice_provider", VoiceProviders.normalize(v)).apply()

    /** Language code for on-device tinyasr recognition (default ru). */
    var tinyAsrLanguage: String
        get() = TinyAsrCatalog.normalizeLanguage(prefs.getString("tinyasr_language", TinyAsrCatalog.DEFAULT_LANGUAGE))
        set(v) = prefs.edit().putString("tinyasr_language", TinyAsrCatalog.normalizeLanguage(v)).apply()

    /** Text-to-speech provider: Android system engine, "opencode" (server) or "deepseek". */
    var ttsProvider: String
        get() = TtsProviders.normalize(prefs.getString("tts_provider", TtsProviders.SYSTEM))
        set(v) = prefs.edit().putString("tts_provider", TtsProviders.normalize(v)).apply()

    /** DeepSeek TTS voice: "stella" (female) or "tide" (male). */
    var ttsVoice: String
        get() = DeepSeekTtsVoices.normalize(prefs.getString("tts_voice", DeepSeekTtsVoices.STELLA))
        set(v) = prefs.edit().putString("tts_voice", DeepSeekTtsVoices.normalize(v)).apply()

    /** OpenCode server transcription model key ("providerID/modelID"); empty falls back to session model. */
    var voiceModel: String
        get() = prefs.getString("voice_model", "") ?: ""
        set(v) = prefs.edit().putString("voice_model", v.trim()).apply()

    /** OpenCode server speech (TTS) model key ("providerID/modelID"); empty falls back to session model. */
    var ttsModel: String
        get() = prefs.getString("tts_model", "") ?: ""
        set(v) = prefs.edit().putString("tts_model", v.trim()).apply()

    /** DeepSeek API key used only for DeepSeek ASR requests (never logged). */
    var deepseekApiKey: String
        get() = secret("deepseek_api_key")
        set(v) = setSecret("deepseek_api_key", v.trim())

    /** Google Cloud API key used only for Speech-to-Text requests (never logged). */
    var googleApiKey: String
        get() = secret("google_api_key")
        set(v) = setSecret("google_api_key", v.trim())

    /** Language code for Google Speech (BCP-47, default ru-RU). */
    var googleSpeechLanguage: String
        get() = prefs.getString("google_speech_language", "ru-RU")?.ifBlank { "ru-RU" } ?: "ru-RU"
        set(v) = prefs.edit().putString("google_speech_language", v.trim().ifBlank { "ru-RU" }).apply()

    /** KIE API key shared by KIE speech recognition and TTS (never logged). */
    var kieApiKey: String
        get() = secret("kie_api_key")
        set(v) = setSecret("kie_api_key", v.trim())

    /** Selected KIE speech-to-text model id; empty falls back to the built-in default. */
    var kieVoiceModel: String
        get() = prefs.getString("kie_voice_model", "") ?: ""
        set(v) = prefs.edit().putString("kie_voice_model", v.trim()).apply()

    /** Selected KIE text-to-speech model id; empty falls back to the built-in default. */
    var kieTtsModel: String
        get() = prefs.getString("kie_tts_model", "") ?: ""
        set(v) = prefs.edit().putString("kie_tts_model", v.trim()).apply()

    var lastDirectory: String
        get() = prefs.getString("last_directory", "") ?: ""
        set(v) = prefs.edit().putString("last_directory", v).apply()

    /** Preferred primary agent for new chats; empty means the server default (build when present). */
    var defaultAgentId: String
        get() = prefs.getString("default_agent_id", "") ?: ""
        set(v) = prefs.edit().putString("default_agent_id", v.trim()).apply()

    var notificationsEnabled: Boolean
        get() = prefs.getBoolean("notifications_enabled", true)
        set(v) = prefs.edit().putBoolean("notifications_enabled", v).apply()

    /** Background work limit in minutes: 0 = off, -1 = unlimited, otherwise N minutes. */
    var backgroundWorkMinutes: Int
        get() = prefs.getInt("background_work_minutes", 60)
        set(v) = prefs.edit().putInt("background_work_minutes", v).apply()

    /** Keep the open chat and session list updated while the app is in background. */
    var backgroundSyncChat: Boolean
        get() = prefs.getBoolean("background_sync_chat", true)
        set(v) = prefs.edit().putBoolean("background_sync_chat", v).apply()

    /** Auto-archive root sessions untouched for more than N days; 0 = never. */
    var autoArchiveDays: Int
        get() = prefs.getInt("auto_archive_days", 0).let { if (it in AUTO_ARCHIVE_DAY_OPTIONS) it else 0 }
        set(v) = prefs.edit().putInt("auto_archive_days", if (v in AUTO_ARCHIVE_DAY_OPTIONS) v else 0).apply()

    /** How many extra minutes a session stays shown as active after work finished. */
    var activeLingerMinutes: Int
        get() = prefs.getInt("active_linger_minutes", 5).let { if (it in ACTIVE_LINGER_OPTIONS) it else 5 }
        set(v) = prefs.edit().putInt("active_linger_minutes", if (v in ACTIVE_LINGER_OPTIONS) v else 5).apply()

    var hideEmptyProjects: Boolean
        get() = prefs.getBoolean("hide_empty_projects", false)
        set(v) = prefs.edit().putBoolean("hide_empty_projects", v).apply()

    /** Last selected sessions tab: all | active | pinned | archived. */
    var sessionFilter: String
        get() = prefs.getString("session_filter", "all")?.takeIf { it in SESSION_FILTERS } ?: "all"
        set(v) = prefs.edit().putString("session_filter", if (v in SESSION_FILTERS) v else "all").apply()

    var favoriteProjects: Set<String>
        get() = readSet("favorite_projects")
        set(v) = writeSet("favorite_projects", v)

    /** Project ids hidden from the Projects tab (reversible). */
    var hiddenProjects: Set<String>
        get() = readSet("hidden_projects")
        set(v) = writeSet("hidden_projects", v)

    /** Project ids deleted from the app (tombstones so a server refresh does not bring them back). */
    var removedProjects: Set<String>
        get() = readSet("removed_projects")
        set(v) = writeSet("removed_projects", v)

    /** Sessions where agent questions (forms) are answered automatically with defaults. */
    var autoAnswerForms: Set<String>
        get() = readSet("auto_answer_forms")
        set(v) = writeSet("auto_answer_forms", v)

    /** Last known server gateway URLs for a profile (local LAN + public fallback). */
    fun gateways(profileKey: String): List<String> {
        val raw = prefs.getString("gateways:$profileKey", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun setGateways(profileKey: String, urls: List<String>) {
        val arr = JSONArray()
        urls.forEach { arr.put(it) }
        prefs.edit().putString("gateways:$profileKey", arr.toString()).apply()
    }

    var chatFontScale: Float
        get() = prefs.getFloat("chat_font_scale", 1f)
        set(v) = prefs.edit().putFloat("chat_font_scale", v).apply()

    fun draft(sessionId: String): String = prefs.getString("draft:$sessionId", "") ?: ""
    fun setDraft(sessionId: String, text: String) {
        if (text.isEmpty()) prefs.edit().remove("draft:$sessionId").apply()
        else prefs.edit().putString("draft:$sessionId", text).apply()
    }

    /** Last visible chat position: "bottom" or "scrollOffset\nrowKey". */
    fun chatScroll(sessionId: String): String? {
        if (sessionId.isBlank()) return null
        return prefs.getString("chat_scroll:$sessionId", null)
    }

    fun setChatScroll(sessionId: String, value: String) {
        if (sessionId.isBlank()) return
        prefs.edit().putString("chat_scroll:$sessionId", value).apply()
    }

    fun removeChatScroll(sessionId: String) {
        if (sessionId.isBlank()) return
        prefs.edit().remove("chat_scroll:$sessionId").apply()
    }

    var favorites: Set<String>
        get() = readSet("favorites")
        set(v) = writeSet("favorites", v)

    /** Model keys ("providerID/modelID") the user chose not to show in model pickers. */
    var hiddenModels: Set<String>
        get() = readSet("hidden_models")
        set(v) = writeSet("hidden_models", v)

    var pinned: Set<String>
        get() = readSet("pinned")
        set(v) = writeSet("pinned", v)

    var collapsedProjects: Set<String>
        get() = readSet("collapsed_projects")
        set(v) = writeSet("collapsed_projects", v)

    /** MCP servers enabled for a concrete session; null when the session was never configured. */
    fun sessionMcpNames(sessionId: String): Set<String>? {
        if (sessionId.isBlank()) return null
        val key = "mcp_session:$sessionId"
        if (!prefs.contains(key)) return null
        return readSet(key)
    }

    fun setSessionMcpNames(sessionId: String, names: Set<String>) {
        if (sessionId.isBlank()) return
        writeSet("mcp_session:$sessionId", names)
    }

    fun removeSessionMcpNames(sessionId: String) {
        if (sessionId.isBlank()) return
        prefs.edit().remove("mcp_session:$sessionId").apply()
    }

    /** Enabled display plugins for one project (key: project id or "dir:<directory>"). */
    fun pluginsEnabled(projectKey: String): Set<String> = readSet("plugins_on:$projectKey")
    fun setPluginsEnabled(projectKey: String, ids: Set<String>) = writeSet("plugins_on:$projectKey", ids)

    /** Plugin catalog sources (name + URL). Seeded with the project's own GitHub `plugins/` folder. */
    var pluginSources: List<PluginSource>
        get() = if (!prefs.contains("plugin_sources")) defaultPluginSources()
        else parsePluginSources(prefs.getString("plugin_sources", null))
        set(v) = prefs.edit().putString("plugin_sources", pluginSourcesToJson(v)).apply()

    /** User-assigned display names for plugins (plugin id → alias), shown in the catalog. */
    var pluginAliases: Map<String, String>
        get() = parsePluginAliases(prefs.getString("plugin_aliases", null))
        set(v) = prefs.edit().putString("plugin_aliases", pluginAliasesToJson(v)).apply()

    /** Last model picked or used on this server; carried into new chats. */
    var lastModel: ModelRef?
        get() {
            val raw = prefs.getString(lastModelKey(), null) ?: return null
            return runCatching { ModelRef.parse(JSONObject(raw)) }.getOrNull()
        }
        set(v) {
            val key = lastModelKey()
            if (v == null) prefs.edit().remove(key).apply()
            else prefs.edit().putString(key, v.toJson().toString()).apply()
        }

    private fun lastModelKey(): String = "last_model:" + serverUrl.trim().trimEnd('/')

    /** Drop a plugin id from every project's enabled set (used when the plugin is uninstalled). */
    fun removePluginFromAllProjects(id: String) {
        val keys = prefs.all.keys.filter { it.startsWith("plugins_on:") }
        for (k in keys) {
            val cur = readSet(k)
            if (id in cur) writeSet(k, cur - id)
        }
    }

    val isConfigured: Boolean
        get() = serverUrl.isNotBlank() && password.isNotBlank()

    private fun readSet(key: String): Set<String> {
        val raw = prefs.getString(key, null) ?: return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }.toSet()
        }.getOrDefault(emptySet())
    }

    private fun writeSet(key: String, value: Set<String>) {
        val arr = JSONArray()
        value.forEach { arr.put(it) }
        prefs.edit().putString(key, arr.toString()).apply()
    }

    fun clearConnection() {
        prefs.edit().remove("server_url").remove("password").apply()
    }

    companion object {
        /** Allowed auto-archive thresholds in days (0 = disabled). */
        val AUTO_ARCHIVE_DAY_OPTIONS = setOf(0, 3, 7, 30)
        /** Allowed "keep active after finish" periods in minutes. */
        val ACTIVE_LINGER_OPTIONS = setOf(5, 10, 30, 60)
        val SESSION_FILTERS = setOf("all", "active", "pinned", "archived")
    }
}
