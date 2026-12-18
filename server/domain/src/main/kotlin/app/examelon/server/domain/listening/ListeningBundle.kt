package app.examelon.server.domain.listening

import app.examelon.server.domain.exercises.ExerciseContent
import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.Evidence
import app.examelon.shared.api.ListeningEngine
import app.examelon.shared.api.TranscriptSegment
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A folder of listening content: `listening.json` plus the audio files it names. Authored in `content/listening`
 * (no timings, no audio), completed by `tools/listening` (timings and durations), loaded by [LoadListeningKt].
 */
@Serializable
class ListeningBundle(val passages: List<BundlePassage>, val tests: List<BundleTest>) {
    companion object {
        /** Question types older apps cannot show: a recording that has one is for mock tests only, never in a practice test. */
        private val MOCK_ONLY = setOf(ListeningEngine.WRITTEN_RESPONSE, ListeningEngine.SELECT_WORDS)

        /** Question types whose prompt can be a whole transcript (gaps to fill, words to select). */
        private val LONG_PROMPTS = setOf(ListeningEngine.FILL_BLANKS, ListeningEngine.SELECT_WORDS)

        val ID = Regex("^[a-z0-9][a-z0-9-]{0,63}$")
        val TASK_TYPE = Regex("^[a-z][a-z_]{0,39}$")
        val IMAGE_FILE = Regex("^[a-z0-9][a-z0-9-]{0,63}\\.(jpg|png|webp)$")
        val LEVELS = setOf("A1", "A2", "B1", "B2", "C1", "C2")
        const val MAX_PASSAGES = 100
        private val json = Json { ignoreUnknownKeys = false }
        fun parse(text: String): ListeningBundle = json.decodeFromString(serializer(), text)
    }

    /**
     * The quality gate: everything a published item must have. [built] also demands what the audio step adds
     * (a recording, its length, timings that fit). [onServer] are recordings already on the server that a test may use
     * without carrying them, with their question types. Returns plain sentences, empty when the content is fine.
     */
    fun problems(built: Boolean, onServer: Map<String, Set<ListeningEngine>> = emptyMap()): List<String> = buildList {
        val ids = passages.map { it.id }
        // Ids end up in URLs, object names and the audit log: keep them plain.
        (ids + passages.flatMap { p -> p.questions.map { it.id } } + tests.map { it.id }).filterNot { ID.matches(it) }
            .forEach { add("The id \"${it.take(40)}\" must be lowercase letters, digits and hyphens, up to 64 characters") }
        if (passages.size > MAX_PASSAGES) add("A bundle can hold at most $MAX_PASSAGES recordings")
        ids.groupBy { it }.filter { it.value.size > 1 }.keys.forEach { add("Passage id $it is used twice") }
        val questionIds = passages.flatMap { p -> p.questions.map { it.id } }
        questionIds.groupBy { it }.filter { it.value.size > 1 }.keys.forEach { add("Question id $it is used twice") }
        for (p in passages) {
            val at = "Passage ${p.id}"
            if (p.title.isBlank() || p.title.length > 120) add("$at needs a title of up to 120 characters")
            if (!TASK_TYPE.matches(p.taskType)) add("$at has an invalid task type (lowercase letters and underscores)")
            if (p.accent.isBlank() || p.accent.length > 64) add("$at needs an accent of up to 64 characters")
            if (p.cefrLevel !in LEVELS) add("$at has the level ${p.cefrLevel.take(10)}; use ${LEVELS.joinToString()}")
            if (p.topics.size > 10 || p.topics.any { it.isBlank() || it.length > 40 }) add("$at has at most 10 topics of up to 40 characters")
            if (p.transcript.size > 200 || p.transcript.any { it.text.length > 800 || (it.speaker?.length ?: 0) > 40 }) add("$at has too many transcript lines or a line that is too long")
            if (p.questions.size > 40) add("$at has more than 40 questions")
            if (p.transcript.isEmpty() || p.transcript.any { it.text.isBlank() }) add("$at has no transcript or a blank line")
            if (p.questions.isEmpty()) add("$at has no questions")
            if ((p.image == null) != (p.imageAlt.isNullOrBlank())) add("$at needs both an image and its imageAlt text, or neither")
            if (p.image != null && !IMAGE_FILE.matches(p.image)) add("$at has an image name that is not lowercase letters, digits and hyphens ending in .jpg, .png or .webp")
            if ((p.imageAlt?.length ?: 0) > 300) add("$at has an imageAlt of more than 300 characters")
            if (built) {
                if (p.audio.isNullOrBlank()) add("$at has no audio file")
                if (p.durationMs <= 0) add("$at has no duration")
                if (p.transcript.any { it.endMs <= it.startMs || it.endMs > p.durationMs }) add("$at has transcript timings outside its audio")
            }
            for (q in p.questions) {
                val qa = "Question ${q.id}"
                if (q.prompt.length > (if (q.engine in LONG_PROMPTS) 1500 else 500) || q.explanation.length > 1500 || q.options.size > 10 || q.options.any { it.text.length > 300 || it.id.length > 16 } ||
                    q.slotLabels.size > 20 || q.key.slots.size > 20 || q.key.slots.any { s -> s.size > 12 || s.any { it.length > 300 } }) add("$qa has a text or a list that is too long")
                if (q.explanation.isBlank()) add("$qa has no explanation")
                if (q.prompt.isBlank()) add("$qa has no prompt")
                val ev = q.evidence
                val lines = q.evidenceLines
                if (ev == null && !built) {
                    if (lines == null || lines.size != 2 || lines[0] > lines[1] || lines[0] < 0 || lines[1] >= p.transcript.size) add("$qa needs evidenceLines pointing at its transcript lines")
                } else if (ev == null) add("$qa has no evidence span")
                else if (ev.endMs <= ev.startMs || (built && ev.endMs > p.durationMs)) add("$qa has an evidence span that does not fit the audio")
                when (q.engine) {
                    ListeningEngine.MULTIPLE_CHOICE, ListeningEngine.TRUE_FALSE_NG -> {
                        val optionIds = q.options.map { it.id }
                        if (optionIds.size < 2 || optionIds.toSet().size != optionIds.size) add("$qa needs at least two options with different ids")
                        if (q.key.correct.isEmpty() || !optionIds.containsAll(q.key.correct)) add("$qa has a key that is not among its options")
                        if (q.selectCount != q.key.correct.size) add("$qa asks for ${q.selectCount} picks but its key has ${q.key.correct.size}")
                    }
                    ListeningEngine.FILL_BLANKS -> if (q.key.slots.isEmpty() || q.key.slots.any { s -> s.isEmpty() || s.any { it.isBlank() } }) add("$qa has an empty gap answer")
                    ListeningEngine.MATCHING -> {
                        val optionIds = q.options.map { it.id }
                        if (q.key.slots.isEmpty() || q.key.slots.any { it.size != 1 || it[0] !in optionIds }) add("$qa has a matching answer that is not an option")
                        if (q.slotLabels.size != q.key.slots.size) add("$qa needs one label per slot")
                    }
                    ListeningEngine.DICTATION -> if (q.key.slots.singleOrNull()?.any { it.isNotBlank() } != true) add("$qa needs the sentence as its key")
                    // The key's slots are the points a good answer covers (each a list of words that show it); none is allowed.
                    ListeningEngine.WRITTEN_RESPONSE -> if (q.key.slots.any { s -> s.isEmpty() || s.any { it.isBlank() } }) add("$qa has an empty content point")
                    // The prompt is the transcript as shown, with the words that differ; the key is their positions.
                    ListeningEngine.SELECT_WORDS -> {
                        if (q.options.isNotEmpty()) add("$qa is a select-words question: its text is the prompt, it has no options")
                        ExerciseContent.selectWordsProblem(q.prompt, q.key.correct)?.let { add("$qa: $it") }
                        if (q.maxScore != q.key.correct.size) add("$qa: maxScore must be the number of changed words, ${q.key.correct.size}")
                    }
                }
            }
        }
        for (t in tests) {
            if (t.parts.isEmpty()) add("Test ${t.id} has no parts")
            t.parts.filter { it.passageId !in ids && it.passageId !in onServer }.forEach { add("Test ${t.id} uses the unknown passage ${it.passageId}") }
            // Listening practice tests go to apps that may not know written answers: those recordings are for mock tests only.
            t.parts.filter { part ->
                passages.any { p -> p.id == part.passageId && p.questions.any { it.engine in MOCK_ONLY } } ||
                    onServer[part.passageId].orEmpty().any { it in MOCK_ONLY }
            }
                .forEach { add("Test ${t.id} uses ${it.passageId}, which asks for a written answer or selected words: such recordings are only for mock tests") }
            if (t.kind != "full" && t.kind != "mini") add("Test ${t.id} has the kind ${t.kind}")
        }
    }

