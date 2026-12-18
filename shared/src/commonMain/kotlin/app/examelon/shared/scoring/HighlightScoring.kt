package app.examelon.shared.scoring

import app.examelon.shared.api.AnswerKey

/**
 * Highlight the Answer: the learner selects words of the passage. The key's first slot lists the accepted spans, the best one
 * first. The selection is compared word by word with each accepted span (the overlap as an F1 measure) and the best match counts:
 * at least 0.9 is full marks, at least 0.5 half, less is nothing. That is the usual rule for this question type, in words ("you get the most credit when your
 * highlight is exactly right; if it's close, you still get some credit"), made exact so the same selection always scores the same.
 */
object HighlightScoring {
    const val FULL_AT = 0.9
    const val HALF_AT = 0.5

    fun score(key: AnswerKey, answer: List<String>, maxScore: Double = 1.0): QuestionScore {
        val accepted = key.slots.firstOrNull().orEmpty()
        require(accepted.isNotEmpty()) { "A highlight question needs at least one accepted span" }
        val best = accepted.maxOf { overlap(words(it), words(answer.firstOrNull().orEmpty())) }
        val earned = when {
            best >= FULL_AT -> maxScore
            best >= HALF_AT -> maxScore / 2
            else -> 0.0
        }
        return QuestionScore(earned, maxScore, listOf(best >= FULL_AT))
    }

    /** The words of a text, as the scorers compare them: lower case, no punctuation. */
    fun words(text: String): List<String> = ListeningScoring.normalize(text).split(Regex("\\s+")).filter { it.isNotEmpty() }

    /** How well two word lists match, from 0 to 1: the F1 measure of the words they share (each counted as often as in both). */
    fun overlap(key: List<String>, given: List<String>): Double {
        if (key.isEmpty() || given.isEmpty()) return 0.0
        val left = key.groupingBy { it }.eachCount().toMutableMap()
        var shared = 0
        for (w in given) {
            val n = left[w] ?: 0
            if (n > 0) { shared++; left[w] = n - 1 }
        }
        if (shared == 0) return 0.0
        val precision = shared.toDouble() / given.size
        val recall = shared.toDouble() / key.size
        return 2 * precision * recall / (precision + recall)
    }
}
