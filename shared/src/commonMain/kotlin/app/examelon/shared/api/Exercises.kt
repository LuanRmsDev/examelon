package app.examelon.shared.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The skills practised with sets of questions. Listening and Speaking have their own features. */
@Serializable
enum class ExerciseSkill(val wire: String) {
    @SerialName("grammar") GRAMMAR("grammar"),
    @SerialName("vocabulary") VOCABULARY("vocabulary"),
    @SerialName("reading") READING("reading"),
    @SerialName("writing") WRITING("writing"),
    /** Listening & writing: listen, then write (dictation, missing words, word order). Needs audio on the items. */
    @SerialName("listen_write") LISTEN_WRITE("listen_write"),
    /** Reading & writing: read a text, then write about it (summary, reply, report). */
    @SerialName("read_write") READ_WRITE("read_write");

    companion object {
        fun fromWire(value: String?): ExerciseSkill? = entries.firstOrNull { it.wire == value }
    }
}

/**
 * How an item is shown and scored. The first four are scored like the Listening questions of the same name.
 * [ORDERING]: put the options in order (build a sentence, reorder paragraphs); the key is the ordered ids.
 * [DICTATION]: the learner listens to the item's audio and types it; scored word by word against the text in the key
 * ([app.examelon.shared.scoring.DictationScoring]).
 * [WRITTEN_RESPONSE]: the learner writes a text (essay, email, summary, graph description); it is assessed by rules
 * ([app.examelon.shared.scoring.WritingScoring]): the key lists the content points ([AnswerKey.slots]) and a model answer ([AnswerKey.correct]).
 */
@Serializable
enum class ExerciseEngine {
    MULTIPLE_CHOICE, TRUE_FALSE_NG, FILL_BLANKS, MATCHING, ORDERING, WRITTEN_RESPONSE, DICTATION,

    /** Select the words of the passage that answer the question (highlight the answer). The answer is the selected text. */
    HIGHLIGHT,

    /**
     * Tap any number of single words of the text in [ExerciseItem.prompt] (PTE Highlight Incorrect Words). The answer and the key are
     * word positions, counted from 0 in the text's words ([app.examelon.shared.exercise.ExerciseAnswers.passageWords]); scored by
     * [app.examelon.shared.scoring.SelectWordsScoring]: a point for each right word, minus one for each wrong one, never below 0.
     */
    SELECT_WORDS,
}

/** One question as the learner sees it before answering: no key and no explanation. */
@Serializable
data class ExerciseItem(
    val id: String,
    val engine: ExerciseEngine,
    val prompt: String,
    val options: List<ChoiceOption> = emptyList(),
    /** Labels of the gaps or of the items to match, one per slot. */
    val slotLabels: List<String> = emptyList(),
    /** How many options to pick in a multiple-answer question; 1 otherwise. */
    val selectCount: Int = 1,
    val maxScore: Int = 1,
    /** Written responses: the length asked for, in words (0 when the engine is not [ExerciseEngine.WRITTEN_RESPONSE]). */
    val minWords: Int = 0,
    val maxWords: Int = 0,
    /** Listening & writing: where the audio is (a CDN address, or a path on the API). Null when the item has no audio. */
    val audioUrl: String? = null,
    /** A picture the question is about, and a plain description of it for people who cannot see it. Null when the item has none. */
    val imageUrl: String? = null,
    val imageAlt: String? = null,
    /** Play only this stretch of [audioUrl], in milliseconds (one line of a conversation). Null: the whole recording. */
    val audioStartMs: Int? = null,
    val audioEndMs: Int? = null,
)

/** What the list and the cards show about a set, a short test on one topic or on one text. */
@Serializable
data class ExerciseSetSummary(
    val id: String,
    val skill: ExerciseSkill,
    val title: String,
    /** A topic code such as `tenses` or `collocations`. */
    val topic: String,
    val level: String,
    /** Exam codes (`docs/02`) whose tests have tasks like this. */
    val exams: List<String> = emptyList(),
    val itemCount: Int,
    val hasPassage: Boolean = false,
    val timeLimitSec: Int? = null,
)

@Serializable
data class ExerciseSetList(
    val sets: List<ExerciseSetSummary>,
    /** How many published sets match in all. */
    val total: Int = sets.size,
    /** The random order these sets come from; send it back with `offset = nextOffset` to continue. */
    val seed: Long = 0,
    val nextOffset: Int? = null,
)

/** A set with everything the learner needs to answer it. The keys stay on the server. */
@Serializable
data class ExerciseSet(
    val summary: ExerciseSetSummary,
    val instructions: String = "",
    /** The text to read (Reading sets). */
    val passage: String? = null,
    val items: List<ExerciseItem>,
)

@Serializable
data class FacetCount(val value: String, val count: Int)

/** The topics, levels and exams that have published sets, with counts, for the filters. */
@Serializable
data class ExerciseFacets(
    val topics: List<FacetCount>,
    val levels: List<FacetCount>,
    val exams: List<FacetCount>,
    val sets: Int = 0,
    val items: Int = 0,
    /** For each topic, the exams its published sets prepare for: Practice lists topics as task types with this line. */
    val topicExams: List<TopicExams> = emptyList(),
)

/** The exams a topic's published sets prepare for. */
@Serializable
data class TopicExams(val topic: String, val exams: List<String>)

@Serializable
data class ExerciseSubmit(
    /** `practice` or `exam`. */
    val mode: String,
    val answers: List<AnswerSubmission>,
    val durationSec: Int = 0,
)

/** What a learner sees about one item after answering it. */
@Serializable
data class ItemReview(
    val itemId: String,
    val earned: Double,
    val max: Double,
    val correct: Boolean,
    val answer: List<String>,
    val key: AnswerKey,
    val explanation: String,
    /** Written responses: what the rules found, one line each (what is good, what to improve). */
    val feedback: List<String> = emptyList(),
)

@Serializable
data class ExerciseResult(
    val attemptId: String,
    val setId: String,
    val earned: Double,
    val max: Double,
    /** 0–100, a raw score on this set. Not an exam score. */
    val percent: Int,
    val items: List<ItemReview>,
)

@Serializable
data class ExerciseAttemptSummary(
    val id: String,
    val setId: String,
    val title: String,
    val skill: ExerciseSkill,
    val percent: Int,
    val earned: Double,
    val max: Double,
    /** ISO-8601 instant. */
    val finishedAt: String,
)

@Serializable
data class ExerciseHistory(val attempts: List<ExerciseAttemptSummary>)
