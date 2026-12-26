package pro.opencode.mobile

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.ui.graphics.luminance
import pro.opencode.mobile.data.AgentInfo
import pro.opencode.mobile.data.cleanOverviewPreview
import pro.opencode.mobile.data.activeRootSessions
import pro.opencode.mobile.data.autoFormAnswer
import pro.opencode.mobile.data.overviewPreviewFromRaw
import pro.opencode.mobile.data.sessionsToAutoArchive
import pro.opencode.mobile.data.unreadOverviewSessions
import pro.opencode.mobile.data.gatewayCandidates
import pro.opencode.mobile.data.normalizeGatewayUrl
import pro.opencode.mobile.data.primaryGateways
import pro.opencode.mobile.data.subnet24
import pro.opencode.mobile.ui.insertImageMarker
import pro.opencode.mobile.ui.removeImageMarker
import pro.opencode.mobile.data.AnsiTerminal
import pro.opencode.mobile.data.AppPlugin
import pro.opencode.mobile.data.CommandInfo
import pro.opencode.mobile.data.ContentPart
import pro.opencode.mobile.data.ExplorerFiles
import pro.opencode.mobile.data.ExplorerKind
import pro.opencode.mobile.data.LocalSites
import pro.opencode.mobile.data.ModelInfo
import pro.opencode.mobile.data.ModelRef
import pro.opencode.mobile.data.estimateCost
import pro.opencode.mobile.data.PluginEngine
import pro.opencode.mobile.data.PluginState
import pro.opencode.mobile.data.SessionInfo
import pro.opencode.mobile.data.SkillInfo
import pro.opencode.mobile.data.TestPlugins
import pro.opencode.mobile.data.TitleGen
import pro.opencode.mobile.data.TokenUsage
import pro.opencode.mobile.data.UiMessage
import pro.opencode.mobile.data.toJson
import pro.opencode.mobile.data.isTodoToolName
import pro.opencode.mobile.data.parseTodoItems
import pro.opencode.mobile.ui.ChatRow
import pro.opencode.mobile.ui.ChatRowsCache
import pro.opencode.mobile.ui.ComposerSuggestion
import pro.opencode.mobile.ui.ComposerTokenKind
import pro.opencode.mobile.ui.agentColor
import pro.opencode.mobile.ui.AccentOptions
import pro.opencode.mobile.ui.accentColorFor
import pro.opencode.mobile.ui.colorToHex
import pro.opencode.mobile.ui.normalizeAccentHex
import pro.opencode.mobile.ui.parseAccentHex
import pro.opencode.mobile.ui.applyComposerSuggestion
import pro.opencode.mobile.ui.buildComposerSuggestions
import pro.opencode.mobile.ui.findComposerTokens
import pro.opencode.mobile.ui.findComposerTrigger
import pro.opencode.mobile.ui.wholeTokenDeletion
import pro.opencode.mobile.ui.backgroundResultPreview
import pro.opencode.mobile.ui.buildChatRows
import pro.opencode.mobile.ui.collectActiveSubagents
import pro.opencode.mobile.ui.countSubagentStats
import pro.opencode.mobile.ui.parseBackgroundResult
import pro.opencode.mobile.ui.skillToolName
import pro.opencode.mobile.ui.subagentInfo
import pro.opencode.mobile.ui.turnGroupLabel
import pro.opencode.mobile.ui.turnPluginTools
import pro.opencode.mobile.ui.turnGroupParts
import pro.opencode.mobile.ui.turnSkills
import pro.opencode.mobile.ui.turnSubagents
import pro.opencode.mobile.ui.turnVisibleTexts
import pro.opencode.mobile.ui.TurnSegment
import pro.opencode.mobile.ui.buildTurnSegments
import pro.opencode.mobile.ui.chainGroupParts
import pro.opencode.mobile.data.aggregateSpeeds
import pro.opencode.mobile.data.sessionTokensWithSubagents
import pro.opencode.mobile.data.sessionTreeHasActive
import pro.opencode.mobile.data.sessionTreeRoot
import pro.opencode.mobile.data.extractTodos
import pro.opencode.mobile.data.formatCost
import pro.opencode.mobile.data.formatModelPrice
import pro.opencode.mobile.data.formatRate
import pro.opencode.mobile.data.globMatches
import pro.opencode.mobile.data.parsePlugins
import pro.opencode.mobile.data.pluginsToJson
import pro.opencode.mobile.data.CatalogPlugin
import pro.opencode.mobile.data.OFFICIAL_SOURCE_URL
import pro.opencode.mobile.data.PluginSource
import pro.opencode.mobile.data.PluginSourceRef
import pro.opencode.mobile.data.applyPluginAlias
import pro.opencode.mobile.data.defaultPluginSources
import pro.opencode.mobile.data.defaultSourceName
import pro.opencode.mobile.data.filterCatalogPlugins
import pro.opencode.mobile.data.jsDelivrGithubRawUrl
import pro.opencode.mobile.data.normalizePluginSourceUrl
import pro.opencode.mobile.data.parsePluginAliases
import pro.opencode.mobile.data.parsePluginSources
import pro.opencode.mobile.data.pluginAliasesToJson
import pro.opencode.mobile.data.pluginSourcesToJson
import pro.opencode.mobile.data.resolvePluginSource
import pro.opencode.mobile.data.parseFsEntries
import pro.opencode.mobile.data.parseMessage
import pro.opencode.mobile.data.parseMessages
import pro.opencode.mobile.data.reuseUnchangedMessages
import pro.opencode.mobile.data.parseSessionsPage
import pro.opencode.mobile.data.stepMetrics
import pro.opencode.mobile.data.visibleModels
import pro.opencode.mobile.net.normalizeServerUrl
import pro.opencode.mobile.net.parsePairQr
import pro.opencode.mobile.net.scanTargets
import pro.opencode.mobile.net.ipv4ToLong
import pro.opencode.mobile.net.longToIpv4
import pro.opencode.mobile.ui.MdBlock
import pro.opencode.mobile.ui.mathToUnicode
import pro.opencode.mobile.ui.formatLedgerTime
import pro.opencode.mobile.ui.formatShortRelativeTime
import pro.opencode.mobile.ui.formatRelativeTime
import pro.opencode.mobile.ui.formatTokens
import pro.opencode.mobile.ui.parseMarkdown
import pro.opencode.mobile.ui.parseMarkdownCached
import pro.opencode.mobile.ui.StreamingMarkdownParser

class CoreTest {

    @Test
    fun normalizeServerUrlAddsSchemeAndTrimsSlash() {
        assertEquals("http://192.168.1.10:28894", normalizeServerUrl(" 192.168.1.10:28894/ "))
        assertEquals("https://example.com", normalizeServerUrl("https://example.com/"))
        assertEquals("https://example.com", normalizeServerUrl("example.com/"))
        assertEquals("", normalizeServerUrl("   "))
    }

    @Test
    fun parsesSessionsPageWithCursor() {
        val raw = JSONObject(
            """
            {"data":[{"id":"ses_1","projectID":"p1","title":"Hello","agent":"build",
              "model":{"id":"deepseek-v4.1-flash","providerID":"opencode-go","variant":"low"},
              "cost":0.012,"tokens":{"input":100,"output":20,"reasoning":5,"cache":{"read":900,"write":0}},
              "time":{"created":1000,"updated":2000},"location":{"directory":"E:\\Work\\App"}}],
             "cursor":{"next":"n1","previous":null}}
            """.trimIndent()
        )
        val page = parseSessionsPage(raw)
        assertEquals(1, page.data.size)
        val s = page.data[0]
        assertEquals("Hello", s.displayTitle)
        assertEquals("E:\\Work\\App", s.locationDir)
        assertEquals(ModelRef("deepseek-v4.1-flash", "opencode-go", "low"), s.model)
        assertEquals(900L, s.tokens.cacheRead)
        assertEquals("n1", page.nextCursor)
        assertNull(page.prevCursor)
        assertFalse(s.isArchived)
    }

    @Test
    fun visibleModelsFiltersHiddenKeys() {
        val a = ModelInfo.parse(JSONObject("""{"id":"a","providerID":"p1","name":"A"}"""))
        val b = ModelInfo.parse(JSONObject("""{"id":"b","providerID":"p2","name":"B"}"""))
        val visible = visibleModels(listOf(a, b), setOf("p1/a"))
        assertEquals(listOf("p2/b"), visible.map { it.key })
        assertEquals(2, visibleModels(listOf(a, b), emptySet()).size)
    }

    @Test
    fun modelPriceLineShowsInputOutputOrUnspecified() {
        val paid = ModelInfo.parse(
            JSONObject("""{"id":"m","providerID":"p","name":"M","cost":[{"input":1.25,"output":7.5}]}"""),
        )
        assertEquals("вход $1.25 · выход $7.50 за 1M", formatModelPrice(paid))
        val free = ModelInfo.parse(
            JSONObject("""{"id":"f","providerID":"p","name":"F","cost":[{"input":0,"output":0}]}"""),
        )
        assertEquals("цена не указана", formatModelPrice(free))
    }

    @Test
    fun parsesAssistantMessageWithToolStates() {
        val raw = JSONObject(
            """
            {"id":"msg_1","type":"assistant","agent":"build","model":{"id":"m","providerID":"p"},
             "time":{"created":100,"completed":350},
             "content":[
               {"type":"reasoning","text":"thinking","time":{"created":100,"completed":120}},
               {"type":"text","text":"Done!"},
               {"type":"tool","id":"call_1","name":"shell",
                "state":{"status":"completed","input":"{\"command\":\"ls -la\"}",
                  "content":[{"type":"text","text":"file1\nfile2"}],
                  "metadata":{"exit":0}},"time":{"created":130,"completed":300}},
               {"type":"tool","id":"call_2","name":"edit",
                "state":{"status":"completed","input":{"path":"a.txt","oldString":"a","newString":"b"},
                  "content":[{"type":"text","text":"Edited a.txt"}],
                  "metadata":{"files":[{"file":"a.txt","patch":"@@ -1 +1 @@\n-a\n+b","additions":1,"deletions":1,"status":"modified"}]}},
                "time":{"created":300,"completed":340}}
             ]}
            """.trimIndent()
        )
        val m = parseMessage(raw)
        assertEquals("assistant", m.type)
        assertEquals(250L, m.durationMs)
        assertEquals(4, m.content.size)
        val reasoning = m.content[0] as ContentPart.Reasoning
        assertEquals(0L, reasoning.seconds)
        assertEquals("thinking", reasoning.text)
        val text = m.content[1] as ContentPart.Text
        assertEquals("Done!", text.text)
        val shell = m.content[2] as ContentPart.Tool
        assertEquals("completed", shell.status)
        assertEquals("ls -la", shell.input?.optString("command"))
        assertEquals("file1\nfile2", shell.output)
        assertEquals(0, shell.metadata?.optInt("exit"))
        val edit = m.content[3] as ContentPart.Tool
        assertEquals(1, edit.files.size)
        assertEquals("a.txt", edit.files[0].file)
        assertEquals(1, edit.files[0].additions)
    }

    @Test
    fun parsesUserMessageAndAttachments() {
        val raw = JSONObject(
            """{"id":"msg_u","type":"user","time":{"created":50},"text":"look",
                "files":[{"data":"AAAA","mime":"image/png","name":"a.png"}]}"""
        )
        val m = parseMessage(raw)
        assertEquals("user", m.type)
        assertEquals("look", m.text)
        assertEquals(1, m.files.size)
        assertEquals("image/png", m.files[0].mime)
    }

    @Test
    fun parsesErrorToolAndShellAndCompaction() {
        val errTool = parseMessage(
            JSONObject(
                """{"id":"m1","type":"assistant","agent":"a","model":{"id":"x","providerID":"y"},"time":{"created":1},
                 "content":[{"type":"tool","id":"c","name":"shell","state":{"status":"error","input":{"command":"bad"},
                 "error":{"type":"ToolError","message":"boom"}},"time":{"created":1}}]}"""
            )
        )
        val t = errTool.content[0] as ContentPart.Tool
        assertEquals("error", t.status)
        assertEquals("boom", t.error)

        val shell = parseMessage(JSONObject("""{"id":"m2","type":"shell","time":{"created":1,"completed":11},"shellID":"sh","command":"echo hi","status":"exited","exit":0,"output":{"output":"hi","cursor":2,"size":2,"truncated":false}}"""))
        assertEquals("echo hi", shell.text)
        assertEquals("hi", shell.output)
        assertEquals(0, shell.exitCode)
        assertEquals(10L, shell.durationMs)
        assertEquals("sh", shell.shellID)

        val comp = parseMessage(JSONObject("""{"id":"m3","type":"compaction","time":{"created":1},"status":"completed","reason":"auto","summary":"short summary"}"""))
        assertEquals("short summary", comp.text)
        assertEquals("auto", comp.meta)
    }

    @Test
    fun extractsLatestTodosFromTranscript() {
        val arr = JSONArray(
            """
            [
             {"id":"u","type":"user","time":{"created":1},"text":"go"},
             {"id":"a1","type":"assistant","time":{"created":2},"agent":"b","model":{"id":"m","providerID":"p"},"content":[
               {"type":"tool","id":"t1","name":"todowrite","state":{"status":"completed","input":{"todos":[
                 {"content":"First","status":"completed"},{"content":"Second","status":"in_progress"}]},"content":[{"type":"text","text":"ok"}]},"time":{"created":2}}
             ]},
             {"id":"a2","type":"assistant","time":{"created":3},"agent":"b","model":{"id":"m","providerID":"p"},"content":[
               {"type":"tool","id":"t2","name":"todowrite","state":{"status":"completed","input":{"todos":[
                 {"content":"First","status":"completed"},{"content":"Second","status":"completed"},{"content":"Third","status":"pending"}]},"content":[{"type":"text","text":"ok"}]},"time":{"created":3}}
             ]}
            ]
            """.trimIndent()
        )
        val todos = extractTodos(parseMessages(arr))
        assertEquals(3, todos.size)
        assertTrue(todos[0].isDone)
        assertTrue(todos[1].isDone)
        assertEquals("Third", todos[2].content)
        assertFalse(todos[2].isDone)
        assertNotNull(todos[2].status)
    }

