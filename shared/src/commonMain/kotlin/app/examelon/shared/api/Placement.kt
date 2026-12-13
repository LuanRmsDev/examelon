package app.examelon.shared.api

import kotlinx.serialization.Serializable

/** One block of the placement test: the questions of a set for one skill (with its passage or audio). No answer keys. */
@Serializable
data class PlacementPart(
    /** `grammar`, `vocabulary`, `reading` or `listening`. */
    val skill: String,
    val set: ExerciseSet,
)

/** What `POST /v1/placement/start` answers: the whole test, built on the server. */
@Serializable
data class PlacementSession(
    val id: String,
    val parts: List<PlacementPart>,
    /** ISO-8601 instant: after this the test can no longer be sent. */
    val expiresAt: String,
)

/** The answer to one question: [part] is the index in [PlacementSession.parts]; item ids repeat from one set to the next. */
@Serializable
data class PlacementAnswer(val part: Int, val itemId: String, val answer: List<String>)

@Serializable
data class PlacementSubmit(val answers: List<PlacementAnswer>, val durationSec: Int = 0)

/** The outcome: the level estimate. How many questions were answered is only for the screen's wording. */
@Serializable
data class PlacementResult(val result: TestResult, val answered: Int, val total: Int)
