package app.examelon.shared.exam.toeic

import app.examelon.shared.exam.ExamProfile
import app.examelon.shared.exam.ExamSection
import app.examelon.shared.exam.ExamTask
import app.examelon.shared.level.Cefr
import app.examelon.shared.level.SkillEstimate
import kotlin.math.roundToInt

/**
 * The TOEIC Listening & Reading test (ETS): 200 multiple-choice questions in two timed sections, Listening then Reading, each
 * scored 5 to 495 and added up to 10 to 990. The parts and their sizes are ETS's (the IIBC format page, `docs/02`, checked 2026-12).
 * Every recording plays once and there is no going back. The scale is ETS's; the way a result becomes a score is our estimate.
 */
object ToeicLr {
    const val CODE = "toeic_lr"
    private val ALL = listOf("A2", "B1", "B2", "C1")

    val profile = ExamProfile(
        code = CODE,
        title = "TOEIC Listening & Reading",
        checked = "2026-12",
        // its CEFR table stops at C1, so its tests do not count toward the Examelon level.
        resultLevels = Cefr.A1..Cefr.C1,
        sections = listOf(
            ExamSection(
                "listening", "Listening", seconds = 45 * 60, audioPlays = 1,
                tasks = listOf(
                    ExamTask("photographs", "Part 1: Photographs", 6, ALL),
                    ExamTask("question_response", "Part 2: Question-Response", 25, ALL),
                    ExamTask("conversations", "Part 3: Conversations", 39, ALL),
                    ExamTask("talks", "Part 4: Talks", 30, ALL),
                ),
            ),
            ExamSection(
                "reading", "Reading", seconds = 75 * 60,
                tasks = listOf(
                    ExamTask("incomplete_sentences", "Part 5: Incomplete Sentences", 30, ALL),
                    ExamTask("text_completion", "Part 6: Text Completion", 16, ALL),
                    ExamTask("single_passages", "Part 7: Single Passages", 29, ALL),
                    ExamTask("multiple_passages", "Part 7: Multiple Passages", 25, ALL),
                ),
            ),
        ),
    )

    /**
     * ETS's recommended minimum section scores for each CEFR level ("Mapping the TOEIC Tests on the CEFR", ETS 2025). ETS calls
     * them guidelines, not rigid cut scores; there is no C2, and the Reading C1 minimum rests on 45 percent of the panel.
     */
    private val LISTENING_MIN = mapOf(Cefr.A1 to 60, Cefr.A2 to 110, Cefr.B1 to 275, Cefr.B2 to 400, Cefr.C1 to 490)
    private val READING_MIN = mapOf(Cefr.A1 to 60, Cefr.A2 to 115, Cefr.B1 to 275, Cefr.B2 to 385, Cefr.C1 to 455)
    private const val TOP = 495

    /** How far either side of an estimate a learner's real score could plausibly be. ETS does not publish a range for a mapping like this; this one is ours. */
    const val SECTION_RANGE = 35

    /** A score with the range it could fall in. */
    data class Score(val best: Int, val low: Int, val high: Int, val cefr: Cefr)

    /** The two section scores and their sum. */
    data class Result(val listening: Score, val reading: Score, val total: Score)

    /**
     * A section score from a CEFR estimate: the minimum ETS recommends for the level, moved towards the minimum of the next level
     * by how far through its band the estimate is, in the five-point steps TOEIC reports.
     */
    fun sectionScore(skill: String, estimate: SkillEstimate): Int {
        val minimums = if (skill == "listening") LISTENING_MIN else READING_MIN
        val level = estimate.cefr
        if (level == Cefr.C2) return TOP
        val low = minimums.getValue(level)
        val next = Cefr.entries.getOrNull(level.ordinal + 1)?.let { minimums[it] } ?: TOP
        val through = ((estimate.score - level.start).toDouble() / level.width).coerceIn(0.0, 1.0)
        return (((low + (next - low) * through) / 5).roundToInt() * 5).coerceIn(5, TOP)
    }

    /** The CEFR level a total score reaches: the sums of the section minimums, which is how ETS's own total ranges are made. */
    fun totalCefr(total: Int): Cefr {
        val sums = LISTENING_MIN.mapValues { (level, min) -> min + READING_MIN.getValue(level) }
        return sums.entries.lastOrNull { total >= it.value }?.key ?: Cefr.A1
    }

    /** The report for a test that measured both sections, or null when one is missing. */
    fun result(skills: Map<String, SkillEstimate>): Result? {
        val listening = skills["listening"] ?: return null
        val reading = skills["reading"] ?: return null
        fun score(skill: String, e: SkillEstimate) = sectionScore(skill, e).let { best ->
            Score(best, (best - SECTION_RANGE).coerceAtLeast(5), (best + SECTION_RANGE).coerceAtMost(TOP), e.cefr)
        }
        val l = score("listening", listening)
        val r = score("reading", reading)
        val total = l.best + r.best
        return Result(l, r, Score(total, (total - 2 * SECTION_RANGE + 20).coerceAtLeast(10), (total + 2 * SECTION_RANGE - 20).coerceAtMost(990), totalCefr(total)))
    }
}
