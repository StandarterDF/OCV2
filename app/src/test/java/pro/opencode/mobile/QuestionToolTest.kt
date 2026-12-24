package pro.opencode.mobile

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pro.opencode.mobile.ui.parseQuestionAnswer
import pro.opencode.mobile.ui.parseQuestionTool

class QuestionToolTest {
    @Test
    fun parsesQuestionsOptionsAndAnswer() {
        val input = JSONObject(
            """
            {"questions":[{
              "header":"Онлайн-движок",
              "question":"Какой движок использовать?",
              "options":[
                {"label":"Онлайн STT","description":"Синтез речи на сервере"},
                {"label":"Онлайн TTS","description":"Текст в речь"}
              ]
            }]}
            """.trimIndent()
        )
        val items = parseQuestionTool(input)
        assertEquals(1, items.size)
        assertEquals("Онлайн-движок", items[0].header)
        assertEquals("Какой движок использовать?", items[0].question)
        assertEquals(2, items[0].options.size)
        assertEquals("Онлайн TTS", items[0].options[1].label)
        assertEquals("Текст в речь", items[0].options[1].description)

        assertEquals(
            "Онлайн TTS",
            parseQuestionAnswer("User has answered your questions: \"<<Онлайн TTS>>\". You can now continue with the user's answers in mind."),
        )
        assertEquals("A, B", parseQuestionAnswer("User has answered your questions: \"<<A>>, <<B>>\""))
        assertTrue(parseQuestionAnswer("User has dismissed your questions.").contains("без ответа"))
        assertEquals("", parseQuestionAnswer(""))
    }

    @Test
    fun toleratesFlatAndStringOptions() {
        val flat = JSONObject("""{"header":"H","question":"Q","options":["A","B"]}""")
        val items = parseQuestionTool(flat)
        assertEquals(1, items.size)
        assertEquals(listOf("A", "B"), items[0].options.map { it.label })
        assertEquals(emptyList<Any>(), parseQuestionTool(JSONObject("{}")))
    }
}
