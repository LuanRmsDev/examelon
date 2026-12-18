package app.examelon.shared.scoring

import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ListeningEngine

/**
 * Select words (PTE Highlight Incorrect Words): the key's [AnswerKey.correct] lists the positions of the words to select, the answer the
 * positions the learner tapped. Each right word earns a point and each wrong one costs a point, never below 0, out of the number of
 * words to select (the score guide: "+1 for each correct word, −1 for each incorrect word, minimum 0"). The same rule as a choice
 * question with several answers, so it is one rule in code.
 */
object SelectWordsScoring {
    fun score(key: AnswerKey, answer: List<String>, maxScore: Double = 1.0): QuestionScore =
        ListeningScoring.score(ListeningEngine.MULTIPLE_CHOICE, key, answer, maxScore)
}
