package app.examelon.shared.exam.pte

import app.examelon.shared.exam.ExamProfile
import app.examelon.shared.exam.ExamSection
import app.examelon.shared.exam.ExamTask
import app.examelon.shared.level.Cefr
import app.examelon.shared.level.SkillEstimate
import kotlin.math.roundToInt

/**
 * PTE Academic as Pearson's *Score Guide, Test Taker* (July 2025) and its test format pages describe it (checked 2026-12): 22 question
 * types in three parts, scored 10 to 90 for Listening, Reading, Speaking and Writing, with an overall score. The counts and timers are
 * Pearson's; the four sections are ours: Part 1 (Speaking and Writing) becomes a Speaking section and a Writing section, which keeps
 * the real order because its speaking questions all come first (`exams/pte-academic/README.md`, "Decisions").
 */
object PteAcademic {
    const val CODE = "pte_academic"

    /** Levels the items are drawn from. A1 is left out: the scale starts at A2 and our content starts there. */
    private val ALL = listOf("A2", "B1", "B2", "C1")

    /**
     * One test at the middle of each official range. Speaking and Writing take the time of their questions (each has its own timer
     * in the real test); Reading and Listening have one clock for the part, as in the real test.
     */
    val profile = ExamProfile(
        code = CODE,
        title = "PTE Academic",
        checked = "2026-12",
        sections = listOf(
            ExamSection(
                // Read Aloud 6 × (35 s + 40 s); Repeat Sentence 10 × (7 s + 15 s); Describe Image 5 × (25 s + 40 s); Retell Lecture
                // 2 × (90 s + 10 s + 40 s); Answer Short Question 5 × (6 s + 10 s); Summarize Group Discussion 2 × (3 min + 10 s +
                // 2 min); Respond to a Situation 2 × (20 s + 10 s + 40 s). That is 35 min 15 s, given as 36 whole minutes.
                "speaking", "Speaking", seconds = 36 * 60, audioPlays = 1,
                tasks = listOf(
                    ExamTask(
                        "read_aloud", "Read Aloud", 6, listOf("B2", "C1"), itemSeconds = 40, prepSeconds = 35, speakingTask = "read_aloud", alsoCounts = "reading",
                        instructions = "Read the text aloud, as naturally and clearly as you can. You have 35 seconds to get ready, then 40 seconds to read.",
                    ),
                    ExamTask("listen_repeat", "Repeat Sentence", 10, ALL, itemSeconds = 15, alsoCounts = "listening"),
                    ExamTask(
                        "describe_image", "Describe Image", 5, ALL, itemSeconds = 40, prepSeconds = 25, photo = true, speakingTask = "retell",
                        instructions = "Look at the image. You have 25 seconds to study it, then 40 seconds to describe it in detail: the main features, the trends and what they show.",
                    ),
                    ExamTask(
                        "retell_lecture", "Retell Lecture", 2, ALL, itemSeconds = 40, prepSeconds = 10, listenFirst = true, speakingTask = "retell", alsoCounts = "listening",
                        instructions = "Listen to the lecture. After it, you have 10 seconds to get ready, then 40 seconds to retell it in your own words.",
                    ),
                    ExamTask(
                        "answer_short_question", "Answer Short Question", 5, ALL, itemSeconds = 10, listenFirst = true, speakingTask = "short_answer", alsoCounts = "listening",
                        instructions = "Listen to the question and answer it in a word or a few words. Recording starts when the question ends.",
                    ),
                    ExamTask(
                        "summarize_group_discussion", "Summarize Group Discussion", 2, ALL, itemSeconds = 120, prepSeconds = 10,
                        listenFirst = true, speakingTask = "retell", alsoCounts = "listening",
                        instructions = "Listen to the discussion. After it, you have 10 seconds to get ready, then 2 minutes to summarize what each speaker said.",
                    ),
                    ExamTask(
                        "respond_to_situation", "Respond to a Situation", 2, ALL, itemSeconds = 40, prepSeconds = 10, speakingTask = "situation",
                        instructions = "Read the situation and respond to it as if you were speaking to the person. You have 10 seconds to get ready, then 40 seconds to answer.",
                    ),
                ),
            ),
            ExamSection(
                // Summarize Written Text 2 × 10 min; Write Essay 20 min.
                "writing", "Writing", seconds = 2 * 600 + 1200,
                tasks = listOf(
                    ExamTask(
                        "summarize_written_text", "Summarize Written Text", 2, ALL, itemSeconds = 600, alsoCounts = "reading",
                        instructions = "Read the passage and summarize it in one sentence of 5 to 75 words. You have 10 minutes.",
                    ),
                    ExamTask(
                        "write_essay", "Write Essay", 1, ALL, itemSeconds = 1200, minWords = 200, maxWords = 300,
                        instructions = "Write an essay of 200 to 300 words on the topic. You have 20 minutes.",
                    ),
                ),
            ),
            ExamSection(
                // The part's own clock: 23 to 30 minutes.
                "reading", "Reading", seconds = 27 * 60,
                tasks = listOf(
                    // Five texts of four gaps: one choice per gap, under the shared text.
                    ExamTask("rw_fill_in_the_blanks", "Reading and Writing: Fill in the Blanks", 20, ALL),
                    ExamTask("reading_multiple_answers", "Multiple Choice, Multiple Answers", 2, ALL),
                    ExamTask("reorder_paragraphs", "Reorder Paragraphs", 2, ALL),
                    ExamTask("fill_in_the_blanks", "Fill in the Blanks", 4, ALL),
                    ExamTask("reading_single_answer", "Multiple Choice, Single Answer", 2, ALL),
                ),
            ),
            ExamSection(
                // The part's own clock: 31 to 39 minutes, with Summarize Spoken Text's 10 minutes inside it.
                "listening", "Listening", seconds = 35 * 60, audioPlays = 1,
                tasks = listOf(
                    ExamTask(
                        "summarize_spoken_text", "Summarize Spoken Text", 1, ALL, itemSeconds = 600, alsoCounts = "writing", minWords = 50, maxWords = 70,
                        instructions = "Listen to the recording, then summarize it in 50 to 70 words. It plays once. You have 10 minutes.",
                    ),
                    ExamTask("listening_multiple_answers", "Multiple Choice, Multiple Answers", 2, ALL),
                    ExamTask(
                        "listening_fill_in_the_blanks", "Fill in the Blanks", 2, ALL, alsoCounts = "writing",
                        instructions = "Type the missing word in each gap of the transcript as you listen. The recording plays once.",
                    ),
                    ExamTask("highlight_correct_summary", "Highlight Correct Summary", 2, ALL, alsoCounts = "reading"),
                    ExamTask("listening_single_answer", "Multiple Choice, Single Answer", 2, ALL),
                    ExamTask("select_missing_word", "Select Missing Word", 1, ALL),
                    ExamTask(
                        "highlight_incorrect_words", "Highlight Incorrect Words", 2, ALL, alsoCounts = "reading",
                        instructions = "Read the transcript as you listen. Tap each word that is different from what the speaker says. A wrong tap costs a point.",
                    ),
                    ExamTask(
                        "write_from_dictation", "Write from Dictation", 3, ALL, alsoCounts = "writing",
                        instructions = "Type the sentence exactly as you hear it. It plays once.",
                    ),
                ),
            ),
        ),
    )

