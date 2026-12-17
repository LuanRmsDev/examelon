package app.examelon.shared.exam.det

import app.examelon.shared.exam.ExamProfile
import app.examelon.shared.exam.ExamSection
import app.examelon.shared.exam.ExamTask
import app.examelon.shared.level.Cefr
import app.examelon.shared.level.SkillEstimate
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * The Duolingo English Test as the *DET Question Guide (2026)* and the *Scoring Guide for Teachers, 2026* describe it (checked
 * 2026-12): thirteen question types, each on its own timer, scored 10 to 160 in steps of 5 for Listening, Speaking, Reading and
 * Writing, with an overall score that is their average. The counts and timers are Duolingo's; the four sections are ours, because
 * the real test mixes skills (`exams/det/README.md`, "Decisions").
 */
object DuolingoEnglishTest {
    const val CODE = "det"

    /** Levels the items are drawn from. A1 is left out (our content starts at A2); an adaptive section's first stage uses the middle ones. */
    private val ALL = listOf("A2", "B1", "B2", "C1")

    /**
     * One test at the middle of each official range. A section's time is the sum of the real per-question timers (and preparation
     * times) of its items, so it is a ceiling: the real test is about an hour because most answers come before the clock runs out.
     */
    val profile = ExamProfile(
        code = CODE,
        title = "Duolingo English Test",
        checked = "2026-12",
        sections = listOf(
            ExamSection(
                // 16 × 5 s + 8 × 20 s + 4 × 3 min + two passages of 7 and 8 min.
                "reading", "Reading", seconds = 16 * 5 + 8 * 20 + 4 * 180 + 15 * 60, adaptive = true,
                tasks = listOf(
                    ExamTask("read_and_select", "Read and Select", 16, ALL, itemSeconds = 5),
                    ExamTask("fill_in_the_blanks", "Fill in the Blanks", 8, ALL, itemSeconds = 20),
                    ExamTask("read_and_complete", "Read and Complete", 4, ALL, itemSeconds = 180),
                    // Two passages of six questions: Complete the Sentences, Complete the Passage, two Highlight the Answer, Identify the Idea, Title the Passage.
                    ExamTask("interactive_reading", "Interactive Reading", 12, ALL, partSeconds = 450),
                ),
            ),
            ExamSection(
                // 7 × 1 min, and two scenarios of 6 min 30 s plus 75 s for the summary. Listen and Type plays up to three times.
                "listening", "Listening", seconds = 7 * 60 + 2 * (390 + 75), audioPlays = 3, adaptive = true,
                tasks = listOf(
                    ExamTask(
                        "listen_and_type", "Listen and Type", 7, ALL, itemSeconds = 60,
                        instructions = "Type the sentence you hear. You can play it up to 3 times, and you have 1 minute.",
                    ),
                    // Two scenarios, one per stage, of nine questions each: three Listen and Complete gaps (the scenario's description, played
                    // as often as wanted), five Listen and Respond turns (each line once, marked as it is chosen) and the summary, which
                    // counts toward Writing as in the real test.
                    ExamTask(
                        "interactive_listening", "Interactive Listening", 18, ALL, partSeconds = 390 + 75,
                        audioPlays = ExamTask.UNLIMITED_PLAYS, writtenSkill = "writing", feedback = true, segments = true,
                        instructions = "You take part in a conversation. First complete the description of the situation; play it as often as you like. " +
                            "Then choose the best reply to each line you hear: each line plays once, and you see at once whether your reply was right. " +
                            "Last, summarize the conversation in writing.",
                    ),
                ),
            ),
            ExamSection(
                // 3 × 1 min; 30 s + 5 min + 3 min; 30 s + 5 min.
                "writing", "Writing", seconds = 3 * 60 + (30 + 300 + 180) + (30 + 300),
                tasks = listOf(
                    ExamTask(
                        "write_about_photo", "Write About the Photo", 3, ALL, itemSeconds = 60, audioPlays = 0,
                        instructions = "Write one or more sentences that describe the photo. You have 1 minute for each photo.",
                    ),
                    // The question, then its follow-up: one block of two written answers, 5 and 3 minutes (the 30 s to read are in the block).
                    ExamTask("interactive_writing", "Interactive Writing", 2, ALL, partSeconds = 30 + 300 + 180),
                    ExamTask(
                        "writing_sample", "Writing Sample", 1, ALL, itemSeconds = 30 + 300,
                        instructions = "Read the question, then write about it for 5 minutes. The box shows how many words to write.",
                    ),
                ),
            ),
            ExamSection(
                // 20 s + 90 s twice; 7 × 35 s; 30 s + 3 min.
                "speaking", "Speaking", seconds = 2 * (20 + 90) + 7 * 35 + (30 + 180), audioPlays = 1,
                tasks = listOf(
                    ExamTask("speak_about_photo", "Speak About the Photo", 1, ALL, itemSeconds = 90, prepSeconds = 20, photo = true),
                    ExamTask("read_then_speak", "Read, Then Speak", 1, ALL, itemSeconds = 90, prepSeconds = 20, speakingTask = "speak_topic"),
                    ExamTask("interactive_speaking", "Interactive Speaking", 7, ALL, itemSeconds = 35, speakingTask = "interview"),
                    // The real answer may last 3 minutes; one recording here holds 2 (the server's limit), so the clock stops there.
                    ExamTask("speaking_sample", "Speaking Sample", 1, ALL, itemSeconds = 180, prepSeconds = 30, speakingTask = "speak_topic"),
                ),
            ),
        ),
    )

