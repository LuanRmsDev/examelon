package app.examelon.shared.api

import kotlinx.serialization.Serializable

/** What the learner said in a speaking question, with how it was heard. Shown only in the review, after the test. */
@Serializable
data class SpeakingReview(
    /** The sentence that was to be repeated, or what the answer was about (see [kind]). */
    val referenceText: String,
    /** What the speech recognizer heard. Null when the learner did not record. */
    val transcript: String? = null,
    /** 0-100, an estimate of how intelligible the repetition was. */
    val score: Int = 0,
    val rating: Rating = Rating.RETRY,
    val words: List<WordResult> = emptyList(),
    val audioUrl: String? = null,
    val recorded: Boolean = false,
    /** 0-100: how clearly the words that were said came out. */
    val pronunciation: Int = 0,
    /** 0-100: how smoothly it was said (pace, pauses, completeness). */
    val fluency: Int = 0,
    /** What to improve, one short line each. */
    val notes: List<String> = emptyList(),
    /**
     * `repeat` (null in older reviews): a sentence said back, with [words], [pronunciation] and [fluency]. `interview` (a question or a
     * text to read aloud, in [referenceText]), `photo` ([referenceText]: the picture in words) or `listen` ([referenceText]: what the
     * recording said): one [score] and its [notes].
     */
    val kind: String? = null,
    /** The exam's name for the task, such as "Read Aloud"; null: a sentence to say back. */
    val title: String? = null,
)

/** One question of a finished test, as it was asked, what was answered and the right answer. */
@Serializable
data class ReviewQuestion(
    /** `grammar`, `vocabulary`, `reading`, `listening` or `speaking`. */
    val skill: String,
    val level: String,
    val instructions: String = "",
    /** The text to read, for reading questions. */
    val passage: String? = null,
    /** The question; null for a speaking question. */
    val item: ExerciseItem? = null,
    /** What was answered and the key; null for a speaking question. */
    val review: ItemReview? = null,
    val speaking: SpeakingReview? = null,
    /** Points earned out of [max]; for speaking, the mean of pronunciation and fluency as a fraction of one point. */
    val earned: Double = 0.0,
    val max: Double = 1.0,
) {
    val correct: Boolean get() = if (speaking != null) earned >= max * 0.75 else review?.correct == true
}

/** `GET /v1/me/tests/{id}/review`: a finished test, question by question. Only ever the learner's own. */
@Serializable
data class TestReview(
    val resultId: String,
    val kind: String,
    /** ISO-8601 instant. */
    val takenAt: String,
    val questions: List<ReviewQuestion>,
)
