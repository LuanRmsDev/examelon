
package app.examelon.server

import app.examelon.server.domain.speaking.PromptFields
import app.examelon.server.domain.speaking.SpeakingBundle
import app.examelon.server.domain.speaking.SpeakingContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SpeakingContentTest {
    private val text = "The new library opens at nine every morning and closes at six in the evening"
    private fun fields(
        id: String = "read-1", task: String = "read_aloud", title: String = "Library", text: String = this.text, level: String = "B1",
        exams: List<String> = listOf("pte_academic"), prep: Int = 0, response: Int = 45, answers: List<String> = emptyList(),
    ) = PromptFields(id, task, title, text, level, exams, prep, response, answers)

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

    private fun problems(p: PromptFields) = SpeakingContent.problems(p).joinToString("; ")

    @Test fun everyTaskTypeHasARule() = assertEquals(app.examelon.shared.api.SpeakingTask.entries.toSet(), SpeakingContent.RULES.keys)

    @Test fun shortAnswersAndOppositesNeedAnAnswerKey() {
        val q = fields(task = "short_answer", text = "How many days are there in a week?", response = 10, answers = listOf("seven", "7"))
        assertEquals("", problems(q))
        assertTrue("needs 1 to 8 answers" in problems(q.copyWith(answers = emptyList())))
        assertTrue("one to six words" in problems(q.copyWith(answers = listOf("a b c d e f g"))))
        assertTrue("listed twice" in problems(q.copyWith(answers = listOf("seven", "seven"))))
        val o = fields(task = "opposite", text = "hot", response = 8, answers = listOf("cold"))
        assertEquals("", problems(o))
        assertTrue("words" in problems(o.copyWith(text = "this is much too long")))
    }

    @Test fun aTaskWithoutAnAnswerKeyRefusesOne() {
        assertTrue("no answer key" in problems(fields(task = "interview", text = "Tell me about your hometown and what you like there.", response = 30, answers = listOf("x"))))
    }

    @Test fun aSentenceBuildMustUseExactlyTheWordsOfItsParts() {
        val ok = fields(task = "sentence_build", text = "to work / every day / she goes / by bus", response = 20, answers = listOf("She goes to work by bus every day"))
        assertEquals("", problems(ok))
        assertTrue("does not use exactly the words" in problems(ok.copyWith(answers = listOf("She goes to school by bus every day"))))
        assertTrue("3 to 8 parts" in problems(ok.copyWith(text = "to work every day she goes by bus")))
    }

    @Test fun aRetellNeedsIdeasWithKeywords() {
        val passage = "The market is open every Saturday morning from eight until noon. It sells fresh bread and vegetables, and it closes at noon, so most people go there early in the day."
        val ideas = listOf("It is on Saturday :: saturday", "It sells bread :: bread", "It closes at noon :: noon|twelve")
        val ok = fields(task = "retell", text = passage, prep = 20, response = 40, answers = ideas)
        assertEquals("", problems(ok))
        assertTrue("what it says" in problems(ok.copyWith(answers = ideas.dropLast(1) + "no keywords here")))
        assertTrue("needs 3 to 8 answers" in problems(ok.copyWith(answers = ideas.take(2))))
        assertTrue("preparation time must be 15 to 60" in problems(ok.copyWith(prep = 5)))
    }

    @Test fun cueCardAndInterviewHaveTheirOwnTimes() {
        val card = "Describe a book you enjoyed reading. You should say what it was, who wrote it, what it was about, and explain why you liked it so much."
        assertEquals("", problems(fields(task = "cue_card", text = card, prep = 60, response = 120)))
        assertTrue("preparation time must be 30 to 60" in problems(fields(task = "cue_card", text = card, prep = 10, response = 120)))
        assertTrue("response time must be 15 to 60" in problems(fields(task = "interview", text = "Tell me about your hometown and what you like there.", response = 90)))
    }

    private fun PromptFields.copyWith(text: String = this.text, prep: Int = prepSeconds, answers: List<String> = this.answers) =
        PromptFields(id, task, title, text, level, exams, prep, responseSeconds, answers)
}
