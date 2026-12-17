package app.examelon.shared.exam.cambridge

import app.examelon.shared.exam.ExamProfile
import app.examelon.shared.exam.ExamSection
import app.examelon.shared.exam.ExamTask
import app.examelon.shared.level.Cefr
import app.examelon.shared.level.SkillEstimate
import kotlin.math.roundToInt

/**
 * Cambridge C1 Advanced (Cambridge University Press & Assessment; `docs/02`, checked 2026-12): four papers, Reading and Use of
 * English 90 minutes, Writing 90, Listening about 40 (each recording plays twice) and Speaking 15 minutes. The result is on the
 * Cambridge English Scale, from five component scores (Reading, Use of English, Writing, Listening, Speaking) and an overall score
 * that is their average. The sizes and the scale are Cambridge's; the way a result becomes a score is our estimate.
 *
 * Where the real exam differs from the mock in how it is taken (Speaking is paired with two examiners), the notes in
 * `exams/cambridge-c1/README.md` say so.
 */
object CambridgeC1Advanced {
    const val CODE = "cambridge_c1_advanced"

    /** The levels the items are drawn from. B1 is there so that a weaker learner can be estimated below B2 (see the README). */
    private val LEVELS = listOf("B1", "B2", "C1")

    val profile = ExamProfile(
        code = CODE,
        title = "Cambridge C1 Advanced",
        checked = "2026-12",
        // Below 160 it reports no level, so its tests do not count toward the Examelon level.
        resultLevels = Cefr.B2..Cefr.C2,
        sections = listOf(
            ExamSection(
                "reading", "Reading and Use of English", seconds = 90 * 60,
                tasks = listOf(
                    ExamTask("multiple_choice_cloze", "Part 1: Multiple-choice cloze", 8, LEVELS),
                    ExamTask("open_cloze", "Part 2: Open cloze", 8, LEVELS),
                    ExamTask("word_formation", "Part 3: Word formation", 8, LEVELS),
                    ExamTask("key_word_transformation", "Part 4: Key word transformation", 6, LEVELS),
                    ExamTask("multiple_choice_text", "Part 5: Multiple-choice text", 6, LEVELS),
                    ExamTask("cross_text_matching", "Part 6: Cross-text multiple matching", 4, LEVELS),
                    ExamTask("gapped_text", "Part 7: Gapped text", 6, LEVELS),
                    ExamTask("multiple_matching", "Part 8: Multiple matching", 10, LEVELS),
                ),
            ),
            ExamSection(
                "writing", "Writing", seconds = 90 * 60,
                tasks = listOf(
                    ExamTask("write_essay", "Part 1: Essay", 1, LEVELS),
                    ExamTask("write_choice_task", "Part 2: Article, email or letter, report or review", 1, LEVELS),
                ),
            ),
            ExamSection(
                "listening", "Listening", seconds = 40 * 60, audioPlays = 2,
                tasks = listOf(
                    ExamTask("extracts", "Part 1: Three short extracts", 6, LEVELS),
                    ExamTask("sentence_completion", "Part 2: Monologue, sentence completion", 8, LEVELS),
                    ExamTask("interview", "Part 3: Interview, multiple choice", 6, LEVELS),
                    ExamTask("multiple_matching_listening", "Part 4: Five monologues, multiple matching", 10, LEVELS),
                ),
            ),
            ExamSection(
                "speaking", "Speaking", seconds = 15 * 60, audioPlays = 1,
                tasks = listOf(ExamTask("speak_interview", "Interview questions", 8, LEVELS)),
            ),
        ),
    )

    /**
     * Where each CEFR level sits on the Cambridge English Scale (Cambridge, "Understanding the Statement of Results, C1 Advanced",
     * 2026): C2 from 200, C1 180 to 199, B2 160 to 179. Cambridge does not report levels below B2 for this exam (scores of 142 to 159
     * get no grade, level or certificate and lower ones are not reported), so B1 and below are written here only to place an
     * estimate under 160 and are never shown as a level. The B1 start of 140 is the scale's published alignment **(verify)**.
     */
    private val START = mapOf(Cefr.A1 to 100, Cefr.A2 to 120, Cefr.B1 to 140, Cefr.B2 to 160, Cefr.C1 to 180, Cefr.C2 to 200)
    private const val TOP = 210

