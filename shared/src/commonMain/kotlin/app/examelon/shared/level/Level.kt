package app.examelon.shared.level

/**
 * CEFR levels on Examelon's internal 0–100 scale (`docs/05-scoring-and-feedback.md`). The bands are equal for now; they
 * are meant to be calibrated with real data later, which is a change in [from] and [start] only.
 */
enum class Cefr(val start: Int, val endExclusive: Int) {
    A1(0, 17), A2(17, 34), B1(34, 51), B2(51, 68), C1(68, 85), C2(85, 101);

    val width: Int get() = endExclusive - start
    val next: Cefr? get() = entries.getOrNull(ordinal + 1)
    val previous: Cefr? get() = entries.getOrNull(ordinal - 1)

    companion object {
        fun from(score: Int): Cefr = entries.last { score >= it.start }
        fun fromCode(code: String?): Cefr? = entries.firstOrNull { it.name == code }
    }
}

/** One scored answer, tagged with the CEFR level of the item it came from. [max] is the points the item is worth. */
data class Evidence(val level: Cefr, val earned: Double, val max: Double)

/** A skill's estimate: [score] is on the internal scale, [cefr] its band. */
data class SkillEstimate(val score: Int, val cefr: Cefr)

/**
 * Turns scored answers into a level. Pure and deterministic so it can be tested to the digit.
 *
 * First version, for a test with a ladder of levels (a few items at each of A2, B1, B2, C1): the learner has **mastered** a
 * level when at least 60 % of its points were earned. The estimate is the highest mastered level, plus a place inside that band
 * that grows with how well the next level went. Nothing mastered means the lower half of the lowest level tested. It never
 * leaves the band it chose, and it is rounded, so the same answers always give the same level.
 */
object LevelEstimator {
    const val MASTERED = 0.6

    /** Null when there is nothing to base an estimate on (no item with points). */
    fun estimateSkill(evidence: List<Evidence>): SkillEstimate? {
        val byLevel = evidence.filter { it.max > 0 }.groupBy { it.level }
        if (byLevel.isEmpty()) return null
        // Lowest level first, so "highest mastered" and "the next level tested" are plain list lookups.
        val accuracy = byLevel.entries.sortedBy { it.key }.map { (level, items) -> level to items.sumOf { it.earned } / items.sumOf { it.max } }
        val mastered = accuracy.lastOrNull { it.second >= MASTERED }?.first
        val score = if (mastered == null) {
            val (lowest, lowestAccuracy) = accuracy.first()
            lowest.start + (lowest.width * 0.5 * (lowestAccuracy / MASTERED)).toInt()
        } else {
            val nextAccuracy = accuracy.firstOrNull { it.first > mastered }?.second ?: 0.0
            mastered.start + (mastered.width * (0.5 + 0.5 * nextAccuracy)).toInt().coerceAtMost(mastered.width - 1)
        }.coerceIn(0, 100)
        return SkillEstimate(score, Cefr.from(score))
    }

    /** The skills counted in the overall level, from `docs/05`: the core skills (speaking is now measured as fluency and pronunciation). Grammar and vocabulary are shown but not averaged. */
    val CORE = setOf("listening", "reading", "speaking", "writing", "fluency", "pronunciation")

    /** Average of the core skills that were assessed; falls back to every skill when none of the core ones was (a test with grammar only). */
    fun overall(skills: Map<String, SkillEstimate>): SkillEstimate? {
        val counted = skills.filterKeys { it in CORE }.ifEmpty { skills }
        if (counted.isEmpty()) return null
        val score = counted.values.map { it.score }.average().toInt()
        return SkillEstimate(score, Cefr.from(score))
    }

    /**
     * What a new test does to a level the learner already had. The first test sets the level as it is. After that a level moves
     * at most one CEFR step per test, so one lucky or unlucky sitting cannot swing it far (a light form of the hysteresis in `docs/05`).
     */
    fun settle(previous: Cefr?, measured: Cefr): Cefr = when {
        previous == null -> measured
        measured > previous -> previous.next ?: previous
        measured < previous -> previous.previous ?: previous
        else -> previous
    }
}
