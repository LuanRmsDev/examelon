package app.examelon.server.domain.exercises

import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.exercise.ExerciseAnswers
import app.examelon.shared.scoring.HighlightScoring
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One question as an author writes it, with its key and explanation. */
@Serializable
class ItemFields(
    /** Unique inside the set (`q1`, `q2`, ...). */
    val id: String,
    val engine: ExerciseEngine,
    val prompt: String,
    val options: List<ChoiceOption> = emptyList(),
    val slotLabels: List<String> = emptyList(),
    val selectCount: Int = 1,
    val maxScore: Int = 1,
    /** Written responses: the length asked for. */
    val minWords: Int = 0,
    val maxWords: Int = 0,
    /** Listening & writing: the Listen & repeat clip whose audio the learner hears. */
    val audioClipId: String? = null,
    /** Choice and ordering: [AnswerKey.correct]. Typed and matching: [AnswerKey.slots]. Ordering alternatives: [AnswerKey.slots]. */
    val key: AnswerKey,
    val explanation: String,
    /** A question of a long recording: where in it the answer is heard, so a task can play only that stretch. Not part of a set's JSON. */
    val audioStartMs: Int? = null,
    val audioEndMs: Int? = null,
)

/** What an author writes for one set. The same shape is the import bundle's and the editor's. */
@Serializable
class SetFields(
    val id: String,
    val skill: String,
    val title: String,
    val topic: String,
    val level: String,
    val exams: List<String> = emptyList(),
    val instructions: String = "",
    val passage: String? = null,
    val timeLimitSec: Int? = null,
    val items: List<ItemFields>,
)

/** The JSON files in the folder `content/exercises`: the text of the sets, kept in git. */
@Serializable
class ExerciseBundle(val sets: List<SetFields>) {
    companion object {
        const val MAX_SETS = 100
        private val json = Json { ignoreUnknownKeys = false }
        fun parse(text: String): ExerciseBundle = json.decodeFromString(serializer(), text)
    }

    fun problems(): List<String> = buildList {
        if (sets.isEmpty()) add("The bundle has no sets")
        if (sets.size > MAX_SETS) add("A bundle can hold at most $MAX_SETS sets")
        sets.groupBy { it.id }.filter { it.value.size > 1 }.keys.forEach { add("Set id ${it.take(40)} is used twice") }
        sets.forEach { addAll(ExerciseContent.problems(it)) }
    }
}

/** The one quality gate: import, editor and publishing all call this, so none can save what another refuses. */
object ExerciseContent {
    val ID = Regex("^[a-z0-9][a-z0-9-]{0,63}$")
    val CLIP_ID = Regex("^[a-z0-9][a-z0-9-]{0,39}$")
    val ITEM_ID = Regex("^[a-z0-9][a-z0-9-]{0,15}$")
    val TOPIC = Regex("^[a-z0-9_]{1,40}$")
    val EXAM_CODE = Regex("^[a-z0-9_]{1,40}$")
    val LEVELS = setOf("A2", "B1", "B2", "C1", "C2")
    val TFNG_IDS = listOf("true", "false", "ng")
    const val GAP = "___"
    const val MAX_TITLE = 120
    const val MAX_EXAMS = 12
    const val MAX_ITEMS = 60
    const val MAX_PASSAGE_WORDS = 900
    const val MAX_PROMPT = 600
    const val MAX_EXPLANATION = 500
    /** A paragraph with words to complete (DET Read and Complete) has many gaps; anything else has a few. */
    const val MAX_GAPS = 20

    /**
     * Topics whose sets are for mock tests only: Practice does not list or open them. They hold question types older apps cannot
     * show (Highlight the Answer, Select Words), and a set with such a question must use one of these topics.
     */
    val MOCK_ONLY_TOPICS = setOf("det_interactive_reading")
    val MOCK_ONLY_ENGINES = setOf(ExerciseEngine.HIGHLIGHT, ExerciseEngine.SELECT_WORDS)