    @Test
    fun parsesStepTimingFromAssistantMessage() {
        val m = parseMessage(
            JSONObject(
                """{"id":"msg_t","type":"assistant","time":{"created":1000,"firstToken":2000,"streamed":4900,"completed":5000},
                    "agent":"build","model":{"id":"m","providerID":"p"},"content":[],
                    "tokens":{"input":500,"output":300,"reasoning":100,"cache":{"read":10000,"write":0}}}"""
            )
        )
        assertEquals(2000L, m.firstTokenAt)
        assertEquals(4900L, m.streamedAt)
        assertEquals(5000L, m.completedAt)
        assertEquals(4000L, m.durationMs)
        val metrics = stepMetrics(m)!!
        assertEquals(4000L, metrics.totalMs)
        assertEquals(1000L, metrics.ttftMs)
        assertEquals(3000L, metrics.generationMs)
        assertEquals(400L, metrics.generatedTokens)
        assertEquals(400 * 1000.0 / 3000, metrics.tps!!, 0.001)
        assertEquals(500.0, metrics.pp!!, 0.001)
        assertTrue(metrics.hasSpeeds)
    }

    @Test
    fun computesLiveDurationAndAggregateSpeeds() {
        val t0 = 1_000_000L
        val a = UiMessage(
            id = "a", type = "assistant", created = t0, streaming = false,
            tokens = TokenUsage(input = 500, output = 300, reasoning = 100),
            firstTokenAt = t0 + 1000, completedAt = t0 + 4000, durationMs = 3000,
        )
        val b = UiMessage(
            id = "b", type = "assistant", created = t0, streaming = false,
            tokens = TokenUsage(input = 1000, output = 50, reasoning = 0),
            firstTokenAt = t0 + 500, completedAt = t0 + 1500, durationMs = 1500,
        )
        val stats = aggregateSpeeds(listOf(a, b), now = t0 + 10_000)
        assertEquals(2, stats.steps)
        assertEquals(5500L, stats.totalMs)
        // (400 + 50) tokens / (3000 + 1000) ms
        assertEquals(450 * 1000.0 / 4000, stats.tps!!, 0.001)
        // (500 + 1000) prompt tokens / (1000 + 500) ms
        assertEquals(1000.0, stats.pp!!, 0.001)
        assertEquals(750L, stats.avgTtftMs)

        // Running step: elapsed time is live, speeds are not reported yet.
        val live = UiMessage(id = "c", type = "assistant", created = t0, streaming = true)
        val liveMetrics = stepMetrics(live, now = t0 + 2500)!!
        assertEquals(2500L, liveMetrics.totalMs)
        assertNull(liveMetrics.tps)
        assertNull(liveMetrics.pp)
        assertFalse(liveMetrics.hasSpeeds)

        assertEquals("62.4", formatRate(62.43))
        assertEquals("209", formatRate(208.8))
        assertEquals("1.5k", formatRate(1500.0))
    }

    @Test
    fun markdownParserHandlesBlocks() {
        val md = """
            # Title

            Hello **world** and `code`.

            ```kotlin
            fun main() = println("hi")
            ```

            - one
            - two
              - nested

            1. first
            2. second

            > quote line

            ---
        """.trimIndent()
        val blocks = parseMarkdown(md)
        assertTrue(blocks[0] is MdBlock.Heading)
        assertEquals(1, (blocks[0] as MdBlock.Heading).level)
        assertTrue(blocks[1] is MdBlock.Paragraph)
        val code = blocks[2] as MdBlock.Code
        assertEquals("kotlin", code.lang)
        assertEquals("fun main() = println(\"hi\")", code.code)
        val list = blocks[3] as MdBlock.ListBlock
        assertFalse(list.ordered)
        assertEquals(3, list.items.size)
        assertEquals(1, list.items[2].depth)
        val ordered = blocks[4] as MdBlock.ListBlock
        assertTrue(ordered.ordered)
        assertEquals(1, ordered.items[0].number)
        assertTrue(blocks[5] is MdBlock.Quote)
        assertTrue(blocks[6] is MdBlock.Divider)
    }

    @Test
    fun markdownParserHandlesUnclosedCodeFenceAndTaskList() {
        val blocks = parseMarkdown("```\nline1\nline2")
        assertEquals(1, blocks.size)
        val code = blocks[0] as MdBlock.Code
        assertNull(code.lang)
        assertEquals("line1\nline2", code.code)

        val tasks = parseMarkdown("- [x] done\n- [ ] todo")[0] as MdBlock.ListBlock
        assertEquals(true, tasks.items[0].checked)
        assertEquals(false, tasks.items[1].checked)
        assertEquals("done", tasks.items[0].text)
    }

    @Test
    fun markdownParserSupportsTablesAndBlockMath() {
        val md = """
            | Имя | Значение | Комментарий |
            |:----|:--------:|------------:|
            | a   | 1        | `x \| y`    |
            | b   | 2        | **жирный**  |

            ${'$'}${'$'}E = mc^2${'$'}${'$'}

            \[
            \frac{a}{b} + \sqrt{x}
            \]
        """.trimIndent()
        val blocks = parseMarkdown(md)
        val table = blocks[0] as MdBlock.Table
        assertEquals(listOf("Имя", "Значение", "Комментарий"), table.headers)
        assertEquals(listOf("left", "center", "right"), table.aligns)
        assertEquals(2, table.rows.size)
        assertEquals("a", table.rows[0][0])
        assertEquals("`x | y`", table.rows[0][2])
        assertTrue(blocks[1] is MdBlock.Math)
        assertEquals("E = mc^2", (blocks[1] as MdBlock.Math).latex)
        assertTrue(blocks[2] is MdBlock.Math)
        assertTrue((blocks[2] as MdBlock.Math).latex.contains("\\frac{a}{b}"))
    }

    @Test
    fun chatRowsCacheMatchesFullBuildForStreamingAppendAndPrepend() {
        val u1 = UiMessage(id = "u1", type = "user", created = 1, text = "q1")
        val a1 = UiMessage(
            id = "a1", type = "assistant", created = 2,
            content = listOf(ContentPart.Text("a")),
        )
        val a2 = UiMessage(
            id = "a2", type = "assistant", created = 3,
            content = listOf(ContentPart.Text("b")),
        )
        val cache = ChatRowsCache()
        fun keys(msgs: List<UiMessage>, expected: List<ChatRow>): List<String> {
            val actual = cache.build(msgs)
            assertEquals(expected.map { it.key }, actual.map { it.key })
            assertEquals(expected.map { it::class }, actual.map { it::class })
            return actual.map { it.key }
        }
        val base = listOf(u1, a1)
        keys(base, buildChatRows(base))
        val appended = listOf(u1, a1, a2)
        keys(appended, buildChatRows(appended))
        val changedTail = listOf(u1, a1.copy(content = listOf(ContentPart.Text("a2"))))
        keys(changedTail, buildChatRows(changedTail))
        val older = listOf(UiMessage(id = "u0", type = "user", created = 0, text = "old")) + changedTail
        keys(older, buildChatRows(older))
    }

    @Test
    fun reuseUnchangedMessagesKeepsInstancesAndReturnsSameListWhenNothingChanged() {
        val u1 = UiMessage(id = "u1", type = "user", created = 1, text = "q")
        val a1 = UiMessage(id = "a1", type = "assistant", created = 2, content = listOf(ContentPart.Text("a")))
        val old = listOf(u1, a1)
        val same = listOf(
            UiMessage(id = "u1", type = "user", created = 1, text = "q"),
            UiMessage(id = "a1", type = "assistant", created = 2, content = listOf(ContentPart.Text("a"))),
        )
        assertTrue(reuseUnchangedMessages(old, same) === old)

        val changed = listOf(u1.copy(), a1.copy(content = listOf(ContentPart.Text("b"))))
        val merged = reuseUnchangedMessages(old, changed)
        assertTrue(merged !== old)
        assertTrue(merged[0] === u1)
        assertTrue(merged[1] === changed[1])
    }

    @Test
    fun streamingMarkdownParserMatchesFullParseOnEveryDelta() {
        val md = "Заголовок\n\nАбзац с **жирным** и `кодом`.\n\n```kotlin\nline1\n\nline2\n```\n\n" +
            "- пункт 1\n- пункт 2\n\n| a | b |\n|---|---|\n| 1 | 2 |\n\n" +
            "$$\nx = 1\n\ny = 2\n$$\n\nХвост ответа"
        val parser = StreamingMarkdownParser()
        val sb = StringBuilder()
        for (ch in md) {
            sb.append(ch)
            assertEquals(parseMarkdown(sb.toString()), parser.parse(sb.toString()))
        }
        // A rewritten source must reset the cache rather than reuse stale blocks.
        val replaced = "Новый текст\n\nвторая строка"
        assertEquals(parseMarkdown(replaced), parser.parse(replaced))

        // Streaming snapshot: completed blocks are parsed, the unfinished tail stays plain.
        val stream = StreamingMarkdownParser()
        val snap = stream.parseStreaming("# Заголовок\n\nАбзац **жирный**\n\n```\nкод")
        assertEquals(
            listOf(MdBlock.Heading(1, "Заголовок"), MdBlock.Paragraph("Абзац **жирный**")),
            snap.blocks,
        )
        assertEquals("```\nкод", snap.tail)
        val done = stream.parseStreaming("# Заголовок\n\nАбзац **жирный**\n\n")
        assertEquals(parseMarkdown("# Заголовок\n\nАбзац **жирный**\n\n"), done.blocks)
        assertEquals("", done.tail)
        assertEquals(parseMarkdown("**x**"), parseMarkdownCached("**x**"))
    }

    @Test
    fun inlineMathConvertsToUnicode() {
        assertEquals("α ≤ β", mathToUnicode("\\alpha \\le \\beta"))
        assertEquals("a/b", mathToUnicode("\\frac{a}{b}"))
        assertEquals("√(x)", mathToUnicode("\\sqrt{x}"))
        assertEquals("x² + y₁", mathToUnicode("x^2 + y_1"))
        // Backticks still win over dollar signs in ordinary text with currency
        val blocks = parseMarkdown("Цена ${'$'}5 и \\(x^2\\)")
        assertTrue(blocks[0] is MdBlock.Paragraph)
        assertEquals("Цена ${'$'}5 и \\(x^2\\)", (blocks[0] as MdBlock.Paragraph).text)
    }

    @Test
    fun compactionsTokensAndFailureAreParsed() {
        val done = parseMessage(
            JSONObject(
                """{"id":"m1","type":"compaction","time":{"created":10},"status":"completed","reason":"auto",
                   "model":{"id":"m","providerID":"p"},"cost":0.03,
                   "tokens":{"input":12000,"output":1500,"reasoning":500,"cache":{"read":100,"write":20}},
                   "summary":"Сводка"}"""
            )
        )
        assertEquals("completed", done.status)
        assertEquals("auto", done.meta)
        assertEquals(12000L, done.tokens?.input)
        assertEquals(1500L, done.tokens?.output)
        assertEquals(0.03, done.cost ?: 0.0, 1e-9)
        assertEquals("m", done.model?.id)
        assertEquals("Сводка", done.text)

        val failed = parseMessage(
            JSONObject("""{"id":"m2","type":"compaction","time":{"created":10},"status":"failed","reason":"manual","error":{"message":"boom"},"summary":""}""")
        )
        assertEquals("failed", failed.status)
        assertEquals("boom", failed.error)
    }

    @Test
    fun estimateCostUsesModelPricesAndCacheRates() {
        val model = ModelInfo(
            id = "m", modelID = "m", providerID = "p", providerName = "p", name = "M",
            variants = emptyList(), defaultVariant = null, enabled = true, status = "active",
            contextLimit = 0, inputLimit = 0, outputLimit = 0,
            costIn = 2.0, costOut = 8.0, costCacheRead = 0.5, costCacheWrite = 1.0,
            inputModalities = emptyList(),
        )
        val tokens = TokenUsage(input = 1_000_000, output = 500_000, reasoning = 500_000, cacheRead = 2_000_000, cacheWrite = 1_000_000)
        // 2 + 8*(1M/1M) + 0.5*2 + 1*1 = 12
        assertEquals(12.0, estimateCost(tokens, model), 1e-9)
        assertEquals(0.0, estimateCost(tokens, null), 1e-9)
    }

    @Test
    fun networkScanTargetsStayInLocalSubnetAndSkipSelf() {
        assertEquals(0xC0A8010AL, ipv4ToLong("192.168.1.10"))
        assertEquals("192.168.1.10", longToIpv4(ipv4ToLong("192.168.1.10")!!))
        val targets = scanTargets("192.168.1.10", 24)
        assertEquals(253, targets.size)
        assertTrue("192.168.1.1" in targets)
        assertTrue("192.168.1.254" in targets)
        assertFalse("192.168.1.10" in targets)
        assertFalse("192.168.1.255" in targets)
        assertFalse("192.168.1.0" in targets)
        // Wider subnet is narrowed to the /24 around the device address.
        val wide = scanTargets("10.5.6.7", 16)
        assertEquals(253, wide.size)
        assertTrue("10.5.6.1" in wide)
        assertFalse("10.5.7.1" in wide)
    }

    @Test
    fun turnCollapsingGroupsEverythingBetweenUserMessages() {
        fun tool(id: String) = ContentPart.Tool(callId = id, name = "shell", status = "completed", created = 1)
        fun text(t: String) = ContentPart.Text(t)
        val user1 = UiMessage(id = "u1", type = "user", created = 1, text = "go")
        val a1 = UiMessage(id = "a1", type = "assistant", created = 2, content = listOf(ContentPart.Reasoning("thinking"), tool("t1")))
        val idle = UiMessage(id = "i1", type = "idle", created = 3, status = "succeeded")
        val a2 = UiMessage(id = "a2", type = "assistant", created = 4, content = listOf(text("intermediate narration"), tool("t2")))
        val a3 = UiMessage(id = "a3", type = "assistant", created = 5, content = listOf(text("final answer")))
        val user2 = UiMessage(id = "u2", type = "user", created = 6, text = "again")
        val a4 = UiMessage(id = "a4", type = "assistant", created = 7, content = listOf(text("plain reply")))
        val messages = listOf(user1, a1, idle, a2, a3, user2, a4)

        val rows = buildChatRows(messages)
        assertEquals(4, rows.size)
        assertTrue(rows[0] is ChatRow.UserRow)
        val turn1 = rows[1] as ChatRow.AssistantTurn
        assertEquals(listOf("a1", "a2", "a3"), turn1.messages.map { it.id })
        assertTrue(rows[2] is ChatRow.UserRow)
        val turn2 = rows[3] as ChatRow.AssistantTurn
        assertEquals(listOf("a4"), turn2.messages.map { it.id })

        // An assistant message breaks the chain: chain(a1) -> text(a2) -> chain(t2) -> text(a3).
        val segs = buildTurnSegments(turn1.messages, showReasoning = true)
        assertEquals(4, segs.size)
        assertTrue(segs[0] is TurnSegment.Chain)
        assertTrue(segs[1] is TurnSegment.Message)
        assertTrue(segs[2] is TurnSegment.Chain)
        assertTrue(segs[3] is TurnSegment.Message)
        assertEquals("intermediate narration", (segs[1] as TurnSegment.Message).part.text)
        assertEquals("final answer", (segs[3] as TurnSegment.Message).part.text)

        val parts = turnGroupParts(turn1.messages, showReasoning = true)
        assertEquals(3, parts.size)
        assertEquals(2, parts.count { it.second is ContentPart.Tool })
        assertEquals(1, parts.count { it.second is ContentPart.Reasoning })
        assertEquals(listOf("intermediate narration", "final answer"), turnVisibleTexts(turn1.messages, showReasoning = true))

        // Reasoning hidden by setting: it disappears from the group and from the counts.
        val noThoughts = turnGroupParts(turn1.messages, showReasoning = false)
        assertEquals(2, noThoughts.size)
        assertEquals(0, noThoughts.count { it.second is ContentPart.Reasoning })

        // Text-only turn: nothing to collapse, all text visible.
        assertTrue(turnGroupParts(turn2.messages, showReasoning = true).isEmpty())
        assertEquals(listOf("plain reply"), turnVisibleTexts(turn2.messages, showReasoning = true))

        // Short English summary labels for the collapsed line.
        assertEquals("Tools 12 · Thoughts 7", pro.opencode.mobile.ui.turnGroupLabel(12, 7))
        assertEquals("Tools 33", pro.opencode.mobile.ui.turnGroupLabel(33, 0))
        assertEquals("Thoughts 2", pro.opencode.mobile.ui.turnGroupLabel(0, 2))
    }

