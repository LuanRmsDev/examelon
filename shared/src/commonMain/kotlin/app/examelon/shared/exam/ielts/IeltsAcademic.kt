package app.examelon.shared.exam.ielts

import app.examelon.shared.exam.ExamProfile
import app.examelon.shared.exam.ExamSection
import app.examelon.shared.exam.ExamTask
import app.examelon.shared.level.Cefr
import app.examelon.shared.level.SkillEstimate
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * IELTS Academic, computer-delivered format (British Council, IDP and Cambridge; `docs/02`, checked 2026-12): Listening 30 minutes,
 * Reading 60, Writing 60 and Speaking 11 to 14, each reported as a band from 0 to 9 in half bands, and an overall band that is the
 * mean of the four, rounded to the nearest half band. The sizes are the exam's; the way a result becomes a band is our estimate.
 *
 * Where the real exam differs from the mock in how it is taken (Reading and Writing let you move between questions, Speaking is a
 * live examiner), the notes in `exams/ielts-academic/README.md` say so.
 */
object IeltsAcademic {
    const val CODE = "ielts_academic"
    private val ALL = listOf("A2", "B1", "B2", "C1")

    val profile = ExamProfile(
        code = CODE,
        title = "IELTS Academic",
        checked = "2026-12",
        sections = listOf(
            ExamSection(
                "listening", "Listening", seconds = 30 * 60, audioPlays = 1,
                tasks = listOf(
                    ExamTask("part_1_conversation", "Part 1: Everyday conversation", 10, ALL),
                    ExamTask("part_2_monologue", "Part 2: Everyday talk", 10, ALL),
                    ExamTask("part_3_discussion", "Part 3: Academic discussion", 10, ALL),
                    ExamTask("part_4_lecture", "Part 4: Academic lecture", 10, ALL),
                ),
            ),
            ExamSection(
                "reading", "Reading", seconds = 60 * 60,
                tasks = listOf(
                    ExamTask("passage_1", "Passage 1", 13, ALL),
                    ExamTask("passage_2", "Passage 2", 13, ALL),
                    ExamTask("passage_3", "Passage 3", 14, ALL),
                ),
            ),
            ExamSection(
                "writing", "Writing", seconds = 60 * 60,
                tasks = listOf(
                    ExamTask("write_report", "Task 1: Describe data", 1, ALL),
                    ExamTask("write_essay", "Task 2: Essay", 1, ALL),
                ),
            ),
            ExamSection(
                "speaking", "Speaking", seconds = 14 * 60, audioPlays = 1,
                tasks = listOf(ExamTask("speak_interview", "Interview questions", 8, ALL)),
            ),
        ),
    )

    /** A band from 0 to 9 in steps of 0.5, written the way IELTS writes it ("6.5"). */
    data class Band(val value: Double) {
        override fun toString(): String = if (value % 1.0 == 0.0) "${value.toInt()}.0" else value.toString()
        val cefr: Cefr get() = bandCefr(value)
    }

    /** An estimated band with the range it could fall in: an Examelon estimate is never exact. */
    data class Estimate(val best: Band, val low: Band, val high: Band)

    /** The four section estimates and the overall one. */
    data class Result(val sections: Map<String, Estimate>, val overall: Estimate)

    /**
     * The bands that line up with each CEFR level on the IELTS organisation's comparison with the CEFR (ielts.org, "IELTS and the CEFR"):
     * 8.5 and above is C2 (8.0 is borderline between C1 and C2), 7.0 to 8.0 C1, 5.5 to 6.5 B2, 4.0 to 5.0 B1 and 3.0 to 3.5 A2.
     * IELTS says its bands never match the CEFR's boundaries exactly, so this is an alignment and not a conversion. The chart on that
     * page is an image: the lowest band, A1 up to 2.5, is the one commonly published and has not been checked against it **(verify)**.
     */
    private val BANDS = mapOf(
        Cefr.A1 to listOf(1.0, 1.5, 2.0, 2.5),
        Cefr.A2 to listOf(3.0, 3.5),
        Cefr.B1 to listOf(4.0, 4.5, 5.0),
        Cefr.B2 to listOf(5.5, 6.0, 6.5),
        Cefr.C1 to listOf(7.0, 7.5, 8.0),
        Cefr.C2 to listOf(8.5, 9.0),
    )

    /** The band for an estimate: the level's own bands, climbed through by how far the estimate is through the level. */
    fun band(estimate: SkillEstimate): Band {
        val steps = BANDS.getValue(estimate.cefr)
        val through = ((estimate.score - estimate.cefr.start).toDouble() / estimate.cefr.width).coerceIn(0.0, 0.999)
        return Band(steps[floor(through * steps.size).toInt()])
    }

    /** The CEFR level a band is aligned to (8.0 counts as C1: IELTS calls it borderline). */
    fun bandCefr(value: Double): Cefr = BANDS.entries.lastOrNull { value >= it.value.first() }?.key ?: Cefr.A1

    /** A band with half a band either side, kept between 0 and 9. */
    fun estimate(best: Band): Estimate = Estimate(best, Band((best.value - 0.5).coerceAtLeast(0.0)), Band((best.value + 0.5).coerceAtMost(9.0)))

    /**
     * Turns what a test measured into the IELTS report: reading, listening and writing from their own level, speaking from the mean of
     * the speaking measures (pronunciation and fluency), and the overall band as the mean of the four rounded to the nearest half
     * band (IELTS rounds .25 up to .5 and .75 up to the next whole band). Null when a section was not measured.
     */
    fun result(skills: Map<String, SkillEstimate>): Result? {
        val speaking = listOfNotNull(skills["pronunciation"], skills["fluency"], skills["speaking"])
        val parts = mapOf(
            "listening" to skills["listening"], "reading" to skills["reading"], "writing" to skills["writing"],
            "speaking" to speaking.takeIf { it.isNotEmpty() }?.let { s -> s.map { it.score }.average().roundToInt().let { SkillEstimate(it, Cefr.from(it)) } },
        )
        val bands = parts.mapValues { (_, e) -> (e ?: return null).let(::band) }
        val mean = bands.values.map { it.value }.average()
        val overall = Band(((mean * 2).roundToInt() / 2.0).coerceIn(0.0, 9.0))
        return Result(bands.mapValues { estimate(it.value) }, estimate(overall))
    }
}
