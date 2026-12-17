package app.examelon.shared.exam

import app.examelon.shared.level.Cefr

/**
 * What a mock test is made of, as data: the sections of one exam in order, their time limits and rules, and the tasks inside
 * them. The server builds a test from it, the app shows the rules and the timer from it, and [problems] keeps a profile
 * honest. The numbers come from `docs/02-exams-reference.md` and `docs/15-mock-tests-plan.md`; each profile says when they
 * were checked, because exams change their formats.
 */
data class ExamProfile(
    /** The exam code used everywhere (`docs/02`), for example `toefl_ibt`. */
    val code: String,
    val title: String,
    /** When the format was last checked against the exam owner's pages (`yyyy-MM`). */
    val checked: String,
    val sections: List<ExamSection>,
    /**
     * The CEFR levels the exam's own result can report. Cambridge C1 Advanced reports B2 to C2 and nothing below; TOEIC
     * Listening and Reading reports A1 to C1. An exam whose result does not cover the whole A1 to C2 range cannot place
     * every learner, so its tests do not count toward the learner's Examelon level ([countsTowardLevel]).
     */
    val resultLevels: ClosedRange<Cefr> = Cefr.A1..Cefr.C2,
) {
    /** Whether this exam's tests count toward the learner's level: only when its result covers A1 to C2. */
    val countsTowardLevel: Boolean get() = resultLevels.start == Cefr.A1 && resultLevels.endInclusive == Cefr.C2
    val totalSeconds: Int get() = sections.sumOf { it.seconds }
    val totalItems: Int get() = sections.sumOf { it.items }

    /** What is wrong with this profile, in words; empty when it is sound. A test asserts this is empty for every profile. */
    fun problems(): List<String> = buildList {
        if (sections.isEmpty()) add("$code has no sections")
        if (sections.map { it.skill }.distinct().size != sections.size) add("$code repeats a skill")
        for (s in sections) {
            if (s.seconds <= 0) add("$code ${s.skill}: the time limit must be positive")
            if (s.tasks.isEmpty()) add("$code ${s.skill}: no tasks")
            for (t in s.tasks) {
                if (t.items <= 0) add("$code ${s.skill} ${t.type}: needs at least one item")
                if (t.levels.isEmpty()) add("$code ${s.skill} ${t.type}: needs at least one level")
            }
            if (s.audioPlays != null && s.audioPlays <= 0) add("$code ${s.skill}: audio must play at least once")
        }
    }
}

/**
 * One timed section. [audioPlays] is how many times a recording may be played (1 for TOEIC and IELTS listening, 2 for Cambridge)
 * and null when the section has no audio. [adaptive] sections (TOEFL Reading and Listening) are two stages: the first stage is
 * the same for everyone and decides how hard the second is.
 */
data class ExamSection(
    /** The skill code the results use: `reading`, `listening`, `writing` or `speaking`. */
    val skill: String,
    val label: String,
    val seconds: Int,
    val tasks: List<ExamTask>,
    val canGoBack: Boolean = false,
    val audioPlays: Int? = null,
    val adaptive: Boolean = false,
) {
    val items: Int get() = tasks.sumOf { it.items }
}

/**
 * A kind of question in a section, by the exam's own name ([label]) and ours ([type], see `docs/06`). [levels] are the CEFR
 * levels the items are drawn from; an adaptive section's first stage uses the middle ones.
 */
data class ExamTask(
    val type: String,
    val label: String,
    val items: Int,
    val levels: List<String>,
)
