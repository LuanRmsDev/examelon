package app.examelon.shared.api

import kotlinx.serialization.Serializable

/** `GET /v1/mock/exams`: the mock tests on offer. A test that cannot yet be built to its exam's real format is listed with [MockExam.available] false. */
@Serializable
data class MockExamList(val exams: List<MockExam>)

@Serializable
data class MockExam(
    /** The exam code (`docs/02`), for example `toefl_ibt`. */
    val code: String,
    val title: String,
    val totalSeconds: Int,
    val sections: List<MockSectionInfo>,
    val available: Boolean,
    /** Why a test is not available yet, in words the learner can read. */
    val note: String? = null,
    /** How this mock test differs from the real exam, one short sentence each, shown before the learner starts. Added later. */
    val differences: List<String> = emptyList(),
)

/** One section of an exam as the learner is told about it before starting: its length and the rules it follows. */
@Serializable
data class MockSectionInfo(
    val skill: String,
    val label: String,
    val seconds: Int,
    val items: Int,
    val tasks: List<String>,
    val canGoBack: Boolean = false,
    /** How many times a recording plays; null when the section has no audio. */
    val audioPlays: Int? = null,
    val adaptive: Boolean = false,
    /** Some question types play their recordings a different number of times from [audioPlays] (a block of questions on one conversation). Added later. */
    val playsVary: Boolean = false,
    /** Some questions or blocks have a time of their own inside the section's. Added later. */
    val timedQuestions: Boolean = false,
)

/** What `POST /v1/mock/{exam}/start` answers. No questions yet: each section is started on its own, so its clock starts then. */
@Serializable
data class MockSession(
    val id: String,
    val exam: String,
    val title: String,
    val sections: List<MockSectionInfo>,
    /** ISO-8601 instant: after this the test can no longer be continued. */
    val expiresAt: String,
)

/** One speaking question of a speaking section: [kind] is `repeat` (say the sentence you heard) or `interview` (answer the question). */
@Serializable
data class MockSpeakingItem(
    val index: Int,
    val kind: String,
    /** The interview question; null for a repeat question (the sentence is not shown). */
    val prompt: String? = null,
    val audioUrl: String? = null,
    val durationMs: Int = 0,
    /** How long the learner has to answer. */
    val seconds: Int = 30,
    /** Seconds to read and think before recording (0: record at once). */
    val prepSeconds: Int = 0,
    /** A photo to describe, with what it shows in words. */
    val imageUrl: String? = null,
    val imageAlt: String? = null,
    /** What to do, from the exam's task (for example "Read the text aloud"); null: the app's own line for the [kind]. */
    val instructions: String? = null,
)

/**
 * The questions of a section, or of its second stage. [stage] counts from 1; an adaptive section has [stages] = 2 and the second stage
 * is chosen by how the first went. [endsAt] is the end of the section's time, set by the server: answers after it are refused.
 */
@Serializable
data class MockSectionStart(
    val section: Int,
    val stage: Int,
    val stages: Int,
    val startedAt: String,
    val endsAt: String,
    val parts: List<PlacementPart> = emptyList(),
    val speaking: List<MockSpeakingItem> = emptyList(),
    /** How many seconds of the section are left when this was sent: the app counts down from it, so its own clock need not match the server's. */
    val secondsLeft: Int = 0,
)

/** The answers of one stage. [PlacementAnswer.part] is an index in [MockSectionStart.parts]. */
@Serializable
data class MockSubmit(val answers: List<PlacementAnswer> = emptyList())

/** `POST /v1/mock/{id}/sections/{n}/check`: one choice of a block that is marked as it goes ([PlacementPart.feedback]). It cannot be changed afterwards. */
@Serializable
data class MockCheck(val part: Int, val itemId: String, val answer: List<String>)

/** Whether the choice was right, and the right option ids, so the conversation can go on with the right line. */
@Serializable
data class MockChecked(val correct: Boolean, val correctOptions: List<String>)

/** After a submit: the next stage of an adaptive section, or null when the section is complete. */
@Serializable
data class MockSubmitted(val next: MockSectionStart? = null)

/** An exam-scale score as an estimate: the best guess and the range it could fall in. */
@Serializable
data class MockScore(
    val label: String, val best: String, val low: String, val high: String,
    /** The CEFR level, or empty when the exam reports none for this score (Cambridge under 160). */
    val cefr: String,
    /** The exam's own grade for the score ("Grade B", "Level B2", "Below B2"), when it has one. Added later, so older servers leave it empty. */
    val grade: String = "",
)

/** What `POST /v1/mock/{id}/finish` answers. [scale] names the exam's scale ("TOEFL iBT, 1 to 6"); [overall] and [sections] are null when a section was not taken. */
@Serializable
data class MockResult(
    val result: TestResult,
    val exam: String,
    val scale: String,
    val overall: MockScore? = null,
    val sections: List<MockScore> = emptyList(),
    val answered: Int,
    val total: Int,
    /** What was marked by software where the real exam uses a person as well, so the screen can say so. */
    val notes: List<String> = emptyList(),
)
