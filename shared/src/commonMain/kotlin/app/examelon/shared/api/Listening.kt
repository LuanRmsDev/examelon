package app.examelon.shared.api

import kotlinx.serialization.Serializable

/** How a question is shown and scored (`engineType` in docs/06). */
@Serializable
enum class ListeningEngine {
    /** Pick one option, or [ListeningQuestion.selectCount] options. */
    MULTIPLE_CHOICE,

    /** Same as [MULTIPLE_CHOICE]; the options are True, False and Not Given. */
    TRUE_FALSE_NG,

    /** Type the missing words, one answer per slot. */
    FILL_BLANKS,

    /** Type the sentence you hear. Scored word by word. */
    DICTATION,

    /** For each slot pick one option (match speakers to opinions, label a map). */
    MATCHING,

    /** Write a short text about the recording or its picture (a summary, a description). Assessed like a written answer. */
    WRITTEN_RESPONSE,

    /** Tap the words of the transcript that differ from the recording. Scored like a choice with several answers; for mock tests only. */
    SELECT_WORDS,
}

@Serializable
data class ChoiceOption(val id: String, val text: String)

/** One line of a recording's transcript, with where it sits in the audio. */
@Serializable
data class TranscriptSegment(val startMs: Int, val endMs: Int, val text: String, val speaker: String? = null)

/** The part of the recording that holds the answer, for highlighting in the transcript after answering. */
@Serializable
data class Evidence(val startMs: Int, val endMs: Int)

/**
 * The correct answer. Choice questions use [correct] (the ids of the right options). Typed and matching questions
 * use [slots]: for each slot, every accepted answer. Only the server holds keys before a learner has answered.
 */
@Serializable
data class AnswerKey(
    val correct: List<String> = emptyList(),
    val slots: List<List<String>> = emptyList(),
)

/** A question as the learner sees it before answering: no key, no explanation. */
@Serializable
data class ListeningQuestion(
    val id: String,
    val engine: ListeningEngine,
    val prompt: String,
    val options: List<ChoiceOption> = emptyList(),
    /** Labels of the gaps or of the items to match, one per slot. Empty for a single unlabelled slot. */
    val slotLabels: List<String> = emptyList(),
    /** How many options to pick in a multiple-answer question; 1 otherwise. */
    val selectCount: Int = 1,
    val maxScore: Int = 1,
)

/** One recording and its questions: a part of a test. */
@Serializable
data class ListeningPart(
    val passageId: String,
    val title: String,
    val instructions: String = "",
    val accent: String,
    val durationMs: Int,
    /** Where to play the recording from (the CDN). */
    val audioUrl: String,
    /** Most plays allowed in exam mode for this part. Null means no limit. */
    val replayLimit: Int? = null,
    val questions: List<ListeningQuestion>,
    /** A picture the recording is about, with its description in words. Null when there is none. */
    val imageUrl: String? = null,
    val imageAlt: String? = null,
)

@Serializable
data class ListeningTestSummary(
    val id: String,
    /** An exam code from docs/02, e.g. `ielts_academic`. */
    val exam: String,
    val title: String,
    /** `full` (a whole section) or `mini` (one part). */
    val kind: String,
    val questionCount: Int,
    val timeLimitSec: Int? = null,
    /** The task type most of its recordings have (`listen_comprehension`, `choose_response`, `dictation` …); Practice groups tests by it. */
    val taskType: String? = null,
)

@Serializable
data class ListeningTestList(val tests: List<ListeningTestSummary>)

@Serializable
data class ListeningTest(
    val summary: ListeningTestSummary,
    val parts: List<ListeningPart>,
)

@Serializable
data class AnswerSubmission(val questionId: String, val answer: List<String>)

@Serializable
data class SubmitRequest(
    /** `practice` or `exam`. */
    val mode: String,
    val answers: List<AnswerSubmission>,
    val replaysUsed: Int = 0,
    val durationSec: Int = 0,
)

@Serializable
data class CheckRequest(val answer: List<String>)

/** What a learner sees about one question after answering it. */
@Serializable
data class QuestionReview(
    val questionId: String,
    val passageId: String,
    val earned: Double,
    val max: Double,
    val correct: Boolean,
    val answer: List<String>,
    val key: AnswerKey,
    val explanation: String,
    val evidence: Evidence? = null,
)

@Serializable
data class PassageReview(val passageId: String, val transcript: List<TranscriptSegment>)

@Serializable
data class ListeningResult(
    val attemptId: String,
    val testId: String,
    val earned: Double,
    val max: Double,
    /** 0–100. A raw score, not an official exam score. */
    val percent: Int,
    val questions: List<QuestionReview>,
    val passages: List<PassageReview>,
)
