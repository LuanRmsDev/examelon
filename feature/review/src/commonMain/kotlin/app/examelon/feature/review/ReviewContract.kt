package app.examelon.feature.review

import app.examelon.shared.api.ReviewQuestion
import app.examelon.shared.api.TestReview

/** What the review of a finished test shows. */
data class ReviewState(
    val loading: Boolean = true,
    val review: TestReview? = null,
    /** Why it could not be loaded, in words for the learner. */
    val error: String? = null,
    /** Show only the questions that were not right. */
    val onlyMistakes: Boolean = false,
) {
    /** The questions to draw, each with its number in the whole test. */
    val shown: List<Pair<Int, ReviewQuestion>>
        get() = review?.questions.orEmpty().mapIndexed { i, q -> (i + 1) to q }.filter { (_, q) -> !onlyMistakes || !q.correct }

    val correctCount: Int get() = review?.questions.orEmpty().count { it.correct }

    /** Right answers out of all, by skill, in the order the skills first appear. */
    val bySkill: List<Triple<String, Int, Int>>
        get() = review?.questions.orEmpty().groupBy { it.skill }.map { (skill, qs) -> Triple(skill, qs.count { it.correct }, qs.size) }
}

sealed interface ReviewIntent {
    data object Load : ReviewIntent
    data object ToggleMistakes : ReviewIntent
}
