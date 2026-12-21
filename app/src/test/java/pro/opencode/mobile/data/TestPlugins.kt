package pro.opencode.mobile.data

/**
 * Test-only fixture for CoreTest. The app itself ships with NO preinstalled display plugins;
 * repository plugin files live in `plugins/` and are imported by the user manually.
 */
object TestPlugins {

    val KANBAN: String = """
{
  "id": "kanban",
  "name": "Kanban MCP",
  "description": "Тестовый плагин: вызовы Kanban MCP — задачи, заметки, агенты, доски и поиск по коду",
  "tools": ["kanban_*", "mcp__kanban__*"],
  "server": "kanban",
  "accent": "violet",
  "icon": "kanban",
  "title": "{input.q|input.query|input.action|input.task_id|input.tasks.0.title|output.project.name|Kanban}",
  "subtitle": "{output.board.name|output.updated.folder_path|input.agent_id|}",
  "badge": "{input.action|ok}",
  "fields": [
    {"label": "Задача", "path": "input.task_id"},
    {"label": "Агент", "path": "input.agent_id"},
    {"label": "Доска", "path": "input.board"},
    {"label": "Запрос", "path": "input.q"},
    {"label": "Поиск", "path": "input.query"}
  ],
  "progress": {"value": "output.criteria.done", "total": "output.criteria.total", "label": "Критерии приёмки"},
  "list": {
    "path": "output.agents|output.created|output.boards|output.criteria_checked",
    "title": "{name|title|}",
    "subtitle": "{role|}",
    "badge": "{agent_id|id|}",
    "state": "{online|status|}"
  },
  "sample": {
    "tool": "kanban_get_project_meta",
    "input": {},
    "output": "{\"ok\":true,\"project\":{\"id\":26,\"name\":\"NarutoMod Addon\",\"slug\":\"narutomod-addon\",\"description\":\"Порт форка Sekwah Naruto Mod 1.11.0 в аддон narutoaddon поверх официального NarutoMod 1.8.1\"},\"board\":{\"id\":32,\"name\":\"Главная\",\"task_count\":235},\"scope\":\"all\",\"boards\":[{\"id\":32,\"name\":\"Главная\",\"task_count\":235,\"is_default\":1},{\"id\":33,\"name\":\"Восемь врат\",\"task_count\":2,\"is_default\":0},{\"id\":34,\"name\":\"Режимы\",\"task_count\":18,\"is_default\":0}]}"
  }
}
""".trimIndent()

    val ALL: List<String> = listOf(KANBAN)
    val IDS: List<String> = listOf("kanban")
}