    @Test
    fun skillsAndSubagentsAreShownOutsideTheToolsGroup() {
        val skill = ContentPart.Tool(
            callId = "s1", name = "skill", status = "completed", created = 1,
            input = JSONObject("""{"id":"readme-writing"}"""),
        )
        val sub = ContentPart.Tool(
            callId = "s2", name = "subagent", status = "completed", created = 2, completed = 3,
            input = JSONObject("""{"agent":"coder","description":"Fix exe","prompt":"Do it","model":{"id":"m","providerID":"p"}}"""),
            metadata = JSONObject("""{"sessionID":"ses_child1","status":"running"}"""),
            output = "The subagent is working in the background (sessionID: ses_child1).",
        )
        val shell = ContentPart.Tool(callId = "s3", name = "shell", status = "completed", created = 1, input = JSONObject("""{"command":"ls"}"""))
        val a = UiMessage(
            id = "a", type = "assistant", created = 10,
            content = listOf(ContentPart.Reasoning("hm"), skill, sub, shell, ContentPart.Text("final")),
        )
        val turn = listOf(a)

        val skills = turnSkills(turn)
        assertEquals(1, skills.size)
        assertEquals("readme-writing", skillToolName(skills[0].second))

        val subs = turnSubagents(turn)
        assertEquals(1, subs.size)
        val info = subagentInfo(subs[0].second, childActive = true)
        assertEquals("coder", info.agent)
        assertEquals("Fix exe", info.description)
        assertEquals("Do it", info.prompt)
        assertEquals("ses_child1", info.childSessionId)
        assertTrue(info.running)
        assertFalse(info.failed)
        assertEquals("p/m", info.model)

        // Only reasoning + shell stay in the collapsible group; skill and subagent have their own rows.
        val parts = turnGroupParts(turn, showReasoning = true)
        assertEquals(2, parts.size)
        assertEquals(1, parts.count { it.second is ContentPart.Tool })
        assertEquals(listOf("final"), turnVisibleTexts(turn, showReasoning = true))
        assertEquals("Tools 1 · Thoughts 1", turnGroupLabel(1, 1))
    }

    @Test
    fun imageSkillAndCompactionBreakTheChainWhileSubagentDoesNot() {
        val shell1 = ContentPart.Tool(callId = "t1", name = "shell", status = "completed", created = 1)
        val image = ContentPart.Tool(callId = "img", name = "read", status = "completed", created = 1, input = JSONObject("""{"path":"E:/p/a.png"}"""))
        val shell2 = ContentPart.Tool(callId = "t2", name = "shell", status = "completed", created = 1)
        val skill = ContentPart.Tool(callId = "sk", name = "skill", status = "completed", created = 1, input = JSONObject("""{"id":"docs"}"""))
        val shell3 = ContentPart.Tool(callId = "t3", name = "shell", status = "completed", created = 1)
        val compact = ContentPart.Tool(callId = "cp", name = "compact", status = "completed", created = 1)
        val sub = ContentPart.Tool(callId = "sub", name = "subagent", status = "completed", created = 1)
        val shell4 = ContentPart.Tool(callId = "t4", name = "shell", status = "completed", created = 1)
        val msg = UiMessage(
            id = "a", type = "assistant", created = 1,
            content = listOf(
                ContentPart.Reasoning("think"), shell1, ContentPart.Text("промежуточный ответ"),
                shell2, image, shell3, skill, compact, sub, shell4,
            ),
        )
        val segs = buildTurnSegments(listOf(msg), showReasoning = true)
        assertEquals(8, segs.size)
        assertTrue(segs[0] is TurnSegment.Chain) // reasoning + shell1
        assertTrue(segs[1] is TurnSegment.Message)
        assertTrue(segs[2] is TurnSegment.Chain) // shell2 before image
        assertTrue(segs[3] is TurnSegment.Image)
        assertTrue(segs[4] is TurnSegment.Chain) // shell3 before skill
        assertTrue(segs[5] is TurnSegment.Skill)
        assertTrue(segs[6] is TurnSegment.Compaction)
        assertTrue(segs[7] is TurnSegment.Chain) // subagent + shell4, not broken by subagent
        val lastChain = (segs[7] as TurnSegment.Chain).parts
        assertEquals(listOf("sub", "t4"), lastChain.mapNotNull { (it.second as? ContentPart.Tool)?.callId })
        val lastGroup = chainGroupParts(lastChain, showReasoning = true)
        assertEquals(listOf("t4"), lastGroup.mapNotNull { (it.second as? ContentPart.Tool)?.callId })
        assertEquals(listOf("промежуточный ответ"), turnVisibleTexts(listOf(msg), showReasoning = true))
    }

    @Test
    fun sessionTreeAndTokensIncludeSubagentsForRootOnly() {
        val parents = mapOf("child" to "root", "grand" to "child", "other" to "root2")
        assertEquals("root", sessionTreeRoot("grand", parents))
        assertEquals("root", sessionTreeRoot("root", parents))
        assertTrue(sessionTreeHasActive("root", setOf("grand"), parents))
        assertFalse(sessionTreeHasActive("root2", setOf("grand"), parents))
        assertTrue(sessionTreeHasActive("root2", setOf("other"), parents))

        val root = SessionInfo(
            id = "root", title = "Root", projectID = "p", parentID = null, agent = null, model = null,
            cost = 0.0, tokens = TokenUsage(input = 10, output = 5, reasoning = 2, cacheRead = 100),
            created = 1, updated = 2, archived = null, locationDir = "E:\\x", outcome = null, subpath = null,
        )
        val child = root.copy(id = "child", parentID = "root", tokens = TokenUsage(input = 20, output = 7, reasoning = 3, cacheWrite = 4))
        val grand = root.copy(id = "grand", parentID = "child", tokens = TokenUsage(input = 1, output = 1))
        val total = sessionTokensWithSubagents(root, listOf(child, grand))
        assertEquals(31L, total.input)
        assertEquals(13L, total.output)
        assertEquals(5L, total.reasoning)
        assertEquals(100L, total.cacheRead)
        assertEquals(4L, total.cacheWrite)
        // A subagent chat shows only what that concrete child spent itself.
        assertEquals(child.tokens, sessionTokensWithSubagents(child, listOf(grand)))
    }

    @Test
    fun todosParsedFromMetadataAndRecognisedByAnyTodoToolName() {
        assertTrue(isTodoToolName("todowrite"))
        assertTrue(isTodoToolName("todo"))
        assertFalse(isTodoToolName("shell"))
        val meta = JSONObject(
            """{"todos":[{"content":"A","status":"completed"},{"content":"B","status":"in-progress"},{"title":"C","status":"pending"}]}"""
        )
        val list = parseTodoItems(null, meta)
        assertEquals(3, list.size)
        assertTrue(list[0].isDone)
        assertTrue(list[1].isActive)
        assertEquals("C", list[2].content)
        val a = UiMessage(
            id = "a", type = "assistant", created = 1,
            content = listOf(ContentPart.Tool(callId = "t", name = "todowrite", status = "completed", metadata = meta, created = 1)),
        )
        assertEquals(3, extractTodos(listOf(a)).size)
    }

    @Test
    fun backgroundResultBecomesSubagentCardRowInsteadOfRawText() {
        val raw = """
            <background-result kind="subagent" sessionID="ses_child1" state="completed" description="Тесты §9: 409 и «Недостаточно места»">
            **Статус:** `DONE`
            **Модель и уровень:** `localai/swift-qwen4-35b-a3b-nvfp4#low`
            Готово: все тесты зелёные.
            </background-result>
        """.trimIndent()
        val res = parseBackgroundResult(raw)!!
        assertEquals("subagent", res.kind)
        assertEquals("ses_child1", res.sessionID)
        assertEquals("completed", res.state)
        assertEquals("Тесты §9: 409 и «Недостаточно места»", res.description)
        assertTrue(res.body.contains("Готово: все тесты зелёные."))
        assertEquals("Готово: все тесты зелёные.", backgroundResultPreview(res.body))
        assertNull(parseBackgroundResult("обычное сообщение пользователя"))

        val msgs = listOf(
            UiMessage(id = "u1", type = "user", created = 1, text = "go"),
            UiMessage(id = "a1", type = "assistant", created = 2, content = listOf(ContentPart.Text("ok"))),
            UiMessage(id = "bg", type = "synthetic", created = 3, text = raw),
            UiMessage(id = "a2", type = "assistant", created = 4, content = listOf(ContentPart.Text("next"))),
        )
        val rows = buildChatRows(msgs)
        assertEquals(4, rows.size)
        assertTrue(rows[0] is ChatRow.UserRow)
        assertTrue(rows[1] is ChatRow.AssistantTurn)
        val bg = rows[2] as ChatRow.SubagentResultRow
        assertEquals("bg", bg.msg.id)
        assertTrue(rows[3] is ChatRow.AssistantTurn)
    }

    @Test
    fun subagentResultToleratesSessionIdSpellingsAndMetadataChildId() {
        val single = parseBackgroundResult(
            "<background-result kind='subagent' session_id='ses_abc123' state='completed' description='Fix bug'>body</background-result>",
        )!!
        assertEquals("ses_abc123", single.sessionID)
        assertEquals("Fix bug", single.description)
        val child = parseBackgroundResult(
            "<background-result kind=\"subagent\" childID=\"ses_xyz9\" state=\"completed\">body</background-result>",
        )!!
        assertEquals("ses_xyz9", child.sessionID)
        val idOnly = parseBackgroundResult(
            "<background-result kind=\"subagent\" id=\"ses_tag42\" state=\"completed\">body</background-result>",
        )!!
        assertEquals("ses_tag42", idOnly.sessionID)

        // Synthetic message metadata (childID) is kept as fallback when the tag has no id.
        val msg = parseMessage(
            JSONObject(
                """{"id":"m1","type":"synthetic","time":{"created":1},"metadata":{"source":"subagent","childID":"ses_meta77","agent":"reviewer","state":"completed"},"text":"<background-result kind=\"subagent\" state=\"completed\" description=\"Audit\">done</background-result>"}""",
            ),
        )
        assertEquals("ses_meta77", msg.childSessionID)
        val res = parseBackgroundResult(msg.text)!!
        assertNull(res.sessionID)
        assertEquals("ses_meta77", res.sessionID ?: msg.childSessionID)
    }

    @Test
    fun backgroundShellResultBecomesShellCardAndOtherKindsLoseRawXml() {
        val raw = """
            <background-result kind="shell" id="sh_1" state="completed" command="echo &quot;hi&quot;" exit="0">
            вывод команды
            </background-result>
        """.trimIndent()
        val res = parseBackgroundResult(raw)!!
        assertEquals("shell", res.kind)
        assertEquals("sh_1", res.id)
        assertEquals("echo \"hi\"", res.command)
        assertEquals(0, res.exit)
        assertEquals("вывод команды", res.body)
        val rows = buildChatRows(listOf(UiMessage(id = "s1", type = "synthetic", created = 1, text = raw)))
        assertTrue(rows[0] is ChatRow.ShellResultRow)
        assertTrue(buildChatRows(listOf(UiMessage(id = "s2", type = "synthetic", created = 1, text = raw)))[0] !is ChatRow.SubagentResultRow)

        val img = "<background-result kind=\"image\" id=\"image_1\" state=\"completed\">Image request finished.</background-result>"
        val rows2 = buildChatRows(listOf(UiMessage(id = "s3", type = "synthetic", created = 1, text = img)))
        assertTrue(rows2[0] is ChatRow.OtherRow)
        assertEquals("Image request finished.", (rows2[0] as ChatRow.OtherRow).msg.text)
    }

    @Test
    fun toolPartKeepsImageAttachmentsAndHidesBase64FromOutput() {
        val part = pro.opencode.mobile.data.parseToolPart(
            JSONObject(
                """{"id":"call_1","name":"read","state":{"status":"completed","input":{"path":"E:/p/s.png"},"content":[{"type":"text","text":"Image read successfully: E:/p/s.png [image/png]"},{"type":"file","uri":"data:image/jpeg;base64,AAAA"}],"metadata":{}},"time":{"created":10,"ran":11,"completed":12}}""",
            ),
        )
        assertEquals(listOf("data:image/jpeg;base64,AAAA"), part.images)
        assertTrue(part.output.contains("Image read successfully"))
        assertFalse(part.output.contains("AAAA"))
        assertTrue(part.output.contains("[файл] изображение"))
        assertEquals(listOf("data:image/jpeg;base64,AAAA"), pro.opencode.mobile.ui.toolImageSources(part))

        // A read call without embedded content still resolves the picture from its input path.
        val pathOnly = ContentPart.Tool(callId = "c2", name = "read", status = "completed", input = JSONObject("""{"path":"E:/p/photo.JPG"}"""))
        assertEquals(listOf("E:/p/photo.JPG"), pro.opencode.mobile.ui.toolImageSources(pathOnly))
        assertTrue(pro.opencode.mobile.ui.isImagePath("E:/p/a.webp"))
        assertFalse(pro.opencode.mobile.ui.isImagePath("E:/p/a.kt"))

        // Image reads are promoted inline (outside the collapsed group) and shown expanded.
        val imgMsg = UiMessage(id = "a1", type = "assistant", created = 1, content = listOf(part, pathOnly))
        val inline = pro.opencode.mobile.ui.turnImageTools(listOf(imgMsg))
        assertEquals(listOf("call_1", "c2"), inline.map { it.second.callId })
        assertTrue(pro.opencode.mobile.ui.isImageReadTool(part))
        val plain = ContentPart.Tool(callId = "c3", name = "read", status = "completed", input = JSONObject("""{"path":"E:/p/Main.kt"}"""))
        assertFalse(pro.opencode.mobile.ui.isImageReadTool(plain))
        assertTrue(pro.opencode.mobile.ui.turnGroupParts(listOf(imgMsg), true, setOf("call_1", "c2")).isEmpty())
    }