    const val MIN = 10
    const val MAX = 90

    /** How far either side of an estimate a learner's real score could plausibly be. Pearson publishes no range; it is ours. */
    const val RANGE = 3

    /**
     * Where each CEFR level starts on the scale (Score Guide, July 2025, page 11, read against the chart's scale): A2 30, B1 43,
     * B2 59, C1 76, C2 85. Below 30 is below A2; A1 takes that stretch here.
     */
    private val BANDS = listOf(
        Band(Cefr.A1, 10, 29, "below A2"), Band(Cefr.A2, 30, 42, "A2"), Band(Cefr.B1, 43, 58, "B1"),
        Band(Cefr.B2, 59, 75, "B2"), Band(Cefr.C1, 76, 84, "C1"), Band(Cefr.C2, 85, 90, "C2"),
    )

    private class Band(val level: Cefr, val low: Int, val high: Int, val label: String)

    /** A score with the range it could fall in, and its CEFR label from Pearson's alignment ("B2", or "below A2" under 30). */
    data class Score(val best: Int, val low: Int, val high: Int, val cefrLabel: String)

    /** The four communicative skills scores and the overall score. */
    data class Result(val skills: Map<String, Score>, val overall: Score)

    /** The skills in the order the score report lists them. */
    val SKILL_ORDER = listOf("listening", "reading", "speaking", "writing")

    /** The CEFR label of a PTE score, from Pearson's alignment. */
    fun cefrLabel(score: Int): String = BANDS.last { score >= it.low || it === BANDS.first() }.label

    /** A PTE score from a CEFR estimate: the start of the level's band, moved through the band by how far through the level the estimate is. */
    fun scaleScore(estimate: SkillEstimate): Int {
        val band = BANDS.first { it.level == estimate.cefr }
        val through = ((estimate.score - estimate.cefr.start).toDouble() / estimate.cefr.width).coerceIn(0.0, 1.0)
        return (band.low + (band.high - band.low) * through).roundToInt().coerceIn(band.low, band.high)
    }

    private fun score(best: Int) = Score(best, (best - RANGE).coerceAtLeast(MIN), (best + RANGE).coerceAtMost(MAX), cefrLabel(best))

    /**
     * The report for a test: reading, listening and writing from their own estimates, speaking from the mean of the speaking measures,
     * and the overall score as the average of the four, rounded. Pearson's overall is not a plain average and its formula is not
     * published, so the result says this one is ours (`exams/pte-academic/README.md`, decision 7). Null when a skill was not measured.
     */
    fun result(skills: Map<String, SkillEstimate>): Result? {
        val speaking = listOfNotNull(skills["pronunciation"], skills["fluency"], skills["speaking"])
            .takeIf { it.isNotEmpty() }?.map { it.score }?.average()?.roundToInt()?.let { SkillEstimate(it, Cefr.from(it)) }
        val estimates = mapOf("listening" to skills["listening"], "reading" to skills["reading"], "speaking" to speaking, "writing" to skills["writing"])
        val scores = estimates.mapValues { (_, e) -> scaleScore(e ?: return null) }
        return Result(scores.mapValues { score(it.value) }, score(scores.values.average().roundToInt().coerceIn(MIN, MAX)))
    }
}
