# Плагины отображения MCP для OC V2

Готовые файлы для ручного импорта в приложении: «Проекты» → кнопка с пазлом у проекта →
«Добавить плагин (JSON)» → вставить содержимое файла → «Установить». **По умолчанию в
приложение не установлен ни один плагин** — эти файлы лежат в репозитории и добавляются
вами вручную. После установки плагин нужно включить переключателем для нужного проекта.

| Файл | MCP-сервер | Что отображает |
| --- | --- | --- |
| `deepseek-search.json` | `deepseek-search` | `deepseek_search`, `deepseek_fetch` — запрос, число источников, уточнение |
| `kie-ai.json` | `kie` | `kie_*` — модели, цены, баланс кредитов, генерация и статус задач KIE AI |
| `gost-docs.json` | `gost-docs` | `gost_*` — тема/файл документа, тип работы, ГОСТ-поля |
| `telegram-mcp.json` | `TelegramMCP` | `notify_task_done` — проект, статус, комментарий |
| `laya.json` | `laya` | 19 инструментов Laya: guardrail, модерация, маршрутизация, PII |
| `markitdown.json` | `markitdown` | `convert_to_markdown` — источник документа |
| `searxng.json` | `searxng` | поиск, подсказки, чтение страниц, обратный поиск по картинке |
| `playwright.json` | `playwright` | `browser_*` — URL, элемент, текст, клавиша |
| `chrome-devtools.json` | `chrome-devtools` | навигация, клики, сеть, консоль, скриншоты, performance |
| `reddit.json` | `reddit` | посты, комментарии, поиск по сабреддитам и авторам |
| `windows-mcp.json` | `windows-mcp` | PowerShell, файлы, клики, скриншоты, процессы, реестр |
| `wireshark.json` | `wireshark` | 54 инструмента pcap-анализа: пакеты, фильтры, статистика |
| `rust-anything.json` | `rust-anything` | 38 инструментов порта/аудита: analyze, bridge, bench, gate … |
| `rea.json` | `rea` | реверс-инжиниринг: бинари, Android, Web, Electron, трассировки |
| `browse.json` | `browse` | `execute`, `status`, `tabs` — скриптовый браузер |
| `freecad.json` | `freecad` | документы, примитивы, PartDesign, эскизы и параметры FreeCAD |
| `huggingface.json` | `huggingface` | поиск моделей, датасетов, статей и документации HF |
| `tavily.json` | `tavily` | поиск, extract, crawl, map и research Tavily |

Формат и все возможности шаблонов — в `docs/PLUGINS.md` и `docs/PLUGINS_AI.md`.