    /** The lowest score Cambridge reports as a level, a grade and a certificate for this exam. */
    const val PASS = 160

    /** How far either side of an estimate a learner's real score could plausibly be. Cambridge publishes no range for this; it is ours. */
    const val COMPONENT_RANGE = 4

    /**
     * A score with the range it could fall in. [grade] is "Grade A", "Grade B", "Grade C" or "Level B2" as Cambridge writes them, or
     * "Below B2" under 160; [cefr] is null under 160 because Cambridge reports no level there.
     */
    data class Score(val best: Int, val low: Int, val high: Int, val grade: String, val cefr: Cefr?) {
        /** What to show for each number: the number itself, or "Below 160" because this exam reports no lower score as a result. */
        val bestText: String get() = shown(best)
        val lowText: String get() = shown(low)
        val highText: String get() = shown(high)
    }

    private fun shown(value: Int): String = if (value < PASS) "Below $PASS" else value.toString()

    /** The five component scores and the overall one. */
    data class Result(val components: Map<String, Score>, val overall: Score)

    /** Components in the order Cambridge lists them on the Statement of Results. */
    val COMPONENTS = listOf("reading", "use_of_english", "writing", "listening", "speaking")

    /** A scale score from a CEFR estimate: the level's start, moved towards the next level's start by how far through the band the estimate is. */
    fun scaleScore(estimate: SkillEstimate): Int {
        val level = estimate.cefr
        val low = START.getValue(level)
        val next = Cefr.entries.getOrNull(level.ordinal + 1)?.let { START[it] } ?: (TOP + 1)
        val through = ((estimate.score - level.start).toDouble() / level.width).coerceIn(0.0, 1.0)
        return (low + (next - low) * through).roundToInt().coerceIn(START.getValue(Cefr.A1), TOP)
    }

    /** Cambridge's grade and level for an overall score. */
    fun grade(score: Int): Pair<String, Cefr?> = when {
        score >= 200 -> "Grade A" to Cefr.C2
        score >= 193 -> "Grade B" to Cefr.C1
        score >= 180 -> "Grade C" to Cefr.C1
        score >= PASS -> "Level B2" to Cefr.B2
        else -> "Below B2" to null
    }

    private fun score(best: Int, range: Int): Score {
        val (grade, cefr) = grade(best)
        return Score(best, (best - range).coerceAtLeast(START.getValue(Cefr.A1)), (best + range).coerceAtMost(TOP), grade, cefr)
    }

    /**
     * The report for a test: reading, writing, listening and speaking from their own estimates. Use of English comes from
     * `use_of_english` when the test measured it apart and from the reading estimate when it did not (the two are one paper, so the
     * mock does not always separate them). Speaking is the mean of the speaking measures (pronunciation and fluency). The overall
     * score is the average of the five components, as on the Statement of Results. Null when a paper was not measured.
     */
    fun result(skills: Map<String, SkillEstimate>): Result? {
        val reading = skills["reading"] ?: return null
        val speaking = listOfNotNull(skills["pronunciation"], skills["fluency"], skills["speaking"])
            .takeIf { it.isNotEmpty() }?.map { it.score }?.average()?.roundToInt()?.let { SkillEstimate(it, Cefr.from(it)) } ?: return null
        val estimates = mapOf(
            "reading" to reading, "use_of_english" to (skills["use_of_english"] ?: reading),
            "writing" to (skills["writing"] ?: return null), "listening" to (skills["listening"] ?: return null), "speaking" to speaking,
        )
        val scores = estimates.mapValues { scaleScore(it.value) }
        val overall = scores.values.average().roundToInt()
        return Result(scores.mapValues { score(it.value, COMPONENT_RANGE) }, score(overall, COMPONENT_RANGE - 1))
    }
}
