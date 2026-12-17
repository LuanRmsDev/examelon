package app.examelon.shared.scoring

import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ListeningEngine
import kotlin.math.max

/** Points earned on one question. [slotCorrect] says which slots were right (one entry for choice and dictation). */
data class QuestionScore(val earned: Double, val max: Double, val slotCorrect: List<Boolean>) {
    val correct: Boolean get() = earned >= max - 1e-9
}

/**
 * Objective scoring of listening questions, the same on the apps and the server.
 *
 * - Choice questions: exact match. A multiple-answer question gives credit for each right pick and takes one away
 *   for each wrong pick, never below zero.
 * - Fill in the blanks and matching: one share of the points per slot; any accepted variant counts.
 * - Dictation: word-by-word accuracy, like listen and repeat.
 */
object ListeningScoring {
    fun score(engine: ListeningEngine, key: AnswerKey, answer: List<String>, maxScore: Double = 1.0): QuestionScore =
        when (engine) {
            ListeningEngine.MULTIPLE_CHOICE, ListeningEngine.TRUE_FALSE_NG, ListeningEngine.SELECT_WORDS -> choice(key, answer, maxScore)
            ListeningEngine.FILL_BLANKS, ListeningEngine.MATCHING -> slots(key, answer, maxScore)
            ListeningEngine.DICTATION -> dictation(key, answer, maxScore)
            ListeningEngine.WRITTEN_RESPONSE -> throw IllegalArgumentException("A written response is assessed with WritingScoring")
        }

    private fun choice(key: AnswerKey, answer: List<String>, maxScore: Double): QuestionScore {
        require(key.correct.isNotEmpty()) { "A choice question needs at least one correct option" }
        val right = key.correct.map { it.trim().lowercase() }.toSet()
        val picked = answer.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        val net = max(0, (picked intersect right).size - (picked - right).size)
        val earned = maxScore * net / right.size
        return QuestionScore(earned, maxScore, listOf(picked == right))
    }

    private fun slots(key: AnswerKey, answer: List<String>, maxScore: Double): QuestionScore {
        require(key.slots.isNotEmpty()) { "A typed question needs at least one slot" }
        val results = key.slots.mapIndexed { i, accepted ->
            val given = normalize(answer.getOrNull(i).orEmpty())
            given.isNotEmpty() && accepted.any { normalize(it) == given }
        }
        return QuestionScore(maxScore * results.count { it } / results.size, maxScore, results)
    }

    private fun dictation(key: AnswerKey, answer: List<String>, maxScore: Double): QuestionScore {
        val variants = key.slots.firstOrNull().orEmpty()
        require(variants.isNotEmpty()) { "A dictation question needs the sentence" }
        val typed = answer.firstOrNull().orEmpty()
        val best = variants.maxOf { RepeatScoring.score(it, typed).score }
        val earned = maxScore * best / 100
        return QuestionScore(earned, maxScore, listOf(best == 100))
    }

    private val numberWords = listOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty",
    )

    /** Case, spacing, punctuation and "6" against "six" never decide a gap. */
    fun normalize(text: String): String =
        text.replace('’', '\'').replace('‘', '\'')
            .lowercase()
            .filter { it.isLetterOrDigit() || it.isWhitespace() || it == '\'' }
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .joinToString(" ") { w -> w.toIntOrNull()?.takeIf { it in numberWords.indices }?.let { numberWords[it] } ?: w }
}
