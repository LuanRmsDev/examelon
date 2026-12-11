package app.examelon.shared.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The Speaking task types. Each one mirrors a task that real exams use (the exams are tagged on every prompt):
 * read aloud (PTE, Duolingo, SVAR), speak on a topic, interview (IELTS part 1, TOEFL), cue card (IELTS part 2,
 * Cambridge long turn), situation (TOEIC, Cambridge), short answer (PTE, SVAR), opposites (SVAR), sentence build
 * (SVAR) and re-tell (PTE, SVAR).
 */
@Serializable
enum class SpeakingTask(val wire: String) {
    @SerialName("read_aloud") READ_ALOUD("read_aloud"),
    @SerialName("speak_topic") SPEAK_TOPIC("speak_topic"),
    @SerialName("interview") INTERVIEW("interview"),
    @SerialName("cue_card") CUE_CARD("cue_card"),
    @SerialName("situation") SITUATION("situation"),
    @SerialName("short_answer") SHORT_ANSWER("short_answer"),
    @SerialName("opposite") OPPOSITE("opposite"),
    @SerialName("sentence_build") SENTENCE_BUILD("sentence_build"),
    @SerialName("retell") RETELL("retell");

    companion object {
        fun fromWire(value: String?): SpeakingTask? = entries.firstOrNull { it.wire == value }
    }
}

/**
 * What the learner is asked to do. [text] is what is shown: the passage to read, the question, the word to reverse, the
 * sentence parts (separated by " / ") or the text to remember. The answer key (accepted answers, model sentence, key
 * ideas) stays on the server until the learner has answered. For a re-tell, [prepSeconds] is how long the text stays
 * on screen before it disappears.
 */
@Serializable
data class SpeakingPrompt(
    val id: String,
    val task: SpeakingTask,
    val title: String,
    val text: String,
    val level: String,
    /** Exam codes where the task type appears (`docs/02`). */
    val exams: List<String> = emptyList(),
    val prepSeconds: Int,
    val responseSeconds: Int,
)

@Serializable
data class SpeakingPromptList(
    val prompts: List<SpeakingPrompt>,
    /** How many published prompts match in all. */
    val total: Int = prompts.size,
    /** The random order these prompts come from. Send it back with `offset = nextOffset` to continue the same order. */
    val seed: Long = 0,
    /** Where the next batch starts; null on the last one. */
    val nextOffset: Int? = null,
)

/** One measured criterion, 0–100 on the internal scale, with the plain fact it is based on. */
@Serializable
data class SpeakingCriterion(
    /** `fluency`, `vocabulary`, `amount` or `accuracy`. */
    val key: String,
    val label: String,
    val score: Int,
    val note: String,
)

/** How the audio looked, measured by the server from the recording (which is not kept). */
@Serializable
data class SpeechStats(
    val durationMs: Int,
    /** Silences of at least 0.7 s between stretches of speech. */
    val pauseCount: Int,
    val longestPauseMs: Int,
)

/** The result of one answer. An estimate: no exam score, and nothing here comes from a language model yet. */
@Serializable
data class SpeakingFeedback(
    val attemptId: String,
    val promptId: String,
    val task: SpeakingTask,
    val transcript: String,
    /** 0–100, the weighted mean of [criteria]. */
    val overall: Int,
    /** A CEFR band (A2 to C2) mapped from [overall]. Uncalibrated, so shown as an estimate. */
    val level: String,
    val criteria: List<SpeakingCriterion>,
    val stats: SpeechStats,
    val wordCount: Int,
    val wordsPerMinute: Int,
    /** Read aloud: how each word of the text came out. Empty for a topic. */
    val words: List<WordResult> = emptyList(),
    val extraWords: Int = 0,
    /** What this feedback cannot tell yet, so the screen can say it plainly. */
    val limits: List<String> = emptyList(),
    /** Quick tasks: whether the answer was right. Null where "right" does not apply. */
    val correct: Boolean? = null,
    /** Shown only now that the learner has answered: the accepted answers, the model sentence or the ideas that were missed. */
    val answerKey: List<String> = emptyList(),
)

@Serializable
data class SpeakingAttemptSummary(
    val id: String,
    val promptId: String,
    val task: SpeakingTask,
    val title: String,
    val overall: Int,
    val level: String,
    val transcript: String,
    /** ISO-8601 instant. */
    val createdAt: String,
)

@Serializable
data class SpeakingHistory(val attempts: List<SpeakingAttemptSummary>)
