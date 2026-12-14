package app.examelon.shared.exam.toefl

import app.examelon.shared.exam.ExamProfile
import app.examelon.shared.exam.ExamSection
import app.examelon.shared.exam.ExamTask
import app.examelon.shared.level.Cefr
import app.examelon.shared.level.SkillEstimate
import kotlin.math.roundToInt

/**
 * The TOEFL iBT as it has been since 21 January 2026 (ETS): Reading, Listening, Writing, Speaking in that order, scored 1 to 6
 * in half bands that line up with CEFR. Section lengths and item counts are the ones ETS and `docs/02` give (checked 2026-12);
 * how the items split between the task types of a section is our own modelling and is marked so.
 */
object ToeflIbt {
    const val CODE = "toefl_ibt"
    private val ALL = listOf("A2", "B1", "B2", "C1")

    val profile = ExamProfile(
        code = CODE,
        title = "TOEFL iBT",
        checked = "2026-12",
        sections = listOf(
            ExamSection(
                "reading", "Reading", seconds = 30 * 60, adaptive = true,
                tasks = listOf(
                    ExamTask("complete_words", "Complete the Words", 10, ALL),
                    ExamTask("read_daily_life", "Read in Daily Life", 15, ALL),
                    ExamTask("read_academic", "Read an Academic Passage", 25, ALL),
                ),
            ),
            ExamSection(
                "listening", "Listening", seconds = 29 * 60, audioPlays = 1, adaptive = true,
                tasks = listOf(
                    ExamTask("choose_response", "Listen and Choose a Response", 8, ALL),
                    ExamTask("listen_conversation", "Listen to a Conversation", 12, ALL),
                    ExamTask("listen_announcement", "Listen to an Announcement", 12, ALL),
                    ExamTask("listen_talk", "Listen to an Academic Talk", 15, ALL),
                ),
            ),
            ExamSection(
                "writing", "Writing", seconds = 23 * 60,
                tasks = listOf(
                    ExamTask("build_sentence", "Build a Sentence", 10, ALL),
                    ExamTask("write_email", "Write an Email", 1, ALL),
                    ExamTask("write_discussion", "Write for an Academic Discussion", 1, ALL),
                ),
            ),
            ExamSection(
                "speaking", "Speaking", seconds = 8 * 60, audioPlays = 1,
                tasks = listOf(
                    ExamTask("listen_repeat", "Listen and Repeat", 7, ALL),
                    ExamTask("speak_interview", "Take an Interview", 4, ALL),
                ),
            ),
        ),
    )

    /** A band from 1 to 6 in steps of 0.5, written the way ETS writes it ("4.5"). */
    data class Band(val value: Double) {
        override fun toString(): String = if (value % 1.0 == 0.0) "${value.toInt()}.0" else value.toString()
        val cefr: Cefr get() = bandCefr(value)
    }

    /** An estimated band with the range it could fall in: an Examelon estimate is never exact. */
    data class Estimate(val best: Band, val low: Band, val high: Band)

    /** The four section estimates and the overall one. */
    data class Result(val sections: Map<String, Estimate>, val overall: Estimate)

    /**
     * ETS aligns the bands to CEFR: 1 to 1.5 is A1, 2 to 2.5 A2, 3 to 3.5 B1, 4 to 4.5 B2, 5 to 5.5 C1 and 6 is C2. Inside a
     * CEFR level the lower half of our band gives the whole band and the upper half the half band above it.
     */
    fun band(estimate: SkillEstimate): Band {
        val level = estimate.cefr
        if (level == Cefr.C2) return Band(6.0)
        val half = estimate.score - level.start >= level.width / 2.0
        return Band(level.ordinal + 1.0 + if (half) 0.5 else 0.0)
    }

    /** The CEFR level a band is aligned to. */
    fun bandCefr(value: Double): Cefr = Cefr.entries[(value.toInt() - 1).coerceIn(0, Cefr.entries.lastIndex)]

    /** A band with half a band either side, kept between 1 and 6. */
    fun estimate(best: Band): Estimate = Estimate(best, Band((best.value - 0.5).coerceAtLeast(1.0)), Band((best.value + 0.5).coerceAtMost(6.0)))

    /**
     * Turns what a test measured into the TOEFL report: reading, listening and writing from their own level, speaking from the
     * mean of the speaking measures (pronunciation and fluency), and the overall band as the mean of the four sections rounded to
     * the nearest half band, which is how ETS reports it. Null when a section was not measured.
     */
    fun result(skills: Map<String, SkillEstimate>): Result? {
        val speaking = listOfNotNull(skills["pronunciation"], skills["fluency"], skills["speaking"])
        val parts = mapOf(
            "reading" to skills["reading"], "listening" to skills["listening"], "writing" to skills["writing"],
            "speaking" to speaking.takeIf { it.isNotEmpty() }?.let { s -> s.map { it.score }.average().roundToInt().let { SkillEstimate(it, Cefr.from(it)) } },
        )
        val bands = parts.mapValues { (_, e) -> (e ?: return null).let(::band) }
        val mean = bands.values.map { it.value }.average()
        val overall = Band(((mean * 2).roundToInt() / 2.0).coerceIn(1.0, 6.0))
        return Result(bands.mapValues { estimate(it.value) }, estimate(overall))
    }
}