    const val MIN = 10
    const val MAX = 160
    private const val STEP = 5

    /** How far either side of an estimate a learner's real score could plausibly be. Duolingo publishes no range; it is ours. */
    const val RANGE = 10

    /**
     * Where each CEFR level sits on the scale (Scoring Guide for Teachers 2026, §2.4): C2 155 to 160, C1 130 to 150, B2 100 to 125,
     * B1 60 to 95 and A1–A2 10 to 55. Below B1 the table has one band for both levels, so A1 and A2 share it here.
     */
    private val BANDS = listOf(
        Band(Cefr.A1, Cefr.A2, 10, 55), Band(Cefr.B1, Cefr.B1, 60, 95), Band(Cefr.B2, Cefr.B2, 100, 125),
        Band(Cefr.C1, Cefr.C1, 130, 150), Band(Cefr.C2, Cefr.C2, 155, 160),
    )

    private class Band(val from: Cefr, val to: Cefr, val low: Int, val high: Int) {
        val label: String get() = if (from == to) from.name else "${from.name}–${to.name}"
    }

    /** A score with the range it could fall in, and the CEFR label Duolingo's table gives it ("B2", or "A1–A2" below 60). */
    data class Score(val best: Int, val low: Int, val high: Int, val cefrLabel: String)

    /** The four subscores, the four combined subscores and the overall score. */
    data class Result(val subscores: Map<String, Score>, val combined: Map<String, Score>, val overall: Score)

    /** Subscores in the order Duolingo lists them. */
    val SUBSCORES = listOf("listening", "speaking", "reading", "writing")

    /** The combined subscores and the two subscores each averages (Scoring Guide 2026, §2.2). */
    val COMBINED = mapOf(
        "comprehension" to ("reading" to "listening"),
        "conversation" to ("speaking" to "listening"),
        "literacy" to ("reading" to "writing"),
        "production" to ("speaking" to "writing"),
    )

    /** The CEFR label of a DET score, from the official table. */
    fun cefrLabel(score: Int): String = BANDS.last { score >= it.low || it === BANDS.first() }.label

    /**
     * A DET score from a CEFR estimate: the start of the level's band, moved through the band by how far through the level the
     * estimate is, on a step of 5. A1 and A2 share the 10 to 55 band, so an A1 estimate falls in its lower half and A2 in its upper.
     */
    fun scaleScore(estimate: SkillEstimate): Int {
        val band = BANDS.first { estimate.cefr in it.from..it.to }
        val start = band.from.start
        val width = band.to.endExclusive - start
        val through = ((estimate.score - start).toDouble() / width).coerceIn(0.0, 1.0)
        val raw = band.low + (band.high - band.low) * through
        return ((raw / STEP).roundToInt() * STEP).coerceIn(band.low, band.high)
    }

    /** The average of some scores, rounded up to the next score ending in 0 or 5, as Duolingo rounds the overall score. */
    fun averageRoundedUp(scores: Collection<Int>): Int = (ceil(scores.average() / STEP).toInt() * STEP).coerceIn(MIN, MAX)

    private fun score(best: Int) = Score(best, (best - RANGE).coerceAtLeast(MIN), (best + RANGE).coerceAtMost(MAX), cefrLabel(best))

    /**
     * The report for a test: reading, listening and writing from their own estimates, speaking from the mean of the speaking measures
     * (pronunciation and fluency), the overall score as the average of the four rounded up, and the combined subscores as the
     * average of their two parts. Duolingo's example only shows exact averages, so a combined subscore is rounded up like the
     * overall one **(verify)**. Null when a skill was not measured.
     */
    fun result(skills: Map<String, SkillEstimate>): Result? {
        val speaking = listOfNotNull(skills["pronunciation"], skills["fluency"], skills["speaking"])
            .takeIf { it.isNotEmpty() }?.map { it.score }?.average()?.roundToInt()?.let { SkillEstimate(it, Cefr.from(it)) }
        val estimates = mapOf(
            "listening" to skills["listening"], "speaking" to speaking, "reading" to skills["reading"], "writing" to skills["writing"],
        )
        val scores = estimates.mapValues { (_, e) -> scaleScore(e ?: return null) }
        val combined = COMBINED.mapValues { (_, parts) -> score(averageRoundedUp(listOf(scores.getValue(parts.first), scores.getValue(parts.second)))) }
        return Result(scores.mapValues { score(it.value) }, combined, score(averageRoundedUp(scores.values)))
    }
}