    @Test
    fun countsSubagentToolsAndThoughtsForResultCard() {
        val msgs = listOf(
            UiMessage(id = "u", type = "user", created = 1, text = "prompt"),
            UiMessage(
                id = "a1", type = "assistant", created = 2,
                content = listOf(
                    ContentPart.Reasoning("think 1"),
                    ContentPart.Tool(callId = "t1", name = "shell", status = "completed", created = 2),
                    ContentPart.Tool(callId = "t2", name = "edit", status = "completed", created = 2),
                ),
            ),
            UiMessage(
                id = "a2", type = "assistant", created = 3,
                content = listOf(
                    ContentPart.Reasoning("   "),
                    ContentPart.Text("done"),
                    ContentPart.Tool(callId = "t3", name = "read", status = "completed", created = 3),
                ),
            ),
        )
        val stats = countSubagentStats(msgs)
        assertEquals(3, stats.tools)
        assertEquals(1, stats.thoughts)
    }

    @Test
    fun activeSubagentsCollectedFromChildrenAndMessages() {
        val child = pro.opencode.mobile.data.SessionInfo(
            id = "ses_child1", title = "Fix exe", projectID = "p", parentID = "ses_parent", agent = "coder",
            model = pro.opencode.mobile.data.ModelRef("m", "localai", "low"), cost = 0.0, tokens = TokenUsage.ZERO,
            created = 1, updated = 2, archived = null, locationDir = "E:\\x", outcome = null, subpath = null,
        )
        val idleChild = child.copy(id = "ses_child2", title = "Old task", agent = "reviewer")
        val subTool = ContentPart.Tool(
            callId = "c", name = "subagent", status = "completed", created = 1,
            input = JSONObject("""{"agent":"reviewer","description":"Review docs"}"""),
            metadata = JSONObject("""{"sessionID":"ses_child3","status":"running"}"""),
        )
        val msgs = listOf(UiMessage(id = "a", type = "assistant", created = 1, content = listOf(subTool)))

        val active = collectActiveSubagents(listOf(child, idleChild), setOf("ses_child1", "ses_child3"), msgs)
        assertEquals(2, active.size)
        assertEquals("ses_child1", active[0].id)
        assertEquals("coder", active[0].agent)
        assertEquals("Fix exe", active[0].title)
        assertEquals("low", active[0].model?.variant)
        assertEquals("ses_child3", active[1].id)
        assertEquals("reviewer", active[1].agent)
        assertEquals("Review docs", active[1].title)
        assertTrue(collectActiveSubagents(listOf(child, idleChild), emptySet(), msgs).isEmpty())
    }

    @Test
    fun agentsHaveDistinctStableColors() {
        val build = agentColor("build")
        val plan = agentColor("plan")
        val orchestrator = agentColor("orchestrator")
        val coder = agentColor("coder")
        assertEquals(4, setOf(build, plan, orchestrator, coder).size)
        assertEquals(build, agentColor("BUILD"))
        assertEquals(build, agentColor(" build "))
        assertEquals(plan, agentColor("Plan"))
        assertTrue(agentColor(null) != build)
        assertTrue(agentColor("custom-agent") != agentColor("another-agent") || agentColor("custom-agent") != build)
    }

    @Test
    fun russianPluralsForToolSummary() {
        assertEquals("инструмент", pro.opencode.mobile.ui.pluralRu(1, "инструмент", "инструмента", "инструментов"))
        assertEquals("инструмента", pro.opencode.mobile.ui.pluralRu(3, "инструмент", "инструмента", "инструментов"))
        assertEquals("инструментов", pro.opencode.mobile.ui.pluralRu(5, "инструмент", "инструмента", "инструментов"))
        assertEquals("инструментов", pro.opencode.mobile.ui.pluralRu(11, "инструмент", "инструмента", "инструментов"))
        assertEquals("инструмент", pro.opencode.mobile.ui.pluralRu(21, "инструмент", "инструмента", "инструментов"))
        assertEquals("инструмента", pro.opencode.mobile.ui.pluralRu(33, "инструмент", "инструмента", "инструментов"))
    }

    @Test
    fun pairingQrParsesOpencodePairLinks() {
        val lan = parsePairQr("http://192.168.1.10:28894/auth/connect/TESTPAIRCODE01")
        assertNotNull(lan)
        assertEquals("http://192.168.1.10:28894", lan!!.baseUrl)
        assertEquals("TESTPAIRCODE01", lan.code)
        assertFalse(lan.loopbackOnly)

        val tunnel = parsePairQr("https://tunnel.example.com/auth/connect/CODE_123-abc")
        assertEquals("https://tunnel.example.com", tunnel!!.baseUrl)
        assertEquals("CODE_123-abc", tunnel.code)

        // Loopback link in QR: use the server address typed by the user instead
        val local = parsePairQr("http://127.0.0.1:28894/auth/connect/CODE12345", "192.168.1.50:28894/")
        assertEquals("http://192.168.1.50:28894", local!!.baseUrl)
        assertEquals("CODE12345", local.code)
        assertFalse(local.loopbackOnly)

        // Loopback without fallback: flag it so the UI can explain what to do
        val localOnly = parsePairQr("http://localhost:28894/auth/connect/CODE12345")
        assertTrue(localOnly!!.loopbackOnly)
        assertNotNull(localOnly.baseUrl)
    }

    @Test
    fun pairingQrSupportsOtherPayloadShapes() {
        val bare = parsePairQr("TESTPAIRCODE01", "http://10.0.2.2:28894")
        assertEquals("http://10.0.2.2:28894", bare!!.baseUrl)
        assertEquals("TESTPAIRCODE01", bare.code)

        val query = parsePairQr("http://192.168.1.10:28894/?code=PAIRCODE1")
        assertEquals("http://192.168.1.10:28894", query!!.baseUrl)
        assertEquals("PAIRCODE1", query.code)

        val custom = parsePairQr("opencode://pair?url=http%3A%2F%2F192.168.1.10%3A28894&code=PAIRCODE2")
        assertEquals("http://192.168.1.10:28894", custom!!.baseUrl)
        assertEquals("PAIRCODE2", custom.code)

        val json = parsePairQr("""{"url":"http://192.168.1.10:28894","code":"PAIRCODE3"}""")
        assertEquals("http://192.168.1.10:28894", json!!.baseUrl)
        assertEquals("PAIRCODE3", json.code)

        val withPassword = parsePairQr("""{"url":"https://example.com","password":"secret-token"}""")
        assertEquals("secret-token", withPassword!!.password)
        assertNull(withPassword.code)

        // opencode pair v2.6+ sends a JSON payload with a `urls` array instead of `url`.
        // Remote-only QR: the only address is the OpenTunnel HTTPS origin.
        val remoteJson = parsePairQr(
            """{"code":"PAIRCODE4","urls":["https://tunnel.example.com"]}"""
        )
        assertEquals("https://tunnel.example.com", remoteJson!!.baseUrl)
        assertEquals("PAIRCODE4", remoteJson.code)
        assertFalse(remoteJson.loopbackOnly)

        // Local QR with several URLs: a typed/scanned LAN fallback listed in the QR still wins
        // for speed.
        val localJson = parsePairQr(
            """{"code":"PAIRCODE5","urls":["http://192.168.1.10:28894","https://tunnel.example.com"]}""",
            "http://192.168.1.10:28894",
        )
        assertEquals("http://192.168.1.10:28894", localJson!!.baseUrl)
        assertEquals("PAIRCODE5", localJson.code)

        // A fallback not listed in the QR (a stale profile or a false-positive LAN scan hit)
        // must not shadow the QR's own remote URL.
        val bogusFallback = parsePairQr(
            """{"code":"PAIRCODE5","urls":["http://192.168.1.10:28894","https://tunnel.example.com"]}""",
            "http://192.168.1.11:28894",
        )
        assertEquals("https://tunnel.example.com", bogusFallback!!.baseUrl)
        assertEquals(
            listOf(
                "http://192.168.1.10:28894",
                "https://tunnel.example.com",
            ),
            bogusFallback.baseUrls,
        )

        // Remote-only QR scanned while the address field holds a LAN address: use the tunnel.
        val remoteFallback = parsePairQr(
            """{"code":"PAIRCODE9","urls":["https://tunnel.example.com"]}""",
            "http://192.168.1.10:28894",
        )
        assertEquals("https://tunnel.example.com", remoteFallback!!.baseUrl)
        assertEquals("PAIRCODE9", remoteFallback.code)
        assertEquals(listOf("https://tunnel.example.com"), remoteFallback.baseUrls)

        // Without a fallback, prefer public HTTPS over unreachable LAN/Tailscale candidates.
        val localNoFallback = parsePairQr(
            """{"code":"PAIRCODE6","urls":["http://198.51.100.20:28894","http://192.168.1.10:28894","https://tunnel.example.com"]}"""
        )
        assertEquals("https://tunnel.example.com", localNoFallback!!.baseUrl)

        // Without HTTPS, fall back to the first non-loopback candidate.
        val lanOnly = parsePairQr(
            """{"code":"PAIRCODE7","urls":["http://127.0.0.1:28894","http://192.168.1.20:28894"]}"""
        )
        assertEquals("http://192.168.1.20:28894", lanOnly!!.baseUrl)

        // All URLs loopback: keep the address and flag it for the UI hint.
        val loopbackJson = parsePairQr("""{"code":"PAIRCODE8","urls":["http://127.0.0.1:28894"]}""")
        assertEquals("http://127.0.0.1:28894", loopbackJson!!.baseUrl)
        assertTrue(loopbackJson.loopbackOnly)

        assertNull(parsePairQr("просто текст без кода"))
        assertNull(parsePairQr(""))
    }

    @Test
    fun localSiteAddressNormalization() {
        assertEquals("http://localhost:3000", LocalSites.normalizeAddress("localhost:3000"))
        assertEquals("http://localhost:3000", LocalSites.normalizeAddress("http://localhost:3000"))
        assertEquals("http://127.0.0.1:5173", LocalSites.normalizeAddress("5173"))
        assertEquals("http://127.0.0.1:8080/", LocalSites.normalizeAddress(":8080/"))
        assertEquals("http://192.168.1.10:28894", LocalSites.normalizeAddress("192.168.1.10:28894"))
        assertEquals("http://mydev:8080/x", LocalSites.normalizeAddress("mydev:8080/x"))
        assertEquals("http://mydev", LocalSites.normalizeAddress("mydev"))
        assertEquals("https://opencode.ai/docs", LocalSites.normalizeAddress("opencode.ai/docs"))
        assertEquals("https://example.com", LocalSites.normalizeAddress("example.com"))
        val search = LocalSites.normalizeAddress("погода на завтра")
        assertTrue(search.startsWith("https://yandex.ru/search/?text="))
        assertEquals("", LocalSites.normalizeAddress("   "))
    }

    @Test
    fun localHostsAreDetected() {
        assertTrue(LocalSites.isLocalHost("localhost"))
        assertTrue(LocalSites.isLocalHost("app.localhost"))
        assertTrue(LocalSites.isLocalHost("printer.local"))
        assertTrue(LocalSites.isLocalHost("devbox"))
        assertTrue(LocalSites.isLocalHost("127.0.0.1"))
        assertTrue(LocalSites.isLocalHost("10.1.2.3"))
        assertTrue(LocalSites.isLocalHost("192.168.56.1"))
        assertTrue(LocalSites.isLocalHost("172.20.64.1"))
        assertTrue(LocalSites.isLocalHost("169.254.1.1"))
        assertTrue(LocalSites.isLocalHost("::1"))
        assertTrue(LocalSites.isLocalHost("fd12::1"))
        assertFalse(LocalSites.isLocalHost("opencode.ai"))
        assertFalse(LocalSites.isLocalHost("8.8.8.8"))
        assertFalse(LocalSites.isLocalHost("172.32.0.1"))
        assertFalse(LocalSites.isLocalHost(""))

        assertTrue(LocalSites.shouldRelay("http://localhost:5173/app"))
        assertTrue(LocalSites.shouldRelay("http://192.168.1.50:8080/api"))
        assertFalse(LocalSites.shouldRelay("https://opencode.ai/docs"))
        assertFalse(LocalSites.shouldRelay("data:image/png;base64,AAAA"))

        // Network profile: local/private server URL = LAN (no compression), public = remote (save traffic)
        assertFalse(LocalSites.isRemoteServer("http://192.168.1.10:28894"))
        assertFalse(LocalSites.isRemoteServer("http://10.0.2.2:28894"))
        assertFalse(LocalSites.isRemoteServer("http://localhost:28894"))
        assertFalse(LocalSites.isRemoteServer("http://mydev:28894"))
        assertTrue(LocalSites.isRemoteServer("https://tunnel.example.com"))
        assertTrue(LocalSites.isRemoteServer("https://example.com:28894"))
        assertFalse(LocalSites.isRemoteServer(""))
        assertEquals("192.168.1.50:8080", LocalSites.hostLabel("http://192.168.1.50:8080/x"))
        assertEquals("opencode.ai", LocalSites.hostLabel("https://opencode.ai/docs"))
        assertEquals("localhost:3000", LocalSites.hostLabel("http://localhost:3000"))
    }

    @Test
    fun markdownStandaloneImageBecomesImageBlock() {
        val blocks = parseMarkdown("Скриншот:\n\n![экран](https://example.com/a.png)\n\nГотово")
        assertEquals(3, blocks.size)
        assertTrue(blocks[0] is MdBlock.Paragraph)
        val img = blocks[1] as MdBlock.Image
        assertEquals("экран", img.alt)
        assertEquals("https://example.com/a.png", img.url)
        assertTrue(blocks[2] is MdBlock.Paragraph)
        // data: URL with base64 payload stays one block
        val data = parseMarkdown("![x](data:image/png;base64,AAAA)")
        assertEquals("data:image/png;base64,AAAA", (data.single() as MdBlock.Image).url)
        // inline image inside a sentence is not a standalone block
        val inline = parseMarkdown("см. ![x](https://example.com/a.png) тут")
        assertTrue(inline.single() is MdBlock.Paragraph)
    }

