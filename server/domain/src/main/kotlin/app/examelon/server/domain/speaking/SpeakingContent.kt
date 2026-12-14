package app.examelon.server.domain.speaking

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
    /**
     * The answer key, by task. Short answer and opposite: the accepted answers. Sentence build: the model sentence(s).
     * Re-tell: the key ideas, each written `what it says :: keyword|another keyword`. Other tasks: none.
     */
    val answers: List<String> = emptyList(),
)

/** The JSON files in `content/speaking`: the text of the prompts, kept in git. */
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
    const val MAX_ANSWER_CHARS = 200
    const val PARTS_SEPARATOR = " / "

    /** What each task type allows: words in the text, answers in the key, and the two times. */
    class Rule(val words: IntRange, val answers: IntRange, val prep: IntRange, val response: IntRange)

    val RULES = mapOf(
        SpeakingTask.READ_ALOUD to Rule(8..80, 0..0, 0..60, 10..120),
        SpeakingTask.SPEAK_TOPIC to Rule(5..60, 0..0, 0..60, 10..120),
        SpeakingTask.INTERVIEW to Rule(5..40, 0..0, 0..10, 15..60),
        SpeakingTask.CUE_CARD to Rule(20..80, 0..0, 30..60, 60..120),
        SpeakingTask.SITUATION to Rule(15..70, 0..0, 10..60, 20..90),
        SpeakingTask.SHORT_ANSWER to Rule(3..25, 1..8, 0..0, 5..30),
        SpeakingTask.OPPOSITE to Rule(1..3, 1..8, 0..0, 5..20),
        SpeakingTask.SENTENCE_BUILD to Rule(4..25, 1..4, 0..0, 10..40),
        SpeakingTask.RETELL to Rule(25..80, 3..8, 15..60, 20..90),
    )

    fun problems(p: PromptFields): List<String> = buildList {
        val at = "Prompt ${p.id.take(40)}"
        if (!ID.matches(p.id)) add("$at: the id must be lowercase letters, digits and hyphens, up to 64 characters")
        val task = SpeakingTask.fromWire(p.task)
        if (task == null) add("$at: the task must be one of ${SpeakingTask.entries.joinToString { it.wire }}")
        if (p.title.isBlank() || p.title.length > MAX_TITLE) add("$at: the title is needed, up to $MAX_TITLE characters")
        if (p.level !in LEVELS) add("$at: the level must be one of ${LEVELS.joinToString()}")
        if (p.exams.size > MAX_EXAMS || p.exams.any { !EXAM_CODE.matches(it) }) add("$at: exams are at most $MAX_EXAMS codes of lowercase letters, digits and underscores")
        if (task == null) return@buildList
        val rule = RULES.getValue(task)
        if (p.prepSeconds !in rule.prep) add("$at: for ${task.wire} the preparation time must be ${rule.prep.first} to ${rule.prep.last} seconds")
        if (p.responseSeconds !in rule.response) add("$at: for ${task.wire} the response time must be ${rule.response.first} to ${rule.response.last} seconds")
        // A very long text is refused before it is counted.
        if (p.text.length > 1_000) { add("$at: the text is too long"); return@buildList }
        val words = SpeakingScoring.wordsOf(p.text)
        if (words.size !in rule.words) add("$at: the text needs ${rule.words.first} to ${rule.words.last} words (it has ${words.size})")
        // The time given must be enough to read the passage (at 2 words a second, a comfortable pace).
        if (task == SpeakingTask.READ_ALOUD && p.responseSeconds * 2 < words.size) add("$at: ${p.responseSeconds} seconds is too short to read ${words.size} words")
        addAll(answerProblems(at, task, rule, words, p))
    }

    private fun answerProblems(at: String, task: SpeakingTask, rule: Rule, textWords: List<String>, p: PromptFields): List<String> = buildList {
        if (p.answers.size !in rule.answers) {
            add(if (rule.answers.last == 0) "$at: ${task.wire} has no answer key" else "$at: ${task.wire} needs ${rule.answers.first} to ${rule.answers.last} answers (it has ${p.answers.size})")
            return@buildList
        }
        if (p.answers.any { it.isBlank() || it.length > MAX_ANSWER_CHARS }) add("$at: each answer is needed, up to $MAX_ANSWER_CHARS characters")
        if (p.answers.distinct().size != p.answers.size) add("$at: an answer is listed twice")
        if (p.answers.any { it.length > MAX_ANSWER_CHARS }) return@buildList
        when (task) {
            SpeakingTask.SHORT_ANSWER, SpeakingTask.OPPOSITE ->
                if (p.answers.any { SpeakingScoring.wordsOf(it).size !in 1..6 }) add("$at: each answer is one to six words")
            SpeakingTask.SENTENCE_BUILD -> {
                val parts = p.text.split(PARTS_SEPARATOR).map { it.trim() }
                if (parts.size !in 3..8 || parts.any { it.isEmpty() }) add("$at: the sentence needs 3 to 8 parts separated by \"$PARTS_SEPARATOR\"")
                val shown = textWords.sorted()
                p.answers.filter { SpeakingScoring.wordsOf(it).sorted() != shown }.forEach { add("$at: the sentence \"${it.take(40)}\" does not use exactly the words of the parts") }
            }
            SpeakingTask.RETELL -> p.answers.forEach { idea ->
                val (label, keywords) = SpeakingScoring.parseIdea(idea)
                if (!idea.contains("::") || label.isEmpty() || keywords.isEmpty() || keywords.any { SpeakingScoring.wordsOf(it).size !in 1..4 }) {
                    add("$at: each idea is written \"what it says :: keyword|another keyword\" (keywords are one to four words)")
                }
            }
            else -> {}
        }
    }
}
