
package app.examelon.server

import app.examelon.server.domain.listening.ListeningBundle
import app.examelon.shared.api.ListeningEngine
import app.examelon.shared.scoring.ListeningScoring
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The quality gate for authored content, run on everything under `content/listening` and each exam's `content/listening` (docs/11, "Testing and quality"). */
class ListeningBundleTest {
    private val contentRoot = File("../content/listening")

    // Shared recordings in content/listening/<set>/, and the ones only one exam uses in exams/<exam>/content/listening/.
    private fun bundles() = (contentRoot.listFiles { f -> f.isDirectory }.orEmpty().toList() +
        File("../exams").listFiles { f -> f.isDirectory }.orEmpty().flatMap { listOf(File(it, "content/listening"), File(it, "content/photographs"), File(it, "content/images")) })
        .map { it to File(it, "listening.json") }.filter { it.second.isFile }

    @Test
    fun everyAuthoredBundlePassesTheQualityGate() {
        val all = bundles()
        assertTrue(all.isNotEmpty(), "no content found under ${contentRoot.absolutePath}")
        for ((dir, file) in all) {
            val bundle = ListeningBundle.parse(file.readText())
            assertEquals(emptyList(), bundle.problems(built = false), dir.name)
        }
    }

    @Test
    fun theKeysOfEveryAuthoredQuestionScoreFullMarks() {
        for ((_, file) in bundles()) {
            // A written answer has no single right text: it is assessed like writing, not keyed.
            for (q in ListeningBundle.parse(file.readText()).passages.flatMap { it.questions }.filter { it.engine != ListeningEngine.WRITTEN_RESPONSE }) {
                val perfect = if (q.key.slots.isNotEmpty() && q.engine != ListeningEngine.SELECT_WORDS) q.key.slots.map { it.first() } else q.key.correct
                val score = ListeningScoring.score(q.engine, q.key, perfect, q.maxScore.toDouble())
                assertTrue(score.correct, "${q.id} does not give full marks for its own key")
            }
        }
    }

    @Test
    fun theGateCatchesWhatItShould() {
        val text = """{"passages":[{"id":"p","taskType":"x","title":"t","accent":"UK","cefrLevel":"B1",
          "transcript":[{"text":"hi"}],"questions":[{"id":"q","engine":"MULTIPLE_CHOICE","prompt":"?",
          "options":[{"id":"a","text":"A"},{"id":"b","text":"B"}],"key":{"correct":["z"]},"explanation":""}]}],
          "tests":[{"id":"t","exam":"pte_academic","title":"t","kind":"huge","parts":[{"passageId":"nope","title":"x"}]}]}"""
        val problems = ListeningBundle.parse(text).problems(built = false).joinToString("\n")
        for (expected in listOf("no explanation", "not among its options", "evidenceLines", "unknown passage nope", "kind huge")) {
            assertTrue(expected in problems, "missing: $expected in\n$problems")
        }
        assertTrue(ListeningBundle.parse(text).problems(built = true).any { "no audio file" in it })
    }

    @Test
    fun aSelectWordsQuestionNamesWordsOfItsTextAndIsForMockTestsOnly() {
        fun bundle(key: String, max: Int, tests: String = "[]") = """{"passages":[{"id":"p","taskType":"pte_hiw","title":"t","accent":"US","cefrLevel":"B1",
          "transcript":[{"text":"The museum opens at ten."}],"questions":[{"id":"q","engine":"SELECT_WORDS","prompt":"The museum opens at nine.",
          "key":{"correct":$key},"maxScore":$max,"explanation":"e","evidenceLines":[0,0]}]}],"tests":$tests}"""
        assertEquals(emptyList(), ListeningBundle.parse(bundle("[\"4\"]", 1)).problems(built = false))
        val problems = listOf(bundle("[\"5\"]", 1), bundle("[]", 0), bundle("[\"1\",\"1\"]", 2), bundle("[\"4\"]", 2)).map { ListeningBundle.parse(it).problems(built = false) }
        assertTrue(problems.all { it.isNotEmpty() }, problems.toString())
        val inTest = bundle("[\"4\"]", 1, """[{"id":"t","exam":"pte_academic","title":"t","kind":"mini","parts":[{"passageId":"p","title":"x"}]}]""")
        assertTrue(ListeningBundle.parse(inTest).problems(built = false).any { "only for mock tests" in it })
        // The same rule for a recording already on the server that a bundle of tests uses.
        val testsOnly = ListeningBundle.parse("""{"passages":[],"tests":[{"id":"t","exam":"pte_academic","title":"T","kind":"mini","parts":[{"passageId":"p","title":"P"}]}]}""")
        assertTrue(testsOnly.problems(built = true, onServer = mapOf("p" to setOf(ListeningEngine.SELECT_WORDS))).any { "only for mock tests" in it })
        assertEquals(emptyList(), testsOnly.problems(built = true, onServer = mapOf("p" to setOf(ListeningEngine.MULTIPLE_CHOICE))))
    }

    @Test
    fun aRecordingWithAWrittenAnswerIsForMockTestsOnly() {
        fun bundle(points: String, tests: String) = """{"passages":[{"id":"p","taskType":"photo_description","title":"t","accent":"US","cefrLevel":"B1",
          "transcript":[{"text":"Describe the photo."}],"questions":[{"id":"q","engine":"WRITTEN_RESPONSE","prompt":"Write about the photo.",
          "key":{"slots":$points},"explanation":"e","evidenceLines":[0,0]}]}],"tests":$tests}"""
        assertEquals(emptyList(), ListeningBundle.parse(bundle("[]", "[]")).problems(built = false), "no content points is allowed")
        assertEquals(emptyList(), ListeningBundle.parse(bundle("[[\"market\",\"stall\"]]", "[]")).problems(built = false))
        assertTrue(ListeningBundle.parse(bundle("[[\" \"]]", "[]")).problems(built = false).any { "empty content point" in it })
        val inATest = ListeningBundle.parse(bundle("[]", "[{\"id\":\"t\",\"exam\":\"pte_academic\",\"title\":\"t\",\"kind\":\"mini\",\"parts\":[{\"passageId\":\"p\",\"title\":\"x\"}]}]"))
        assertTrue(inATest.problems(built = false).any { "only for mock tests" in it }, inATest.problems(built = false).toString())
    }
}