    @Test
    fun sessionAutoApproveIsParsedFromRuleset() {
        val allow = JSONObject("""{"id":"ses_1","projectID":"p","title":"t","permissions":{"action":"*","resource":"*","effect":"allow"}}""")
        assertTrue(SessionInfo.parse(allow).autoApprove)
        val allowArray = JSONObject("""{"id":"ses_1","projectID":"p","permissions":[{"action":"*","resource":"*","effect":"allow"}]}""")
        assertTrue(SessionInfo.parse(allowArray).autoApprove)
        val ask = JSONObject("""{"id":"ses_1","projectID":"p","permissions":{"action":"*","resource":"*","effect":"ask"}}""")
        assertFalse(SessionInfo.parse(ask).autoApprove)
        val specific = JSONObject("""{"id":"ses_1","projectID":"p","permissions":{"action":"bash","resource":"*","effect":"allow"}}""")
        assertFalse(SessionInfo.parse(specific).autoApprove)
        assertFalse(SessionInfo.parse(JSONObject("""{"id":"ses_1","projectID":"p"}""")).autoApprove)
        // cache round-trip keeps the flag
        val cached = SessionInfo.parse(allow).toJson()
        assertTrue(SessionInfo.parse(cached).autoApprove)
        assertFalse(SessionInfo.parse(SessionInfo.parse(ask).toJson()).autoApprove)
    }

    @Test
    fun autoTitlePromptAndCleanup() {
        val prompt = TitleGen.buildPrompt(
            listOf("Перенеси LLamaVault на Rust", "И собери release exe"),
            listOf("Начал перенос...", "Готово, exe собран."),
        )
        assertTrue(prompt.contains("Пользователь: Перенеси LLamaVault на Rust"))
        assertTrue(prompt.contains("Пользователь (последнее): И собери release exe"))
        assertTrue(prompt.contains("Ассистент: Готово, exe собран."))
        assertTrue(prompt.endsWith("Заголовок:"))
        // only one user message -> no "(последнее)" duplicate
        val single = TitleGen.buildPrompt(listOf("Один запрос"), emptyList())
        assertFalse(single.contains("последнее"))

        assertEquals("Порт LLamaVault на Rust", TitleGen.cleanTitle("Порт LLamaVault на Rust"))
        assertEquals("Порт LLamaVault на Rust", TitleGen.cleanTitle("«Порт LLamaVault на Rust»."))
        assertEquals("Порт LLamaVault на Rust", TitleGen.cleanTitle("**Заголовок:** \"Порт LLamaVault на Rust\"\nПояснение"))
        assertEquals("Порт LLamaVault на Rust", TitleGen.cleanTitle("- Заголовок: Порт LLamaVault на Rust!"))
        assertEquals("Короткий заголовок", TitleGen.cleanTitle("\n\n  Короткий   заголовок  \n"))
        assertEquals("", TitleGen.cleanTitle("   \n«»"))
        val long = TitleGen.cleanTitle("очень длинный заголовок ".repeat(10))
        assertTrue(long.length <= 60)
        assertFalse(long.endsWith("."))
    }

    @Test
    fun composerSuggestionsForCommandsAndMentions() {
        val commands = listOf(
            CommandInfo("review", "review changes"),
            CommandInfo("init", "guided AGENTS.md setup"),
            CommandInfo("goal", "keep working until done"),
        )
        val skills = listOf(
            SkillInfo("debug-issue", "debug-issue", "Debug issues"),
            SkillInfo("opencode", "OpenCode", "Use for OpenCode questions"),
            SkillInfo("browser", "Browser", "Use the in-app browser"),
        )
        val agents = listOf(
            AgentInfo("explore", "Explore", "Explore codebase", "subagent", false, null, null),
            AgentInfo("build", "Build", "Default agent", "primary", false, null, null),
            AgentInfo("reviewer", "Reviewer", "Review changes", "subagent", false, null, null),
        )

        // "/" only at the start of the message lists commands
        val tSlash = findComposerTrigger("/re")!!
        assertEquals('/', tSlash.char)
        assertEquals(0, tSlash.start)
        assertEquals("re", tSlash.query)
        val slashItems = buildComposerSuggestions("/re", commands, skills, agents)
        assertEquals(listOf("/review"), slashItems.map { it.title })
        assertTrue(slashItems.single() is ComposerSuggestion.Command)
        assertTrue(buildComposerSuggestions("текст /re", commands, skills, agents).isEmpty())
        // all commands for a bare "/"
        assertEquals(3, buildComposerSuggestions("/", commands, skills, agents).size)
        // prefix matches first, then description matches
        val goal = buildComposerSuggestions("/o", commands, skills, agents)
        assertEquals("/goal", goal.first().title)
        assertEquals("/goal ", goal.first().insert)

        // "@" lists skills then subagents, filtered by query
        val atItems = buildComposerSuggestions("глянь @br", commands, skills, agents)
        assertEquals(listOf("@browser"), atItems.map { it.title })
        assertTrue(atItems.single() is ComposerSuggestion.Skill)
        val allAt = buildComposerSuggestions("@", commands, skills, agents)
        assertEquals(5, allAt.size) // 3 skills + 2 subagents (primary "build" excluded)
        assertTrue(allAt.take(3).all { it is ComposerSuggestion.Skill })
        assertTrue(allAt.drop(3).all { it is ComposerSuggestion.Subagent })
        assertFalse(allAt.any { it.title == "@build" })
        val sub = buildComposerSuggestions("@rev", commands, skills, agents)
        assertEquals(listOf("@reviewer"), sub.map { it.title })
        // no trigger in the middle of a word
        assertNull(findComposerTrigger("mail@example.com"))
        assertNull(findComposerTrigger("обычный текст"))

        // picking a suggestion replaces only the trigger token
        val trigger = findComposerTrigger("привет @br")!!
        assertEquals("привет @browser ", applyComposerSuggestion("привет @br", trigger, ComposerSuggestion.Skill(skills[2])))
        val tCmd = findComposerTrigger("/rev")!!
        assertEquals("/review ", applyComposerSuggestion("/rev", tCmd, ComposerSuggestion.Command(commands[0])))

        // finished tokens are detected for highlighting
        val tokens = findComposerTokens("сделай @browser и @reviewer", commands, skills, agents)
        assertEquals(listOf(ComposerTokenKind.Skill, ComposerTokenKind.Subagent), tokens.map { it.kind })
        // image markers are atomic tokens too
        val imgText = "Фото [Image 1] и [Image 2]"
        val imgTokens = findComposerTokens(imgText, commands, skills, agents)
        assertEquals(listOf(ComposerTokenKind.Image, ComposerTokenKind.Image), imgTokens.map { it.kind })
        val removedImg = wholeTokenDeletion(imgText, "Фото [Image 1 и [Image 2]", imgTokens)
        assertEquals("Фото  и [Image 2]", removedImg?.text)
        assertEquals(ComposerTokenKind.Image, removedImg?.removed?.kind)
        assertEquals("1", removedImg?.removed?.id)
        assertEquals(listOf("@browser", "@reviewer"), tokens.map { "сделай @browser и @reviewer".substring(it.start, it.end) })
        assertEquals(ComposerTokenKind.Command, findComposerTokens("/review всё", commands, skills, agents).single().kind)
        assertTrue(findComposerTokens("обычный mail@example.com", commands, skills, agents).isEmpty())

        // deleting any character inside a mention removes the whole mention
        val full = "привет @browser"
        val fullTokens = findComposerTokens(full, commands, skills, agents)
        val broken = wholeTokenDeletion(full, "привет @browse", fullTokens)
        assertEquals("привет ", broken?.text)
        assertEquals(7, broken?.cursor)
        // deleting the separator space is a normal edit
        val withSpace = "привет @browser "
        assertNull(wholeTokenDeletion(withSpace, "привет @browser", findComposerTokens(withSpace, commands, skills, agents)))
        // normal text edits are untouched
        assertNull(wholeTokenDeletion("привет", "приве", emptyList()))
    }

    @Test
    fun explorerPathsKindsAndRelativeLinks() {
        assertEquals("Design.md", ExplorerFiles.fileName("docs\\Design.md"))
        assertEquals("docs/Design.md", ExplorerFiles.normalizeRel("\\docs\\\\Design.md/"))
        assertEquals("app/src", ExplorerFiles.parentRel("app\\src\\main.kt"))
        assertEquals("", ExplorerFiles.parentRel("README.md"))
        assertNull(ExplorerFiles.parentRel(""))
        assertEquals("docs", ExplorerFiles.parentRel("docs/DESIGN.md"))

        assertEquals(ExplorerKind.HTML, ExplorerFiles.kindOf("docs/index.html"))
        assertEquals(ExplorerKind.HTML, ExplorerFiles.kindOf("page.HTM"))
        assertEquals(ExplorerKind.MARKDOWN, ExplorerFiles.kindOf("README.md"))
        assertEquals(ExplorerKind.IMAGE, ExplorerFiles.kindOf("docs/screenshots/chat.png"))
        assertEquals(ExplorerKind.CODE, ExplorerFiles.kindOf("app/Main.kt"))
        assertEquals(ExplorerKind.CODE, ExplorerFiles.kindOf("icon.svg"))
        assertEquals(ExplorerKind.CODE, ExplorerFiles.kindOf(".gitignore"))
        assertEquals(ExplorerKind.TEXT, ExplorerFiles.kindOf("notes.txt"))
        assertEquals(ExplorerKind.BINARY, ExplorerFiles.kindOf("app-debug.apk"))

        assertEquals("img/logo.png", ExplorerFiles.resolveRelative("docs/guide/page.md", "../../img/logo.png"))
        assertEquals("docs/style.css", ExplorerFiles.resolveRelative("docs/page.html", "style.css"))
        assertEquals("style.css", ExplorerFiles.resolveRelative("docs/page.html", "/style.css"))
        assertEquals("docs/a.md", ExplorerFiles.resolveRelative("docs/page.html", "./a.md#section"))
        assertNull(ExplorerFiles.resolveRelative("docs/page.html", "https://example.com/x.png"))
        assertNull(ExplorerFiles.resolveRelative("docs/page.html", "data:image/png;base64,AAAA"))

        assertEquals("text/html", ExplorerFiles.mimeForPath("a/index.html"))
        assertEquals("image/png", ExplorerFiles.mimeForPath("a/pic.png"))
        assertEquals("application/vnd.android.package-archive", ExplorerFiles.mimeForPath("dist/OCV2-release.apk"))
        assertTrue(ExplorerFiles.isProbablyText("привет, мир".toByteArray()))
        assertFalse(ExplorerFiles.isProbablyText(byteArrayOf(0x7F, 0x45, 0x4C, 0x46, 0, 0, 1)))

        val entries = parseFsEntries(JSONObject("""{"data":[{"path":"b.txt","type":"file"},{"path":"app\\","type":"directory"},{"path":"a.txt","type":"file"}]}"""))
        val sorted = ExplorerFiles.sortEntries(entries)
        assertEquals(listOf("app", "a.txt", "b.txt"), sorted.map { it.name })
        assertTrue(sorted.first().isDir)
        assertEquals("app", sorted.first().path.trimEnd('\\'))
    }

    @Test
    fun displayPluginsParseMatchAndRenderToolData() {
        val json = """
            {
              "id": "kanban",
              "name": "Kanban MCP",
              "description": "Доска задач",
              "tools": ["kanban_*", "mcp__kanban__*"],
              "server": "kanban",
              "accent": "violet",
              "icon": "kanban",
              "title": "{input.action|kanban} · {input.board|доска}",
              "subtitle": "{input.column|—}",
              "badge": "{metadata.status|ok}",
              "fields": [
                {"label": "Доска", "path": "input.board"},
                {"label": "Нет поля", "path": "input.missing"}
              ],
              "progress": {"value": "metadata.done", "total": "metadata.total", "label": "Задачи"},
              "list": {"path": "metadata.tasks", "title": "{title|name}", "subtitle": "{assignee|не назначено}", "badge": "{priority}", "state": "{status}"}
            }
        """.trimIndent()
        val plugin = AppPlugin.parse(json)!!
        assertEquals("kanban", plugin.id)
        assertEquals("Kanban MCP", plugin.name)
        assertEquals("violet", plugin.accent)

        // matching: glob patterns and server prefixes
        assertTrue(plugin.matches("kanban_list_cards"))
        assertTrue(plugin.matches("MCP__KANBAN__add_card"))
        assertTrue(plugin.matches("kanban__move"))
        assertFalse(plugin.matches("bash"))
        assertFalse(plugin.matches("not_kanban"))
        // invalid plugins are ignored
        assertNull(AppPlugin.parse("""{"id":"x"}""")) // no tools/server
        assertNull(AppPlugin.parse("не json"))
        assertEquals(emptyList<AppPlugin>(), parsePlugins("[]"))

        val tool = ContentPart.Tool(
            callId = "c1", name = "mcp__kanban__list_cards", status = "completed", created = 1, completed = 5,
            input = JSONObject("""{"action":"list","board":"Sprint 12","column":"В работе"}"""),
            metadata = JSONObject(
                """{"status":"active","done":2,"total":5,"tasks":[
                    {"title":"Починить сборку","status":"done","priority":"high","assignee":"Аня"},
                    {"title":"Написать тесты","status":"in_progress","priority":"low"},
                    "Простая строка"
                ]}""",
            ),
        )
        assertEquals("list · Sprint 12", PluginEngine.title(plugin, tool))
        assertEquals("В работе", PluginEngine.subtitle(plugin, tool))
        assertEquals("active", PluginEngine.badge(plugin, tool))
        assertEquals(listOf("Доска" to "Sprint 12"), PluginEngine.fields(plugin, tool))
        val prog = PluginEngine.progress(plugin, tool)!!
        assertEquals(2, prog.value)
        assertEquals(5, prog.total)
        assertEquals("Задачи", prog.label)
        val items = PluginEngine.listItems(plugin, tool)
        assertEquals(3, items.size)
        assertEquals("Починить сборку", items[0].title)
        assertEquals("Аня", items[0].subtitle)
        assertEquals("high", items[0].badge)
        assertEquals(PluginState.DONE, PluginEngine.stateOf(items[0].state))
        assertEquals("не назначено", items[1].subtitle)
        assertEquals(PluginState.ACTIVE, PluginEngine.stateOf(items[1].state))
        assertEquals("Простая строка", items[2].title)

        assertEquals(PluginState.ERROR, PluginEngine.stateOf("blocked"))
        assertEquals(PluginState.NEUTRAL, PluginEngine.stateOf(""))

        // cache round-trip keeps the plugin
        val cached = listOf(plugin).pluginsToJson()
        val restored = parsePlugins(cached).single()
        assertEquals(plugin.id, restored.id)
        assertEquals(plugin.listPath, restored.listPath)
        assertEquals(plugin.tools, restored.tools)
        // glob helper
        assertTrue(globMatches("gost_*", "gost_docs_build"))
        assertFalse(globMatches("gost_?", "gost_docs_build"))
    }