    fun problems(s: SetFields): List<String> = buildList {
        val at = "Set ${s.id.take(40)}"
        fun bad(message: String) = add("$at: $message")
        if (!ID.matches(s.id)) bad("the id must be lowercase letters, digits and hyphens")
        if (ExerciseSkill.fromWire(s.skill) == null) bad("unknown skill")
        if (s.title.isBlank() || s.title.length > MAX_TITLE) bad("the title needs 1 to $MAX_TITLE characters")
        if (!TOPIC.matches(s.topic)) bad("the topic must be lowercase letters, digits and underscores")
        if (s.level !in LEVELS) bad("the level must be one of ${LEVELS.joinToString()}")
        if (s.exams.size > MAX_EXAMS || s.exams.any { !EXAM_CODE.matches(it) }) bad("the exams must be exam codes, at most $MAX_EXAMS")
        if (s.instructions.length > 400) bad("the instructions are too long")
        if (s.timeLimitSec != null && s.timeLimitSec !in 30..7200) bad("the time limit must be 30 to 7200 seconds")
        val passage = s.passage?.trim()
        val skill = ExerciseSkill.fromWire(s.skill)
        if ((skill == ExerciseSkill.READING || skill == ExerciseSkill.READ_WRITE) && passage.isNullOrEmpty()) bad("a reading set needs a passage")
        if (skill == ExerciseSkill.READ_WRITE && s.items.any { it.engine != ExerciseEngine.WRITTEN_RESPONSE }) bad("a reading and writing set has written responses only")
        if (skill == ExerciseSkill.LISTEN_WRITE && s.items.any { it.audioClipId == null }) bad("every listening and writing item needs an audio clip")
        if (skill != ExerciseSkill.LISTEN_WRITE && s.items.any { it.audioClipId != null }) bad("only listening and writing items have audio")
        if (passage != null && passage.split(Regex("\\s+")).size > MAX_PASSAGE_WORDS) bad("the passage has more than $MAX_PASSAGE_WORDS words")
        if (s.items.isEmpty() || s.items.size > MAX_ITEMS) bad("a set needs 1 to $MAX_ITEMS items")
        s.items.groupBy { it.id }.filter { it.value.size > 1 }.keys.forEach { bad("the item id $it is used twice") }
        s.items.forEach { addAll(itemProblems(s.id, it)) }
        if (s.items.any { it.engine in MOCK_ONLY_ENGINES } && s.topic !in MOCK_ONLY_TOPICS) bad("a highlight or select-words question is for mock tests only: use one of the topics ${MOCK_ONLY_TOPICS.joinToString()}")
        // Each accepted highlight must be words of the passage, in order, or the learner could never select it.
        val passageWords = HighlightScoring.words(passage.orEmpty()).joinToString(" ", " ", " ")
        for (q in s.items.filter { it.engine == ExerciseEngine.HIGHLIGHT }) {
            if (passage.isNullOrEmpty()) bad("item ${q.id.take(16)}: a highlight question needs the passage")
            else if (q.key.slots.firstOrNull().orEmpty().any { span -> HighlightScoring.words(span).joinToString(" ", " ", " ") !in passageWords }) {
                bad("item ${q.id.take(16)}: every accepted highlight must be words of the passage, in order")
            }
        }
    }

    /** What is wrong with a select-words key: it must name 1 to 10 different word positions of the [text]. Null when it is sound. */
    fun selectWordsProblem(text: String, key: List<String>): String? {
        val words = ExerciseAnswers.passageWords(text).size
        val at = key.map { it.toIntOrNull() }
        return when {
            key.isEmpty() || key.size > 10 -> "the key needs 1 to 10 word positions"
            at.any { it == null || it !in 0 until words } -> "every word position in the key must be a word of the prompt (counted from 0)"
            at.toSet().size != at.size -> "the key names a word position twice"
            else -> null
        }
    }

