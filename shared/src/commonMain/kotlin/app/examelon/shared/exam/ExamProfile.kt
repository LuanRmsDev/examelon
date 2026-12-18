package app.examelon.shared.exam

import app.examelon.shared.level.Cefr

/**
 * What a mock test is made of, as data: the sections of one exam in order, their time limits and rules, and the tasks inside
 * them. The server builds a test from it, the app shows the rules and the timer from it, and [problems] keeps a profile
 * honest. The numbers come from `docs/02-exams-reference.md` and `docs/15-mock-tests-plan.md`; each profile says when they
 * were checked, because exams change their formats.
 */
/** The skill codes a section or a written answer can count toward. */
val SKILLS = setOf("reading", "listening", "writing", "speaking")

/** Speaking task types the mock service knew before [ExamTask.speakingTask] existed: they keep working without it. */
private val LEGACY_SPEAKING = setOf("listen_repeat", "speak_interview")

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
            for (t in s.tasks) {
                if (t.itemSeconds < 0 || t.partSeconds < 0 || t.prepSeconds < 0) add("$code ${s.skill} ${t.type}: times cannot be negative")
                if (t.audioPlays != null && t.audioPlays < 0) add("$code ${s.skill} ${t.type}: audio plays cannot be negative")
                if (t.writtenSkill != null && t.writtenSkill !in SKILLS) add("$code ${s.skill} ${t.type}: unknown skill ${t.writtenSkill}")
                if (t.alsoCounts != null && (t.alsoCounts !in SKILLS || t.alsoCounts == s.skill)) add("$code ${s.skill} ${t.type}: alsoCounts must be another skill")
                if (t.listenFirst && s.skill != "speaking") add("$code ${s.skill} ${t.type}: only speaking tasks play a recording before the answer this way")
                if (t.minWords < 0 || (t.minWords > 0 && t.maxWords < t.minWords) || (t.minWords == 0 && t.maxWords != 0)) add("$code ${s.skill} ${t.type}: the word range needs a minimum and a maximum not below it")
                if (t.listenFirst && t.photo) add("$code ${s.skill} ${t.type}: a recording task takes no photo")
                if (s.skill == "speaking" && t.speakingTask == null && !t.photo && !t.listenFirst && t.type !in LEGACY_SPEAKING) add("$code ${s.skill} ${t.type}: a speaking task needs its prompts (speakingTask)")
                if (t.photo && s.skill != "speaking") add("$code ${s.skill} ${t.type}: only speaking tasks take a photo this way")
            }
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
    /** Seconds for each question, on top of the section's clock; when it runs out the app moves on (real-or-fake words: 5). 0: none. */
    val itemSeconds: Int = 0,
    /** Seconds for each block of this task (one passage with its questions, one listening scenario). 0: none. */
    val partSeconds: Int = 0,
    /**
     * How many times each recording of this task plays, when it differs from the section's [ExamSection.audioPlays]. 0 means the
     * task plays no audio at all (a photo task whose content happens to be a recording); [UNLIMITED_PLAYS] means as often as wanted.
     */
    val audioPlays: Int? = null,
    /** The skill a written answer in this task counts toward when it is not the section's (a summary of a conversation: writing). */
    val writtenSkill: String? = null,
    /**
     * Each choice is marked as soon as it is made, and the right answer is shown before the next question, as in a conversation
     * (choosing the reply in a conversation). A choice question of such a task plays its recording once, whatever [audioPlays] says.
     */
    val feedback: Boolean = false,
    /** Each question of a recording plays only its own stretch of it (the question's evidence span): one line of a conversation. */
    val segments: Boolean = false,
    /**
     * Speaking: the published prompts the questions come from, by [app.examelon.shared.api.SpeakingTask] wire name. For a [photo] or
     * [listenFirst] task, which draws no prompts, how the answer is marked against the key written with the picture or the recording
     * (`retell`: its key points; `short_answer`: its accepted answers); null marks it as free speech.
     */
    val speakingTask: String? = null,
    /** Speaking: seconds to read and think before recording. */
    val prepSeconds: Int = 0,
    /** Speaking: the question comes with a photo to describe. */
    val photo: Boolean = false,
    /**
     * What the learner is told for this task in a mock test, in place of the set's own instructions. For a task drawn from shared
     * practice sets, whose instructions speak of practice ("listen as many times as you like", "check it against the model answer").
     */
    val instructions: String? = null,
    /**
     * A second skill this task's score counts toward, besides its section's: an integrated question (PTE Repeat Sentence counts for
     * Listening and Speaking, Write from Dictation for Listening and Writing). Null: the section's skill only (or [writtenSkill]).
     */
    val alsoCounts: String? = null,
    /**
     * The length the exam asks for a written answer, in place of the range of the shared set the question comes from (PTE Write
     * Essay: 200 to 300 words). Shown and scored with it. 0: the set's own range.
     */
    val minWords: Int = 0,
    val maxWords: Int = 0,
    /**
     * Speaking: the question is a recording (a lecture, a discussion, a spoken question) taken from the exam's listening recordings
     * for this task. It plays once, by itself; then [prepSeconds] run and recording starts by itself, at once when [prepSeconds] is 0.
     * The answer's content is marked against what was written with the recording (its first question's key: the accepted answers, or
     * the key points), as [speakingTask] says: `short_answer`, `retell`; free speech when it is null. No prompts are drawn for it.
     */
    val listenFirst: Boolean = false,
) {
    companion object {
        const val UNLIMITED_PLAYS = 99
    }
}
