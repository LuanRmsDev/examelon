package app.examelon.shared.scoring

import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ListeningEngine

/**
 * Objective scoring of exercise items, the same on the apps and the server. Choice, typed and matching items are
 * scored like Listening questions ([ListeningScoring]). An ordering item is all or nothing: the answer is the
 * option ids in the order the learner chose, and it is right when it equals the key or one of its alternatives. An ordering item
 * worth more than one point is scored per pair instead (PTE Reorder Paragraphs): each two neighbours of the answer that are also
 * neighbours, in that order, in the key earn an equal share, and the best of the accepted orders counts.
 */
object ExerciseScoring {
    fun score(engine: ExerciseEngine, key: AnswerKey, answer: List<String>, maxScore: Double = 1.0): QuestionScore =
        when (engine) {
            ExerciseEngine.MULTIPLE_CHOICE -> ListeningScoring.score(ListeningEngine.MULTIPLE_CHOICE, key, answer, maxScore)
            ExerciseEngine.TRUE_FALSE_NG -> ListeningScoring.score(ListeningEngine.TRUE_FALSE_NG, key, answer, maxScore)
            ExerciseEngine.FILL_BLANKS -> ListeningScoring.score(ListeningEngine.FILL_BLANKS, key, answer, maxScore)
            ExerciseEngine.MATCHING -> ListeningScoring.score(ListeningEngine.MATCHING, key, answer, maxScore)
            ExerciseEngine.ORDERING -> ordering(key, answer, maxScore)
            ExerciseEngine.DICTATION -> DictationScoring.assess(key.correct.first(), answer.firstOrNull().orEmpty(), key.slots.mapNotNull { it.firstOrNull() }).let {
                QuestionScore(it.fraction * maxScore, maxScore, it.wordCorrect)
            }
            ExerciseEngine.WRITTEN_RESPONSE -> throw IllegalArgumentException("A written response is assessed with WritingScoring")
            ExerciseEngine.HIGHLIGHT -> HighlightScoring.score(key, answer, maxScore)
            ExerciseEngine.SELECT_WORDS -> SelectWordsScoring.score(key, answer, maxScore)
        }

    /** The accepted orders: the main one in [AnswerKey.correct], the others in [AnswerKey.slots] (one list each). */
    fun acceptedOrders(key: AnswerKey): List<List<String>> = listOf(key.correct) + key.slots

    private fun ordering(key: AnswerKey, answer: List<String>, maxScore: Double): QuestionScore {
        require(key.correct.isNotEmpty()) { "An ordering item needs the right order" }
        val given = answer.map { it.trim().lowercase() }
        val orders = acceptedOrders(key).map { order -> order.map { it.trim().lowercase() } }
        val right = orders.any { it == given }
        if (maxScore <= 1.0 || key.correct.size < 2) return QuestionScore(if (right) maxScore else 0.0, maxScore, listOf(right))
        val pairs = given.zipWithNext().toSet()
        val best = orders.maxOf { order -> order.zipWithNext().count { it in pairs } * maxScore / (order.size - 1) }
        return QuestionScore(best, maxScore, listOf(right))
    }
}