    @Test
    fun kanbanTestPluginRendersRealToolShapes() {
        assertEquals(1, TestPlugins.ALL.size)
        val kanban = AppPlugin.parse(TestPlugins.KANBAN) ?: error("invalid test plugin")
        assertEquals("kanban", kanban.id)
        assertEquals(listOf("kanban"), TestPlugins.IDS)
        assertNotNull(kanban.sample)
        // matches every kanban tool (plain and mcp__kanban__ names), nothing else
        listOf("kanban_list_tasks", "kanban_finish_task", "kanban_create_tasks", "mcp__kanban__agents").forEach {
            assertTrue(it, kanban.matches(it))
        }
        assertFalse(kanban.matches("shell"))
        // sample survives a cache round-trip
        assertNotNull(AppPlugin.parse(kanban.toJson().toString())!!.sample)

        fun tool(name: String, input: String, output: String, metadata: String = "{}") = ContentPart.Tool(
            callId = "c_$name", name = name, status = "completed", created = 1, completed = 2,
            input = JSONObject(input), metadata = JSONObject(metadata), output = output,
        )

        // kanban_list_tasks: query becomes the title
        val listTool = tool("kanban_list_tasks", """{"q":"оптимизация Бьякуган FPS"}""", "# Tasks (0)")
        assertEquals("оптимизация Бьякуган FPS", PluginEngine.title(kanban, listTool))
        assertEquals("ok", PluginEngine.badge(kanban, listTool))
        assertEquals(listOf("Запрос" to "оптимизация Бьякуган FPS"), PluginEngine.fields(kanban, listTool))

        // kanban_get_project_meta: title/subtitle/list from the JSON output
        val metaTool = PluginEngine.sampleTool(kanban)!!
        assertEquals("kanban_get_project_meta", metaTool.name)
        assertEquals("NarutoMod Addon", PluginEngine.title(kanban, metaTool))
        assertEquals("Главная", PluginEngine.subtitle(kanban, metaTool))
        assertEquals("ok", PluginEngine.badge(kanban, metaTool))
        val boards = PluginEngine.listItems(kanban, metaTool)
        assertEquals(3, boards.size)
        assertEquals("Главная", boards[0].title)
        assertEquals(PluginState.NEUTRAL, PluginEngine.stateOf(boards[0].state))

        // kanban_create_tasks: first task title, created list from JSON output
        val createTool = tool(
            "kanban_create_tasks",
            """{"agent_id":"lead","board":40,"tasks":[{"title":"Оптимизация Бьякугана (FPS 180 → 90-120)"}]}""",
            """{"ok":true,"created":[{"id":820,"title":"Оптимизация Бьякугана (FPS 180 → 90-120)","status":"created"},{"id":821,"title":"Кэш строк оверлея","status":"created"}]}""",
        )
        assertEquals("Оптимизация Бьякугана (FPS 180 → 90-120)", PluginEngine.title(kanban, createTool))
        assertEquals("lead", PluginEngine.subtitle(kanban, createTool))
        val created = PluginEngine.listItems(kanban, createTool)
        assertEquals(2, created.size)
        assertEquals("820", created[0].badge)
        assertEquals(PluginState.NEUTRAL, PluginEngine.stateOf(created[0].state))
        assertTrue(PluginEngine.fields(kanban, createTool).contains("Агент" to "lead"))

        // kanban_finish_task: task id title, agent subtitle, progress + criteria list from JSON
        val finishTool = tool(
            "kanban_finish_task",
            """{"agent_id":"lead","task_id":820,"summary":"Убран debug-probe"}""",
            """{"ok":true,"status":"recorded_and_moved","task_id":820,"criteria":{"done":8,"total":8},"criteria_checked":[{"index":1,"status":"checked","criteria_done":1,"criteria_total":8},{"index":2,"status":"pending","criteria_done":2,"criteria_total":8}]}""",
        )
        assertEquals("820", PluginEngine.title(kanban, finishTool))
        assertEquals("lead", PluginEngine.subtitle(kanban, finishTool))
        assertEquals("ok", PluginEngine.badge(kanban, finishTool))
        val prog = PluginEngine.progress(kanban, finishTool)!!
        assertEquals(8, prog.value)
        assertEquals(8, prog.total)
        // criteria items have no name/title -> skipped by the list title template
        assertTrue(PluginEngine.listItems(kanban, finishTool).isEmpty())

        // kanban_agents: list with online state and agent_id badge
        val agentsTool = tool(
            "kanban_agents",
            """{"action":"list"}""",
            """{"ok":true,"agents":[{"agent_id":"lead","name":"DeepSeek V4.1 Flash 1214 (Orchestrator)","role":"lead","online":true,"open_tasks":123},{"agent_id":"qwen-coder","name":"Qwen 4 35A3B","role":"worker","online":false,"open_tasks":193}]}""",
        )
        assertEquals("list", PluginEngine.title(kanban, agentsTool))
        assertEquals("list", PluginEngine.badge(kanban, agentsTool))
        val agents = PluginEngine.listItems(kanban, agentsTool)
        assertEquals(2, agents.size)
        assertEquals("DeepSeek V4.1 Flash 1214 (Orchestrator)", agents[0].title)
        assertEquals("lead", agents[0].subtitle)
        assertEquals("lead", agents[0].badge)
        assertEquals(PluginState.DONE, PluginEngine.stateOf(agents[0].state))
        assertEquals(PluginState.NEUTRAL, PluginEngine.stateOf(agents[1].state))

        // kanban_notes: action title, folder path subtitle
        val notesTool = tool(
            "kanban_notes",
            """{"action":"update","note":"Производительность (FPS)"}""",
            """{"ok":true,"updated":{"id":97,"slug":"обзор-бьякуган","folder_path":"Системы/Клиент"}}""",
        )
        assertEquals("update", PluginEngine.title(kanban, notesTool))
        assertEquals("Системы/Клиент", PluginEngine.subtitle(kanban, notesTool))
        assertEquals("update", PluginEngine.badge(kanban, notesTool))

        // kanban_code: query title, find badge
        val codeTool = tool("kanban_code", """{"action":"find","query":"silhouette chakra glow"}""", "# Files for: silhouette")
        assertEquals("silhouette chakra glow", PluginEngine.title(kanban, codeTool))
        assertEquals("find", PluginEngine.badge(kanban, codeTool))
        assertEquals(listOf("Поиск" to "silhouette chakra glow"), PluginEngine.fields(kanban, codeTool))
    }

    @Test
    fun pluginPickHonoursPriorityAndExclude() {
        val low = AppPlugin.parse("""{"id":"a-low","name":"Low","tools":["kanban_*"],"priority":1}""")!!
        val high = AppPlugin.parse("""{"id":"b-high","name":"High","tools":["kanban_*"],"priority":5}""")!!
        val excluded = AppPlugin.parse("""{"id":"c-excl","name":"Excl","tools":["kanban_*"],"priority":9,"exclude":["kanban_delete_*"]}""")!!
        val plain = AppPlugin.parse("""{"id":"d-plain","name":"Plain","server":"kanban"}""")!!
        assertEquals("c-excl", PluginEngine.pick(listOf(low, high, excluded, plain), "kanban_list_cards")?.id)
        // the top-priority plugin excludes destructive tools -> next matching plugin renders them
        assertEquals("b-high", PluginEngine.pick(listOf(low, high, excluded, plain), "kanban_delete_card")?.id)
        assertEquals("b-high", PluginEngine.pick(listOf(low, high), "kanban_x")?.id)
        assertEquals("a-low", PluginEngine.pick(listOf(low, low.copy(id = "b-tie")), "kanban_x")?.id)
        assertNull(PluginEngine.pick(listOf(low, plain), "other_tool"))
        // priority/exclude survive a JSON round-trip
        val restored = AppPlugin.parse(excluded.toJson().toString())!!
        assertEquals(9, restored.priority)
        assertEquals(listOf("kanban_delete_*"), restored.exclude)
        // non-matching exclusion keeps the plugin active
        assertTrue(excluded.matches("kanban_list_cards"))
        assertFalse(excluded.matches("kanban_delete_card"))
    }

    @Test
    fun pluginListParsesTopLevelOutputArray() {
        val plugin = AppPlugin.parse(
            """{"id":"kie-test","name":"KIE","tools":["kie_*"],
                "list":{"path":"output|output.urls","title":"{model|title}","subtitle":"{provider|pricingDesc|}"}}"""
        )!!
        val models = ContentPart.Tool(
            callId = "k1", name = "kie_list_models", status = "completed", created = 1, completed = 2,
            output = """[{"model":"google/nano-banana-3","provider":"Google","pricingDesc":"8 credits"}]""",
        )
        val items = PluginEngine.listItems(plugin, models)
        assertEquals(1, items.size)
        assertEquals("google/nano-banana-3", items[0].title)
        assertEquals("Google", items[0].subtitle)

        val task = ContentPart.Tool(
            callId = "k2", name = "kie_task_status", status = "completed", created = 1, completed = 2,
            output = """{"taskId":"t1","state":"success","urls":["https://example.com/a.png"]}""",
        )
        val urls = PluginEngine.listItems(plugin, task)
        assertEquals(1, urls.size)
        assertEquals("https://example.com/a.png", urls[0].title)
    }

    @Test
    fun pluginToolsAreShownInlineOutsideTurnGroup() {
        val boardPlugin = AppPlugin.parse(TestPlugins.KANBAN)!!
        val kanbanTool = ContentPart.Tool(
            callId = "k1", name = "kanban_list_tasks", status = "completed", created = 1, completed = 2,
            input = JSONObject("""{"action":"list","board":"Sprint 12"}"""),
            metadata = JSONObject("""{"done":1,"total":2,"tasks":[]}"""),
        )
        val shell = ContentPart.Tool(callId = "s1", name = "shell", status = "completed", created = 1, completed = 2)
        val turn = listOf(UiMessage(id = "a", type = "assistant", created = 1, content = listOf(kanbanTool, shell, ContentPart.Text("Готово"))))
        val plugins = listOf(boardPlugin)
        val inline = turnPluginTools(turn, plugins)
        assertEquals(listOf("k1"), inline.map { it.second.callId })
        val ids = setOf("k1")
        // the plugin tool leaves the collapsible group; regular tools stay there
        val parts = turnGroupParts(turn, showReasoning = true, inlineToolIds = ids)
        assertEquals(listOf("s1"), parts.mapNotNull { (it.second as? ContentPart.Tool)?.callId })
        assertEquals(listOf("Готово"), turnVisibleTexts(turn, showReasoning = true, inlineToolIds = ids))
        // a turn with only a plugin tool and final text has no group line at all
        val onlyPlugin = listOf(UiMessage(id = "a", type = "assistant", created = 1, content = listOf(kanbanTool, ContentPart.Text("Готово"))))
        assertTrue(turnGroupParts(onlyPlugin, true, ids).isEmpty())
        assertEquals(listOf("Готово"), turnVisibleTexts(onlyPlugin, true, ids))
        // without enabled plugins the tool stays inside the regular group
        assertTrue(turnPluginTools(turn, emptyList()).isEmpty())
        assertEquals(setOf("k1", "s1"), turnGroupParts(turn, false).mapNotNull { (it.second as? ContentPart.Tool)?.callId }.toSet())
    }

    @Test
    fun formattingHelpers() {
        assertEquals("1.2K", formatTokens(1234))
        assertEquals("1.5M", formatTokens(1_500_000))
        assertEquals("2.4B", formatTokens(2_400_000_000))
        assertEquals("2.5B", formatTokens(2_472_700_000))
        assertEquals("—", formatCost(0.0))
        assertEquals("$0.0012", formatCost(0.0012))
        assertEquals("$0.01", formatCost(0.012))
        val now = 1_800_000_000_000L
        assertEquals("только что", formatRelativeTime(now - 10_000, now))
        assertEquals("5 мин назад", formatRelativeTime(now - 5 * 60_000, now))
        assertEquals("2 ч назад", formatRelativeTime(now - 2 * 3_600_000, now))
        assertEquals("вчера", formatRelativeTime(now - 26 * 3_600_000, now))
        // ledger gutter: HH:mm for today, compact date otherwise
        assertEquals(5, formatLedgerTime(now - 60_000, now).length)
        assertEquals("вчера", formatLedgerTime(now - 26 * 3_600_000, now))
        val olderDate = formatLedgerTime(now - 10 * 86_400_000L, now)
        assertTrue(Regex("\\d{2}\\.\\d{2}(\\.\\d{2})?").matches(olderDate))
    }