    fun storedPassages(status: String = "published", imageKey: (BundlePassage) -> String? = { null }, audioKey: (BundlePassage) -> String): List<StoredPassage> = passages.map {
        StoredPassage(
            it.id, it.taskType, it.title, it.accent, it.cefrLevel, it.topics, it.transcript.map { l -> TranscriptSegment(l.startMs, l.endMs, l.text, l.speaker) },
            audioKey(it), it.durationMs, status, imageKey(it), it.imageAlt.takeIf { _ -> it.image != null },
        )
    }

    fun storedQuestions(): List<StoredQuestion> = passages.flatMap { p ->
        p.questions.mapIndexed { i, q ->
            StoredQuestion(q.id, p.id, i + 1, q.engine, q.prompt, q.options, q.slotLabels, q.selectCount, q.key, q.explanation, q.evidence, q.maxScore)
        }
    }

    fun storedTests(status: String = "published"): List<StoredTest> = tests.map {
        StoredTest(it.id, it.exam, it.title, it.kind, it.timeLimitSec, it.formatVersion, it.parts, status)
    }
}

@Serializable
class BundlePassage(
    val id: String,
    val taskType: String,
    val title: String,
    val accent: String,
    val cefrLevel: String,
    val topics: List<String> = emptyList(),
    val transcript: List<BundleLine>,
    /** File name inside the bundle's `audio` folder. Added by the audio step. */
    val audio: String? = null,
    val durationMs: Int = 0,
    val questions: List<BundleQuestion>,
    /** File name inside the bundle's `images` folder, and what the picture shows in words. Both or neither. */
    val image: String? = null,
    val imageAlt: String? = null,
)

/** One line of a recording. The audio step fills in the timings. */
@Serializable
class BundleLine(val text: String, val speaker: String? = null, val startMs: Int = 0, val endMs: Int = 0)

@Serializable
class BundleQuestion(
    val id: String,
    val engine: ListeningEngine,
    val prompt: String,
    val options: List<ChoiceOption> = emptyList(),
    val slotLabels: List<String> = emptyList(),
    val selectCount: Int = 1,
    val key: AnswerKey,
    val explanation: String,
    val evidence: Evidence? = null,
    /** First and last transcript line (0-based) that hold the answer. The audio step turns them into [evidence]. */
    val evidenceLines: List<Int>? = null,
    val maxScore: Int = 1,
)

@Serializable
class BundleTest(
    val id: String,
    val exam: String,
    val title: String,
    val kind: String,
    val timeLimitSec: Int? = null,
    val formatVersion: String? = null,
    val parts: List<StoredPart>,
)
