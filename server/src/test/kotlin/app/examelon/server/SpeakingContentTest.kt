package app.examelon.server

import app.examelon.server.speaking.PromptFields
import app.examelon.server.speaking.SpeakingBundle
import app.examelon.server.speaking.SpeakingContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SpeakingContentTest {
    private val text = "The new library opens at nine every morning and closes at six in the evening"
    private fun fields(
        id: String = "read-1", task: String = "read_aloud", title: String = "Library", text: String = this.text, level: String = "B1",
        exams: List<String> = listOf("pte_academic"), prep: Int = 0, response: Int = 45,
    ) = PromptFields(id, task, title, text, level, exams, prep, response)

    @Test fun aGoodPromptHasNoProblems() = assertEquals(emptyList(), SpeakingContent.problems(fields()))

    @Test fun checksEachRule() {
        fun has(p: PromptFields, word: String) = assertTrue(SpeakingContent.problems(p).any { word in it }, "expected a problem mentioning '$word' for $p")
        has(fields(id = "Bad Id"), "id")
        has(fields(task = "essay"), "task")
        has(fields(title = " "), "title")
        has(fields(title = "x".repeat(121)), "title")
        has(fields(level = "A1"), "level")
        has(fields(exams = listOf("IELTS!")), "exams")
        has(fields(exams = List(13) { "exam$it" }), "exams")
        has(fields(prep = 61), "preparation")
        has(fields(response = 9), "response")
        has(fields(response = 121), "response")
        has(fields(text = "only four words here"), "words")
        has(fields(text = "word ".repeat(81)), "words")
        has(fields(text = "x".repeat(1_001)), "too long")
        has(fields(text = (1..30).joinToString(" ") { "word$it" }, response = 12), "too short to read")
        has(fields(task = "speak_topic", text = "Too short"), "words")
    }

    @Test fun aTopicDoesNotNeedTimeToReadItAloud() {
        val topic = fields(task = "speak_topic", text = "Describe a place where you like to spend your free time and explain why.", response = 30)
        assertEquals(emptyList(), SpeakingContent.problems(topic))
    }

    @Test fun aBundleRefusesDuplicatesAndEmptiness() {
        assertTrue(SpeakingBundle(emptyList()).problems().isNotEmpty())
        assertTrue(SpeakingBundle(listOf(fields(), fields())).problems().any { "twice" in it })
        assertEquals(emptyList(), SpeakingBundle(listOf(fields(), fields(id = "read-2"))).problems())
    }

    @Test fun aBundleWithUnknownFieldsIsRefused() {
        assertFailsWith<kotlinx.serialization.SerializationException> { SpeakingBundle.parse("""{"prompts":[],"extra":1}""") }
    }
}
