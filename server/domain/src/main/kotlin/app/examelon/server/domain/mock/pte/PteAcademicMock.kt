package app.examelon.server.domain.mock.pte

import app.examelon.server.domain.mock.MockExamDefinition
import app.examelon.server.domain.mock.MockScoreReport
import app.examelon.server.domain.mock.TaskSource
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.MockScore
import app.examelon.shared.exam.pte.PteAcademic
import app.examelon.shared.level.SkillEstimate

/** PTE Academic. What it needs and where it is documented: `exams/pte-academic/README.md`. */
object PteAcademicMock : MockExamDefinition {
    override val profile = PteAcademic.profile

    private fun own(skill: ExerciseSkill, topic: String) = TaskSource(listOf(skill), setOf(topic))

    /** A recording of the exam's own: a listening question, or a speaking question that plays it first, or a picture to describe. */
    private fun recording(topic: String) = own(ExerciseSkill.LISTEN_WRITE, topic)

    override val differences = listOf(
        "Speaking and writing are marked by our software, not by Pearson's scoring models.",
        "The overall score is the average of the four skills. Pearson's own formula is not published.",
        "There is no Personal Introduction.",
        "Respond to a Situation shows the situation as text. The real exam plays it as a recording.",
        "Multiple Choice, Multiple Answers tells you how many answers to choose. The real exam does not.",
        "Recordings use generated voices and are shorter than most real ones. Some reading texts are easier than in the real exam.",
    )

    override val sources: Map<String, TaskSource> = mapOf(
        // Speaking. Read Aloud, Respond to a Situation: prompts tagged for the exam. Repeat Sentence: the shared Listen & Repeat clips.
        "describe_image" to recording("pte_describe_image"),
        "retell_lecture" to recording("pte_retell_lecture"),
        "answer_short_question" to recording("pte_short_question"),
        "summarize_group_discussion" to recording("pte_group_discussion"),
        // Writing.
        "summarize_written_text" to own(ExerciseSkill.READ_WRITE, "pte_summarize_written_text"),
        "write_essay" to TaskSource(listOf(ExerciseSkill.WRITING), setOf("opinion_essay", "discussion_essay"), taggedFor = PteAcademic.CODE),
        // Reading.
        "rw_fill_in_the_blanks" to own(ExerciseSkill.READING, "pte_rw_fill_in_the_blanks"),
        "reading_multiple_answers" to own(ExerciseSkill.READING, "pte_reading_multiple_answers"),
        "reorder_paragraphs" to own(ExerciseSkill.READING, "pte_reorder_paragraphs"),
        "fill_in_the_blanks" to own(ExerciseSkill.READING, "pte_fill_in_the_blanks"),
        "reading_single_answer" to TaskSource(listOf(ExerciseSkill.READING), setOf("academic_texts"), setOf(ExerciseEngine.MULTIPLE_CHOICE), taggedFor = PteAcademic.CODE),
        // Listening.
        "summarize_spoken_text" to recording("pte_spoken_text"),
        "listening_multiple_answers" to recording("pte_listening_multiple"),
        "listening_fill_in_the_blanks" to recording("pte_listening_gaps"),
        "highlight_correct_summary" to recording("pte_correct_summary"),
        "listening_single_answer" to recording("pte_listening_single"),
        "select_missing_word" to recording("pte_missing_word"),
        "highlight_incorrect_words" to recording("pte_incorrect_words"),
        "write_from_dictation" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("dictation"), setOf(ExerciseEngine.DICTATION), taggedFor = PteAcademic.CODE),
    )

    override fun report(skills: Map<String, SkillEstimate>): MockScoreReport {
        val r = PteAcademic.result(skills)
        fun score(label: String, s: PteAcademic.Score) = MockScore(label, s.best.toString(), s.low.toString(), s.high.toString(), s.cefrLabel)
        val labels = mapOf("listening" to "Listening", "reading" to "Reading", "speaking" to "Speaking", "writing" to "Writing")
        return MockScoreReport(
            scale = "PTE Academic, 10 to 90",
            overall = r?.let { score("Overall", it.overall) },
            sections = r?.let { res -> PteAcademic.SKILL_ORDER.map { score(labels.getValue(it), res.skills.getValue(it)) } }.orEmpty(),
            notes = listOf(
                "This is an Examelon estimate, not an official PTE Academic score. Pearson scores every answer with its own models; we estimate from your level.",
                "The overall score here is the average of the four skills. Pearson's overall score is not a simple average, and its formula is not published.",
                "Questions that test two skills, such as Repeat Sentence or Write from Dictation, count toward both, as in the real test.",
                "Speaking and writing were marked by software, and the recordings use generated voices.",
                "The range around each score is ours: Pearson publishes none.",
            ),
        )
    }
}
