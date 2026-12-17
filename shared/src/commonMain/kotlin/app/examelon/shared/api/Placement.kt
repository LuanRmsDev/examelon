package app.examelon.shared.api

import kotlinx.serialization.Serializable

/** One block of the placement test: the questions of a set for one skill (with its passage or audio). No answer keys. */
@Serializable
data class PlacementPart(
    /** `grammar`, `vocabulary`, `reading` or `listening`. */
    val skill: String,
    val set: ExerciseSet,
    /** Mock tests: the exam's own name for the task this block belongs to ("Read in Daily Life"); empty in the placement test. */
    val task: String = "",
    /** Mock tests: seconds for each question of this block, after which the app moves on (0: only the section's clock). */
    val itemSeconds: Int = 0,
    /** Mock tests: seconds for the whole block, a passage with its questions (0: only the section's clock). */
    val partSeconds: Int = 0,
    /** Mock tests: plays per recording for this block when it differs from the section's; 0 plays no audio, 99 is unlimited. */
    val audioPlays: Int? = null,
    /** Mock tests: each choice is checked as soon as it is made (`POST .../check`) and the right one is shown before going on. */
    val feedback: Boolean = false,
)

/** What `POST /v1/placement/start` answers: the whole test, built on the server. */
@Serializable
data class PlacementSession(
    val id: String,
    val parts: List<PlacementPart>,
    /** ISO-8601 instant: after this the test can no longer be sent. */
    val expiresAt: String,
    /** The speaking questions, asked after the parts above. Empty when the server cannot listen (no speech recognizer). */
    val speaking: List<PlacementClip> = emptyList(),
)

/**
 * One speaking question: listen to the clip, then say the sentence back. The sentence is not sent (it is shown in the review
 * afterwards). [index] is the position among the speaking questions, for `POST /v1/placement/{id}/speaking/{index}`.
 */
@Serializable
data class PlacementClip(val index: Int, val audioUrl: String, val durationMs: Int)

/** The answer to a recording: it was heard and kept. The score is not given during the test. */
@Serializable
data class PlacementSpeakingAck(val index: Int)

/** The answer to one question: [part] is the index in [PlacementSession.parts]; item ids repeat from one set to the next. */
@Serializable
data class PlacementAnswer(val part: Int, val itemId: String, val answer: List<String>)

@Serializable
data class PlacementSubmit(val answers: List<PlacementAnswer>, val durationSec: Int = 0)

/** The outcome: the level estimate. How many questions were answered is only for the screen's wording. */
@Serializable
data class PlacementResult(val result: TestResult, val answered: Int, val total: Int)

/**
 * How long each question of the placement test lasts, in seconds. The app counts down and moves on when it runs out, keeping
 * whatever was answered; the server only records answers, so the timer is a rule of the test, not a security check.
 */
object PlacementTiming {
    const val SPEAKING_SEC = 45

    /** [skill] is the part's skill code (`grammar`, `vocabulary`, `reading`, `listening`); [item] is the question, for the ones that take longer. */
    fun seconds(skill: String, item: ExerciseItem): Int {
        val base = when (skill) {
            "grammar", "vocabulary" -> 30
            "reading" -> 60
            "listening" -> 50
            else -> 45
        }
        val extra = when (item.engine) {
            ExerciseEngine.ORDERING -> 15
            ExerciseEngine.FILL_BLANKS, ExerciseEngine.MATCHING -> 10 * (item.slotLabels.size - 1).coerceIn(0, 4)
            else -> 0
        }
        return base + extra
    }
}
