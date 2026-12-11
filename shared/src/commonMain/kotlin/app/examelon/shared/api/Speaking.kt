package app.examelon.shared.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The Speaking task types in the first slice (`docs/06`: `read_aloud` and `speak_free_topic`). */
@Serializable
enum class SpeakingTask(val wire: String) {
    @SerialName("read_aloud") READ_ALOUD("read_aloud"),
    @SerialName("speak_topic") SPEAK_TOPIC("speak_topic");

    companion object {
        fun fromWire(value: String?): SpeakingTask? = entries.firstOrNull { it.wire == value }
    }
}

/** What the learner is asked to do. Read aloud shows the text to read; a topic shows the question to talk about. */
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