    @Test
    fun extraParsersFormsInboxPermissions() {
        // agent form with typed fields, options and defaults
        val form = pro.opencode.mobile.data.parseFormInfo(
            JSONObject(
                """{"id":"f1","sessionID":"s1","title":"Выбери план","fields":[
                    {"key":"plan","type":"string","title":"План","required":true,"custom":true,"options":[{"value":"fast","label":"Быстро"},{"value":"full","label":"Полностью","description":"больше шагов"}]},
                    {"key":"targets","type":"multiselect","title":"Цели","custom":true,"default":["web"],"options":[{"value":"web","label":"Web"},{"value":"android","label":"Android"}]},
                    {"key":"dry","type":"boolean","title":"Без записи","default":true},
                    {"key":"name","type":"string","title":"Имя","placeholder":"как вас звать"},
                    {"key":"secret","type":"string","title":"Скрытое","hidden":true}
                ]}""",
            ),
        )
        assertEquals("f1", form.id)
        assertEquals(5, form.fields.size)
        val plan = form.fields[0]
        assertTrue(plan.required)
        assertEquals(listOf("fast", "full"), plan.options.map { it.value })
        assertEquals("больше шагов", plan.options[1].description)
        assertTrue(plan.custom)
        assertEquals(listOf("web"), form.fields[1].defaultList)
        assertTrue(form.fields[1].custom)
        assertTrue(form.fields[2].defaultBool)
        assertEquals("как вас звать", form.fields[3].placeholder)
        assertTrue(form.fields[4].hidden)
        val forms = pro.opencode.mobile.data.parseForms(JSONObject("""{"data":[{"id":"f2","sessionID":"s2","title":"","fields":[]}]}"""))
        assertEquals("Вопрос агента", forms.single().title)

        // inbox queue: user payload keeps delivery mode and text; others fall back to type
        val inbox = pro.opencode.mobile.data.parseInbox(
            JSONObject(
                """{"data":[
                    {"id":"i1","type":"user","delivery":"queue","time":{"created":100},"payload":{"text":"сделай позже"}},
                    {"id":"i2","type":"synthetic","delivery":"steer","time":{"created":200},"payload":{"summary":"заметка"}},
                    {"id":"i3","type":"compaction","delivery":"steer","time":{"created":300},"payload":{}}
                ]}""",
            ),
        )
        assertEquals(3, inbox.size)
        assertEquals("сделай позже", inbox[0].text)
        assertEquals("queue", inbox[0].delivery)
        assertEquals(100L, inbox[0].created)
        assertEquals("заметка", inbox[1].text)
        assertEquals("compaction", inbox[2].text)

        // saved "always allow" rules
        val saved = pro.opencode.mobile.data.parseSavedPermissions(
            JSONObject("""{"data":[{"id":"p1","projectID":"proj","action":"bash","resource":"git *","time":{"created":5}}]}"""),
        )
        assertEquals("bash", saved.single().action)
        assertEquals("git *", saved.single().resource)
    }

    @Test
    fun extraParsersVcsDiffsAutomations() {
        val status = pro.opencode.mobile.data.parseVcsStatus(
            JSONObject("""{"data":[{"file":"a.kt","status":"modified","additions":3,"deletions":1}]}"""),
        )
        assertEquals("a.kt", status.single().file)
        assertEquals(3, status.single().additions)
        val diffs = pro.opencode.mobile.data.parseFileDiffs(JSONObject("""{"data":[{"file":"a.kt","patch":"@@","additions":1,"deletions":0,"status":"added"}]}"""))
        assertEquals("@@", diffs.single().patch)
        assertEquals("added", diffs.single().status)
        val branch = pro.opencode.mobile.data.parseVcsBranch(JSONObject("""{"data":{"current":"main","default":"master"}}"""))
        assertEquals("main", branch.current)
        assertEquals("master", branch.default)

        val autos = pro.opencode.mobile.data.parseAutomations(
            JSONObject(
                """{"data":[
                    {"id":"a1","name":"Утренний отчёт","status":"active","directory":"E:/p","trigger":{"type":"every","every":"1h"},"runCount":4,"running":true,"lastOutcome":{"type":"success"}},
                    {"id":"a2","name":"Cron","status":"paused","trigger":{"type":"cron","cron":"0 9 * * *"}},
                    {"id":"a3","name":"Событие","status":"done","trigger":{"type":"event","server":"web","event":"push"}}
                ]}""",
            ),
        )
        assertEquals(3, autos.size)
        assertEquals("каждые 1h", autos[0].triggerText)
        assertEquals(4, autos[0].runCount)
        assertTrue(autos[0].running)
        assertEquals("success", autos[0].lastOutcome)
        assertEquals("cron 0 9 * * *", autos[1].triggerText)
        assertEquals(null, autos[1].nextDueAt)
        assertEquals("событие web/push", autos[2].triggerText)
    }

    @Test
    fun pluginSupportsSeveralListsWithHeadings() {
        val plugin = AppPlugin.parse(
            """{
                "id":"issues","name":"Issues","tools":["jira_*"],
                "lists":[
                    {"path":"output.bugs","title":"{key|id}","subtitle":"{summary|}","state":"{status|}","heading":"Баги"},
                    {"path":"output.features|output.items","title":"{title|name}","heading":"Фичи"}
                ]
            }""",
        )!!
        assertEquals(2, plugin.lists.size)
        assertEquals("output.bugs", plugin.listPath)
        val tool = ContentPart.Tool(
            callId = "c1",
            name = "jira_search",
            status = "completed",
            created = 1,
            output = """{"bugs":[{"key":"BUG-1","summary":"Падает","status":"open"},{"id":"BUG-2"}],"features":[{"name":"Тёмная тема"}]}""",
        )
        assertEquals("jira_search", PluginEngine.title(plugin, tool))
        val lists = PluginEngine.allLists(plugin, tool)
        assertEquals(2, lists.size)
        assertEquals("Баги", lists[0].first)
        assertEquals(listOf("BUG-1", "BUG-2"), lists[0].second.map { it.title })
        assertEquals("Падает", lists[0].second[0].subtitle)
        assertEquals("open", lists[0].second[0].state)
        assertEquals("Фичи", lists[1].first)
        assertEquals(listOf("Тёмная тема"), lists[1].second.map { it.title })
        // round-trip keeps all list sections
        val restored = AppPlugin.parse(plugin.toJson().toString())!!
        assertEquals(2, restored.lists.size)
        assertEquals("Фичи", restored.lists[1].heading)
        // single legacy `list` still works
        val legacy = AppPlugin.parse("""{"id":"one","tools":["x_*"],"list":{"path":"output.items","title":"{name}"}}""")!!
        assertEquals(1, legacy.lists.size)
        assertEquals("{name}", legacy.lists.single().title)
        assertEquals("output.items", legacy.listPath)
    }

    @Test
    fun ansiTerminalBasics() {
        val t = AnsiTerminal(cols = 20, rows = 4)
        t.feed("hello\r\nworld")
        assertEquals("hello\nworld", t.render())
        // cursor position overwrites the first line, backspace erases one char
        t.feed("\u001b[1;1HHE")
        assertEquals("HEllo\nworld", t.render())
        t.feed("\bX")
        assertEquals("HXllo\nworld", t.render())
        // move to row 2 col 1, clear the line, write
        t.feed("\u001b[2;1H\u001b[Knew")
        assertEquals("HXllo\nnew", t.render())
        // scroll when moving past the last row
        t.feed("\u001b[4;1Hr4\r\nr5")
        assertEquals("new\n\nr4\nr5", t.render())
        // OSC title is ignored, SGR colors are ignored
        t.feed("\u001b]0;title\u0007\u001b[91m!\u001b[m")
        assertEquals("new\n\nr4\nr5!", t.render())
        t.clear()
        assertEquals("", t.render())
    }

    @Test
    fun extraParsersProvidersIntegrationsBlobsPty() {
        val providers = pro.opencode.mobile.data.parseProviders(
            JSONObject("""{"data":[{"id":"opencode-go","name":"OpenCode Go","activation":"enabled","integrationID":"opencode"},{"id":"deepseek","name":"","activation":"auto"}]}"""),
        )
        assertEquals(2, providers.size)
        assertEquals("OpenCode Go", providers[0].name)
        assertEquals("opencode", providers[0].integrationID)
        assertEquals("deepseek", providers[1].name)
        assertEquals("auto", providers[1].activation)

        val integrations = pro.opencode.mobile.data.parseIntegrations(
            JSONObject(
                """{"data":[
                    {"id":"openai","name":"OpenAI","methods":[{"type":"key"}],"connections":[{"id":"c1"}]},
                    {"id":"anthropic","name":"Anthropic","methods":[{"type":"key"},{"type":"env"}],"connections":[],"experimental":{"status":{"status":"needs_auth","message":"Введите ключ"}}},
                    {"id":"local","name":"Local","methods":[],"connections":[]}
                ]}""",
            ),
        )
        assertEquals(3, integrations.size)
        assertTrue(integrations[0].connected)
        assertEquals(1, integrations[0].connectionCount)
        assertTrue(integrations[1].needsAuth)
        assertEquals("Введите ключ", integrations[1].statusMessage)
        assertEquals(listOf("key", "env"), integrations[1].methods)
        assertFalse(integrations[2].connected)

        val blobs = pro.opencode.mobile.data.parseBlobs(
            JSONObject("""{"data":[{"type":"image","id":"b1","mime":"image/png","bytes":1234,"name":"shot.png","sessionID":"s1","time":{"created":10,"updated":10}},{"type":"file","id":"b2","mime":"text/plain","bytes":5,"time":{"created":20,"updated":20}}]}"""),
        )
        assertEquals(2, blobs.size)
        assertEquals("shot.png", blobs[0].name)
        assertEquals(1234L, blobs[0].bytes)
        assertNull(blobs[1].name)

        val pty = pro.opencode.mobile.data.parsePty(
            JSONObject("""{"location":{"directory":"E:/p"},"data":{"id":"pty_1","title":"Терминал","command":"powershell.exe","status":"running","cwd":"E:/p"}}"""),
        )
        assertNotNull(pty)
        assertEquals("pty_1", pty!!.id)
        assertEquals("powershell.exe", pty.command)
        assertEquals("running", pty.status)
    }

    @Test
    fun worktreeParsers() {
        val list = pro.opencode.mobile.data.parseWorktrees(
            """[{"directory":"E:/p/.worktrees/feat","strategy":"git"},{"directory":"E:/p/.worktrees/fix"}]""",
        )
        assertEquals(2, list.size)
        assertEquals("E:/p/.worktrees/feat", list[0].directory)
        assertEquals("git", list[0].strategy)
        assertEquals("", list[1].strategy)
        // tolerate a wrapped response and plain string entries
        val wrapped = pro.opencode.mobile.data.parseWorktrees("""{"data":["E:/p/wt1"]}""")
        assertEquals(listOf("E:/p/wt1"), wrapped.map { it.directory })
        assertEquals("E:/p/wt2", pro.opencode.mobile.data.parseWorktreeCreated("""{"directory":"E:/p/wt2"}"""))
        assertEquals("E:/p/wt3", pro.opencode.mobile.data.parseWorktreeCreated("""{"data":{"directory":"E:/p/wt3"}}"""))
        assertTrue(pro.opencode.mobile.data.parseWorktrees("not json").isEmpty())
    }

    @Test
    fun serverProfilesRoundTrip() {
        val list = listOf(
            pro.opencode.mobile.data.ServerProfile("p1", "Дом", "http://192.168.1.5:4096", "secret1"),
            pro.opencode.mobile.data.ServerProfile("p2", "Туннель", "https://x.example", "secret2"),
        )
        val raw = pro.opencode.mobile.data.profilesToJson(list)
        val back = pro.opencode.mobile.data.parseProfiles(raw)
        assertEquals(list, back)
        assertTrue(pro.opencode.mobile.data.parseProfiles("not json").isEmpty())
        assertTrue(pro.opencode.mobile.data.parseProfiles(null).isEmpty())
        val bad = pro.opencode.mobile.data.parseProfiles("""[{"id":"a","name":"No URL","url":"","password":"x"}]""")
        assertTrue(bad.isEmpty())
    }

    @Test
    fun pluginHubSourcesAndCatalogHelpers() {
        // Default source is the project's own GitHub repo (plugins/ folder on the default branch).
        val defaults = defaultPluginSources()
        assertEquals(1, defaults.size)
        assertEquals(OFFICIAL_SOURCE_URL, defaults[0].url)
        assertEquals(
            PluginSourceRef.GitHubDir("StandarterDF", "OCV2", null, "plugins"),
            resolvePluginSource("https://github.com/StandarterDF/OCV2"),
        )
        assertEquals(
            PluginSourceRef.GitHubDir("user", "repo", "dev", "plugins"),
            resolvePluginSource("https://github.com/user/repo/tree/dev/plugins"),
        )
        assertEquals(
            PluginSourceRef.GitHubDir("user", "repo", "main", "plugins"),
            resolvePluginSource("https://github.com/user/repo/tree/main/"),
        )
        assertEquals(
            PluginSourceRef.GitHubDir("user", "repo", null, "plugins"),
            resolvePluginSource("github.com/user/repo"),
        )
        assertEquals(
            PluginSourceRef.Direct("https://raw.githubusercontent.com/user/repo/main/plugins/x.json"),
            resolvePluginSource("https://github.com/user/repo/blob/main/plugins/x.json"),
        )
        assertEquals(
            PluginSourceRef.GitHubDir("o", "r", "v1", "plugins/sub"),
            resolvePluginSource("https://api.github.com/repos/o/r/contents/plugins/sub?ref=v1"),
        )
        assertEquals(
            PluginSourceRef.Direct("https://example.com/plugins/x.json"),
            resolvePluginSource("https://example.com/plugins/x.json"),
        )
        assertEquals("https://example.com/x.json", normalizePluginSourceUrl("example.com/x.json/"))
        assertNull(resolvePluginSource(""))
        assertNull(resolvePluginSource("not a url"))
        assertEquals("repo", defaultSourceName("https://github.com/user/repo"))
        assertEquals("x", defaultSourceName("https://example.com/plugins/x.json"))

        // CDN mirror URLs for raw GitHub files (fallback when raw.githubusercontent is blocked).
        assertEquals(
            "https://cdn.jsdelivr.net/gh/user/repo@main/plugins/x.json",
            jsDelivrGithubRawUrl("user", "repo", "main", "plugins/x.json"),
        )
        assertEquals(
            "https://cdn.jsdelivr.net/gh/user/repo@dev/plugins/x.json",
            jsDelivrGithubRawUrl("https://raw.githubusercontent.com/user/repo/dev/plugins/x.json"),
        )
        assertNull(jsDelivrGithubRawUrl("https://example.com/plugins/x.json"))

        // Sources and aliases round-trip through JSON.
        val sources = listOf(
            PluginSource("official", "OC V2", OFFICIAL_SOURCE_URL),
            PluginSource("src-2", "Gita MCP", "https://github.com/someone/gita-plugins"),
        )
        assertEquals(sources, parsePluginSources(pluginSourcesToJson(sources)))
        assertTrue(parsePluginSources("not json").isEmpty())
        val aliases = mapOf("deepseek-search" to "Поиск DeepSeek", "gost-docs" to "ГОСТ")
        assertEquals(aliases, parsePluginAliases(pluginAliasesToJson(aliases)))
        assertTrue(parsePluginAliases(null).isEmpty())

        // Alias is written into the plugin's `name` on install; empty alias keeps the JSON as is.
        val raw = """{"id":"x","name":"Old","tools":["x_*"]}"""
        assertEquals("Old", JSONObject(applyPluginAlias(raw, "")).getString("name"))
        val aliased = JSONObject(applyPluginAlias(raw, "Моё имя"))
        assertEquals("Моё имя", aliased.getString("name"))
        assertEquals("x", aliased.getString("id"))

        // Catalog filter matches alias, description, server and source; respects the source filter.
        val p1 = AppPlugin.parse(JSONObject("""{"id":"deepseek-search","name":"DeepSeek Search","description":"Веб-поиск","server":"deepseek-search","tools":["deepseek_*"]}"""))!!
        val p2 = AppPlugin.parse(JSONObject("""{"id":"gost-docs","name":"ГОСТ-документы","description":"Сборка DOCX","server":"gost-docs","tools":["gost_*"]}"""))!!
        val items = listOf(
            CatalogPlugin(p1, "{}", "deepseek-search.json", "", "official", "OC V2"),
            CatalogPlugin(p2, "{}", "gost-docs.json", "", "src-2", "Gita"),
        )
        assertEquals(2, filterCatalogPlugins(items, "", null).size)
        assertEquals(listOf("deepseek-search"), filterCatalogPlugins(items, "веб поиск", null).map { it.plugin.id })
        assertEquals(listOf("deepseek-search"), filterCatalogPlugins(items, "поиск deepseek", null, mapOf("deepseek-search" to "Поиск DeepSeek")).map { it.plugin.id })
        assertEquals(listOf("gost-docs"), filterCatalogPlugins(items, "gita", null).map { it.plugin.id })
        assertEquals(listOf("gost-docs"), filterCatalogPlugins(items, "", "src-2").map { it.plugin.id })
        assertTrue(filterCatalogPlugins(items, "нет такого", null).isEmpty())
        assertTrue(pro.opencode.mobile.data.jsonEquivalent(JSONObject("""{"a":1,"b":[1,2]}"""), JSONObject("""{"b":[1,2],"a":1}""")))
        assertFalse(pro.opencode.mobile.data.jsonEquivalent(JSONObject("""{"a":1}"""), JSONObject("""{"a":2}""")))
    }

