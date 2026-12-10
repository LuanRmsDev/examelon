package app.examelon.server.speaking

import app.examelon.shared.api.SpeakingTask
import app.examelon.shared.scoring.SpeakingScoring
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What an author writes for one prompt. The same shape is used by the import bundle and the editor. */
@Serializable
class PromptFields(
    val id: String,
    val task: String,
    val title: String,
    val text: String,
    val level: String,
    val exams: List<String> = emptyList(),
    val prepSeconds: Int = 0,
    val responseSeconds: Int,
)

/** `content/speaking/speaking.json`: the text of the prompts, kept in git. */
@Serializable
class SpeakingBundle(val prompts: List<PromptFields>) {
    companion object {
        const val MAX_PROMPTS = 200
        private val json = Json { ignoreUnknownKeys = false }
        fun parse(text: String): SpeakingBundle = json.decodeFromString(serializer(), text)
    }

    /** Plain sentences, empty when every prompt passes the gate and the ids are unique. */
    fun problems(): List<String> = buildList {
        if (prompts.isEmpty()) add("The bundle has no prompts")
        if (prompts.size > MAX_PROMPTS) add("A bundle can hold at most $MAX_PROMPTS prompts")
        prompts.groupBy { it.id }.filter { it.value.size > 1 }.keys.forEach { add("Prompt id ${it.take(40)} is used twice") }
        prompts.forEach { addAll(SpeakingContent.problems(it)) }
    }
}

/** The one quality gate: import, editor and any loader all call this, so none can save what another refuses. */
object SpeakingContent {
    val ID = Regex("^[a-z0-9][a-z0-9-]{0,63}$")
    val EXAM_CODE = Regex("^[a-z0-9_]{1,40}$")
    val LEVELS = setOf("A2", "B1", "B2", "C1", "C2")
    const val MAX_TITLE = 120
    const val MAX_EXAMS = 12
    val READ_ALOUD_WORDS = 8..80
    val TOPIC_WORDS = 5..60
    val PREP_SECONDS = 0..60
    val RESPONSE_SECONDS = 10..120

    fun problems(p: PromptFields): List<String> = buildList {
        val at = "Prompt ${p.id.take(40)}"
        if (!ID.matches(p.id)) add("$at: the id must be lowercase letters, digits and hyphens, up to 64 characters")
        val task = SpeakingTask.fromWire(p.task)
        if (task == null) add("$at: the task must be read_aloud or speak_topic")
        if (p.title.isBlank() || p.title.length > MAX_TITLE) add("$at: the title is needed, up to $MAX_TITLE characters")
        if (p.level !in LEVELS) add("$at: the level must be one of ${LEVELS.joinToString()}")
        if (p.exams.size > MAX_EXAMS || p.exams.any { !EXAM_CODE.matches(it) }) add("$at: exams are at most $MAX_EXAMS codes of lowercase letters, digits and underscores")
        if (p.prepSeconds !in PREP_SECONDS) add("$at: preparation time must be ${PREP_SECONDS.first} to ${PREP_SECONDS.last} seconds")
        if (p.responseSeconds !in RESPONSE_SECONDS) add("$at: response time must be ${RESPONSE_SECONDS.first} to ${RESPONSE_SECONDS.last} seconds")
        // A very long text is refused before it is counted.
        if (p.text.length > 1_000) add("$at: the text is too long")
        else if (task != null) {
            val words = SpeakingScoring.wordsOf(p.text).size
            val allowed = if (task == SpeakingTask.READ_ALOUD) READ_ALOUD_WORDS else TOPIC_WORDS
            if (words !in allowed) add("$at: the text needs ${allowed.first} to ${allowed.last} words (it has $words)")
            // The time given must be enough to read the passage (at 2 words a second, a comfortable pace).
            if (task == SpeakingTask.READ_ALOUD && p.responseSeconds * 2 < words) add("$at: ${p.responseSeconds} seconds is too short to read $words words")
        }
    }
}
