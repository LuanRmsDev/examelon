
package app.examelon.server

import app.examelon.server.domain.listening.ListeningBundle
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
        File("../exams").listFiles { f -> f.isDirectory }.orEmpty().flatMap { listOf(File(it, "content/listening"), File(it, "content/photographs")) })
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
            for (q in ListeningBundle.parse(file.readText()).passages.flatMap { it.questions }) {
                val perfect = if (q.key.slots.isNotEmpty()) q.key.slots.map { it.first() } else q.key.correct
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
          "tests":[{"id":"t","exam":"det","title":"t","kind":"huge","parts":[{"passageId":"nope","title":"x"}]}]}"""
        val problems = ListeningBundle.parse(text).problems(built = false).joinToString("\n")
        for (expected in listOf("no explanation", "not among its options", "evidenceLines", "unknown passage nope", "kind huge")) {
            assertTrue(expected in problems, "missing: $expected in\n$problems")
        }
        assertTrue(ListeningBundle.parse(text).problems(built = true).any { "no audio file" in it })
    }
}