    private fun itemProblems(setId: String, q: ItemFields): List<String> = buildList {
        val at = "Set ${setId.take(40)}, item ${q.id.take(16)}"
        fun bad(message: String) = add("$at: $message")
        if (!ITEM_ID.matches(q.id)) bad("the item id must be lowercase letters, digits and hyphens")
        if (q.prompt.isBlank() || q.prompt.length > MAX_PROMPT) bad("the prompt needs 1 to $MAX_PROMPT characters")
        if (q.explanation.isBlank() || q.explanation.length > MAX_EXPLANATION) bad("the explanation needs 1 to $MAX_EXPLANATION characters")
        if (q.maxScore !in 1..10) bad("maxScore must be 1 to 10")
        if (q.audioClipId != null && !CLIP_ID.matches(q.audioClipId)) bad("the audio clip id is not valid")
        if (q.engine != ExerciseEngine.WRITTEN_RESPONSE && (q.minWords != 0 || q.maxWords != 0)) bad("only a written response has a word range")
        val ids = q.options.map { it.id }
        if (ids.toSet().size != ids.size) bad("the option ids must be unique")
        if (q.options.any { it.id.isBlank() || it.id.length > 16 || it.text.isBlank() || it.text.length > 300 }) bad("every option needs an id (up to 16 characters) and text (up to 300)")
        val normalizedTexts = q.options.map { it.text.trim().lowercase() }
        if (q.engine != ExerciseEngine.TRUE_FALSE_NG && normalizedTexts.toSet().size != normalizedTexts.size) bad("two options read the same")
        when (q.engine) {
            ExerciseEngine.MULTIPLE_CHOICE -> {
                if (q.options.size !in 2..8) bad("a choice item needs 2 to 8 options")
                if (q.key.correct.isEmpty() || q.key.correct.any { it !in ids } || q.key.correct.toSet().size != q.key.correct.size) bad("the key must name existing options once each")
                if (q.selectCount != q.key.correct.size) bad("selectCount must equal the number of right options")
                if (q.key.correct.size >= q.options.size) bad("not every option can be right")
            }
            ExerciseEngine.TRUE_FALSE_NG -> {
                if (ids != TFNG_IDS) bad("a true/false/not given item needs the options true, false, ng in that order")
                if (q.key.correct.size != 1 || q.key.correct.single() !in TFNG_IDS) bad("the key must be one of true, false, ng")
            }
            ExerciseEngine.FILL_BLANKS -> {
                val slots = q.key.slots
                if (slots.isEmpty() || slots.size > MAX_GAPS) bad("a typed item needs 1 to $MAX_GAPS gaps")
                if (slots.any { it.isEmpty() || it.any { a -> a.isBlank() || a.length > 120 } }) bad("every gap needs at least one accepted answer of up to 120 characters")
                val gaps = Regex(Regex.escape(GAP)).findAll(q.prompt).count()
                if (q.slotLabels.isEmpty()) {
                    if (gaps != slots.size) bad("the prompt must have exactly one $GAP for each gap")
                } else if (q.slotLabels.size != slots.size) bad("slotLabels must have one label for each gap")
                if (q.options.isNotEmpty()) bad("a typed item has no options")
            }
            ExerciseEngine.MATCHING -> {
                val slots = q.key.slots
                if (q.options.size !in 2..12) bad("a matching item needs 2 to 12 options")
                if (slots.size !in 2..12 || q.slotLabels.size != slots.size) bad("a matching item needs 2 to 12 labelled slots")
                if (slots.any { it.size != 1 || it.single() !in ids }) bad("each slot must have one right option")
            }
            ExerciseEngine.SELECT_WORDS -> {
                if (q.options.isNotEmpty()) bad("a select-words question has no options: its text is the prompt")
                selectWordsProblem(q.prompt, q.key.correct)?.let { bad(it) }
            }
            ExerciseEngine.HIGHLIGHT -> {
                if (q.options.isNotEmpty()) bad("a highlight question has no options")
                val spans = q.key.slots.firstOrNull().orEmpty()
                if (q.key.slots.size != 1 || spans.isEmpty() || spans.size > 6 || spans.any { it.isBlank() || it.length > 300 }) {
                    bad("the key needs one slot with 1 to 6 accepted highlights of up to 300 characters, the best first")
                }
            }
            ExerciseEngine.DICTATION -> {
                if (q.options.isNotEmpty()) bad("a dictation has no options")
                if (q.audioClipId == null) bad("a dictation needs an audio clip")
                if (q.key.correct.size != 1 || q.key.correct.single().isBlank() || q.key.correct.single().length > 400) bad("the key needs the sentence heard, up to 400 characters")
                if (q.key.slots.any { it.size != 1 || it.single().isBlank() || it.single().length > 400 }) bad("each other accepted text is one sentence up to 400 characters")
            }
            ExerciseEngine.WRITTEN_RESPONSE -> {
                if (q.options.isNotEmpty()) bad("a written response has no options")
                if (q.minWords !in 5..800 || q.maxWords !in q.minWords..1000) bad("the word range must be 5 to 800 words at least and a maximum not below it (up to 1000)")
                if (q.key.slots.isEmpty() || q.key.slots.size > 8) bad("a written response needs 1 to 8 content points")
                if (q.key.slots.any { it.isEmpty() || it.size > 12 || it.any { w -> w.isBlank() || w.length > 60 } }) bad("every content point needs 1 to 12 words of up to 60 characters")
                if (q.key.correct.size != 1 || q.key.correct.single().isBlank() || q.key.correct.single().length > 2500) bad("the key needs one model answer of up to 2500 characters")
                if (q.maxScore != 10) bad("a written response is worth 10 points")
            }
            ExerciseEngine.ORDERING -> {
                if (q.options.size !in 3..12) bad("an ordering item needs 3 to 12 pieces")
                val orders = listOf(q.key.correct) + q.key.slots
                if (orders.any { it.sorted() != ids.sorted() }) bad("every accepted order must use each piece exactly once")
                if (q.key.correct == ids) bad("the pieces must be shuffled, not already in order")
            }
        }
    }
}