    @Test
    fun overviewShowsOnlySessionsWithUnreadReplyAndBuildsPreview() {
        val now = 1_000_000_000_000L
        val hour = 3_600_000L
        fun session(
            id: String,
            updated: Long,
            idle: Long? = null,
            viewed: Long? = null,
            parent: String? = null,
            archived: Long? = null,
        ) = SessionInfo.parse(JSONObject().apply {
            put("id", id)
            put("title", id)
            put("time", JSONObject().apply {
                put("updated", updated)
                if (idle != null) put("idle", idle)
                if (viewed != null) put("viewed", viewed)
                if (archived != null) put("archived", archived)
            })
            if (parent != null) put("parentID", parent)
        })
        val list = listOf(
            session("read", now - hour, idle = now - hour, viewed = now - hour),
            session("unread-old", now - 10 * 60_000L, idle = now - 10 * 60_000L),
            session("unread-new", now - 5 * 60_000L, idle = now - 5 * 60_000L, viewed = now - 2 * hour),
            session("running-no-idle", now, idle = null, viewed = null),
            session("child", now - 3 * 60_000L, idle = now - 3 * 60_000L, parent = "unread-new"),
            session("archived", now - 2 * 60_000L, idle = now - 2 * 60_000L, archived = now - 60_000L),
        )
        val unread = unreadOverviewSessions(list, setOf("unread-old"))
        assertEquals(listOf("unread-new", "unread-old"), unread.map { it.id })
        assertTrue(unread.all { it.hasUnreadReply })
        assertTrue(list.first { it.id == "read" }.hasUnreadReply.not())
        // Very old unread replies still stay until viewed (no time-window duplication).
        val old = session("old-unread", now - 100 * hour, idle = now - 100 * hour)
        assertEquals(listOf("old-unread"), unreadOverviewSessions(listOf(old)).map { it.id })
        // `idle` / `viewed` survive the local cache serialization.
        val round = SessionInfo.parse(unread.first().toJson())
        assertEquals(unread.first().idle, round.idle)
        assertEquals(unread.first().viewed, round.viewed)
        assertTrue(round.hasUnreadReply)

        // Preview prefers the newest readable assistant text, skipping tool-only steps.
        val raw = listOf(
            JSONObject("""{"type":"assistant","content":[{"type":"tool","name":"edit","state":{"status":"completed"}}]}"""),
            JSONObject("""{"type":"assistant","content":[{"type":"reasoning","text":"думаю"},{"type":"text","text":"**Готово**: [файл](https://x)\n\nвторая строка"}]}"""),
            JSONObject("""{"type":"user","text":"старый вопрос"}"""),
        )
        assertEquals("Готово: файл вторая строка", overviewPreviewFromRaw(raw))
        // User text is used while the agent has not produced an answer yet.
        assertEquals(
            "Новый вопрос",
            overviewPreviewFromRaw(listOf(JSONObject("""{"type":"user","text":"Новый вопрос"}"""))),
        )
        // Background results and system rows are never previews.
        assertEquals("", overviewPreviewFromRaw(listOf(JSONObject("""{"type":"user","text":"<background-result kind=\"subagent\">ok</background-result>"}"""))))
        assertEquals("", cleanOverviewPreview("  \n  "))
        assertEquals("сейчас", formatShortRelativeTime(now - 10_000L, now))
        assertEquals("5 мин", formatShortRelativeTime(now - 5 * 60_000L, now))
        assertEquals("3 ч", formatShortRelativeTime(now - 3 * hour, now))
    }

    @Test
    fun autoArchivePicksOnlyStaleUnpinnedIdleRootSessions() {
        val day = 24 * 3_600_000L
        val now = 1_000_000_000_000L
        fun session(id: String, updated: Long, archived: Long? = null, parent: String? = null) =
            SessionInfo.parse(JSONObject().apply {
                put("id", id)
                put("title", id)
                put("time", JSONObject().apply {
                    put("updated", updated)
                    if (archived != null) put("archived", archived)
                })
                if (parent != null) put("parentID", parent)
            })
        val list = listOf(
            session("stale", now - 4 * day),
            session("fresh", now - 2 * day),
            session("pinned", now - 10 * day),
            session("running", now - 10 * day),
            session("archived", now - 10 * day, archived = now - day),
            session("child", now - 10 * day, parent = "fresh"),
            session("current", now - 10 * day),
        )
        val picked = sessionsToAutoArchive(
            sessions = list,
            pinnedIds = setOf("pinned"),
            activeIds = setOf("running"),
            now = now,
            days = 3,
            keepSessionId = "current",
        )
        assertEquals(listOf("stale"), picked.map { it.id })
        assertTrue(sessionsToAutoArchive(list, now = now, days = 0).isEmpty())
        // A 7-day threshold leaves the 4-day-old session alone.
        assertTrue(sessionsToAutoArchive(listOf(session("stale", now - 4 * day)), now = now, days = 7).isEmpty())
    }

    @Test
    fun activeRootSessionsIncludesParentsOfRunningSubagents() {
        val parents = mapOf("child" to "root", "grandchild" to "child")
        assertEquals(
            setOf("root", "other"),
            activeRootSessions(setOf("child", "grandchild", "other"), parents),
        )
        // Unknown active ids still count as roots; empty parent values are ignored.
        assertEquals(setOf("root"), activeRootSessions(setOf("root"), mapOf("root" to "")))
        assertTrue(activeRootSessions(emptySet(), parents).isEmpty())
    }

    @Test
    fun autoFormAnswerUsesDefaultsAndFirstChoices() {
        val form = pro.opencode.mobile.data.parseFormInfo(JSONObject().apply {
            put("id", "frm_test")
            put("sessionID", "ses_test")
            put("title", "Подтвердить")
            put("fields", org.json.JSONArray().apply {
                put(JSONObject().apply {
                    put("key", "run_tests")
                    put("type", "boolean")
                })
                put(JSONObject().apply {
                    put("key", "scope")
                    put("type", "string")
                    put("options", org.json.JSONArray().apply {
                        put(JSONObject().put("value", "all").put("label", "Всё"))
                        put(JSONObject().put("value", "core").put("label", "Только core"))
                    })
                })
                put(JSONObject().apply {
                    put("key", "comment")
                    put("type", "string")
                    put("required", true)
                })
                put(JSONObject().apply {
                    put("key", "secret")
                    put("type", "boolean")
                    put("hidden", true)
                })
            })
        })
        val answer = autoFormAnswer(form)!!
        assertEquals(true, answer.getBoolean("run_tests"))
        assertEquals("all", answer.getString("scope"))
        assertEquals("На усмотрение агента", answer.getString("comment"))
        assertTrue(!answer.has("secret"))

        val external = pro.opencode.mobile.data.parseFormInfo(JSONObject().apply {
            put("id", "frm_ext")
            put("sessionID", "ses_test")
            put("fields", org.json.JSONArray().put(JSONObject().apply {
                put("key", "login")
                put("type", "external")
                put("url", "https://example.test")
            }))
        })
        assertNull(autoFormAnswer(external))
    }

    @Test
    fun imageMarkersInsertAndRenumber() {
        val (text, cursor) = insertImageMarker("Посмотри", 8, 1)
        assertEquals("Посмотри [Image 1]", text)
        assertEquals(text.length, cursor)
        val (second, _) = insertImageMarker(text, cursor, 2)
        assertEquals("Посмотри [Image 1] [Image 2]", second)
        assertEquals("Посмотри [Image 1]", removeImageMarker(second, 2))
        assertEquals("Посмотри [Image 1]", removeImageMarker("Посмотри [Image 1] [Image 2]", 1))
        assertEquals("", removeImageMarker("[Image 1]", 1))
    }

    @Test
    fun gatewayCandidatesPreferPhoneSubnetThenPublicFallback() {
        assertEquals("192.168.1", subnet24("192.168.1.205"))
        assertEquals(null, subnet24("not-an-ip"))
        val urls = listOf(
            "http://127.0.0.1:28894",
            "http://192.168.1.10:28894",
            "http://192.168.56.1:28894",
            "http://172.20.64.1:28894",
            "https://tunnel.example.com",
        )
        // At home: current-subnet LAN address first, then the public tunnel; other subnets ignored.
        assertEquals(
            listOf("http://192.168.1.10:28894", "https://tunnel.example.com"),
            gatewayCandidates("https://tunnel.example.com", urls, "192.168.1.205"),
        )
        // Outside home (cellular): no matching LAN address -> public tunnel first.
        assertEquals(
            listOf("https://tunnel.example.com", "http://192.168.1.10:28894"),
            gatewayCandidates("http://192.168.1.10:28894", urls, "10.123.45.67"),
        )
        // Another Wi-Fi subnet: local server address is not in this subnet.
        val candidates = gatewayCandidates("http://192.168.1.10:28894", urls, "192.168.2.50")
        assertEquals("https://tunnel.example.com", candidates.first())
        assertFalse("http://192.168.56.1:28894" in candidates)
        assertEquals("https://tunnel.example.com", normalizeGatewayUrl(" https://tunnel.example.com/ "))

        // Prompt size includes cached tokens (server reports them separately from input).
        val usage = TokenUsage(input = 1839, output = 2662, reasoning = 0, cacheRead = 544768, cacheWrite = 0)
        assertEquals(546607L, pro.opencode.mobile.data.totalPromptTokens(usage))
        assertEquals(0L, pro.opencode.mobile.data.totalPromptTokens(null))
        // The UI and the auto-switcher use only two gateways: current-subnet LAN + public link.
        val withPublicIp = urls + "http://198.51.100.20:28894"
        assertEquals(
            listOf("http://192.168.1.10:28894", "https://tunnel.example.com"),
            primaryGateways("http://192.168.1.10:28894", withPublicIp, "192.168.1.205"),
        )
        assertEquals(
            listOf("https://tunnel.example.com"),
            primaryGateways("http://192.168.1.10:28894", withPublicIp, "10.123.45.67"),
        )
    }

    @Test
    fun consecutiveEditsOfSameFileFoldIntoOneStepEntry() {
        fun edit(id: String, path: String) = ContentPart.Tool(
            callId = id,
            name = "edit",
            status = "completed",
            input = JSONObject().put("path", path),
        )
        fun single(part: ContentPart, index: Int) = pro.opencode.mobile.ui.StepEntry.Single(index, part)

        val sameFile = listOf(
            edit("1", "app/Main.kt"),
            edit("2", "app\\Main.kt"),
            ContentPart.Tool("3", "write", "completed", JSONObject().put("filePath", "app/Main.kt")),
            edit("4", "app/Other.kt"),
        )
        val entries = pro.opencode.mobile.ui.groupStepEntries(sameFile)
        assertEquals(2, entries.size)
        val run = entries[0] as pro.opencode.mobile.ui.StepEntry.EditRun
        assertEquals(listOf("1", "2", "3"), run.tools.map { it.callId })
        assertEquals(0, run.index)
        val lone = entries[1] as pro.opencode.mobile.ui.StepEntry.Single
        assertEquals("4", (lone.part as ContentPart.Tool).callId)
        assertEquals(3, lone.index)

        // A thought between two edits breaks the run; tools without a path never merge.
        val split = listOf(
            edit("a", "x.kt"),
            ContentPart.Reasoning("думаю"),
            edit("b", "x.kt"),
            ContentPart.Tool("c", "edit", "completed", JSONObject()),
        )
        val splitEntries = pro.opencode.mobile.ui.groupStepEntries(split)
        assertEquals(4, splitEntries.size)
        assertEquals("a", (splitEntries[0] as pro.opencode.mobile.ui.StepEntry.Single).part.let { (it as ContentPart.Tool).callId })
        assertEquals(single(ContentPart.Reasoning("думаю"), 1).index, splitEntries[1].index)
        assertEquals("c", (splitEntries[3] as pro.opencode.mobile.ui.StepEntry.Single).part.let { (it as ContentPart.Tool).callId })
    }

    @Test
    fun accentPaletteParsesAndResolvesColors() {
        assertEquals(5, AccentOptions.size)
        assertEquals("custom", AccentOptions.last().key)
        assertTrue(AccentOptions.last().custom)
        assertEquals("#FFB000", normalizeAccentHex(" ffb000 "))
        assertNull(normalizeAccentHex("#12"))
        assertNull(normalizeAccentHex("zzzzzz"))
        val blue = parseAccentHex("#6fb1f0")
        assertNotNull(blue)
        assertEquals("#6FB1F0", colorToHex(blue!!))
        assertEquals(parseAccentHex("#FFB000"), accentColorFor("amber", "#123456", dark = true))
        assertEquals(parseAccentHex("#6FB1F0"), accentColorFor("blue", "#123456", dark = true))
        assertEquals(parseAccentHex("#123456"), accentColorFor("custom", "#123456", dark = true))
        assertEquals(parseAccentHex("#123456"), accentColorFor("unknown", "#123456", dark = true))
        val lightCustom = accentColorFor("custom", "#FFFFFF", dark = false)
        assertTrue(lightCustom.luminance() < 0.4f)
    }
}
