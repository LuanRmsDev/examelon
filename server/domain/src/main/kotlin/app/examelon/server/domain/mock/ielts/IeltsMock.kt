package app.examelon.server.domain.mock.ielts

import app.examelon.server.domain.mock.MockExamDefinition
import app.examelon.server.domain.mock.MockScoreReport
import app.examelon.server.domain.mock.TaskSource
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.MockScore
import app.examelon.shared.exam.ielts.IeltsAcademic
import app.examelon.shared.level.SkillEstimate

/** IELTS Academic. What it needs and where it is documented: `exams/ielts-academic/README.md`. */
object IeltsMock : MockExamDefinition {
    override val profile = IeltsAcademic.profile

    override val differences = listOf(
        "Speaking is eight recorded questions marked by software. The real test is a live, three-part conversation with an examiner, including a one-minute talk.",
        "Writing is marked by software. Task 1 shows tables only (the real one also uses graphs, charts, maps and processes), and Task 2 does not count double.",
        "Reading passages and recordings are shorter than the real ones, and matching headings, diagram and map questions are not included yet.",
        "In the real Reading and Writing you can move back and forth. Here you cannot go back.",
        "The question pool is small, so you will see repeats after a few tests.",
        "The recordings use generated voices, two at most in each.",
    )

    override val sources: Map<String, TaskSource> = mapOf(
        "part_1_conversation" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("ielts_part_one")),
        "part_2_monologue" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("ielts_part_two")),
        "part_3_discussion" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("ielts_part_three")),
        "part_4_lecture" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("ielts_part_four")),
        "passage_1" to TaskSource(listOf(ExerciseSkill.READING), setOf("ielts_passage_1")),
        "passage_2" to TaskSource(listOf(ExerciseSkill.READING), setOf("ielts_passage_2")),
        "passage_3" to TaskSource(listOf(ExerciseSkill.READING), setOf("ielts_passage_3")),
        "write_report" to TaskSource(listOf(ExerciseSkill.WRITING), setOf("ielts_task_1")),
        "write_essay" to TaskSource(listOf(ExerciseSkill.WRITING), setOf("ielts_task_2")),
    )

    override fun report(skills: Map<String, SkillEstimate>): MockScoreReport {
        val r = IeltsAcademic.result(skills)
        fun score(label: String, e: IeltsAcademic.Estimate) = MockScore(label, e.best.toString(), e.low.toString(), e.high.toString(), e.best.cefr.name)
        return MockScoreReport(
            scale = "IELTS Academic, band 0 to 9",
            overall = r?.let { score("Overall", it.overall) },
            sections = profile.sections.mapNotNull { s -> r?.sections?.get(s.skill)?.let { score(s.label, it) } },
            notes = listOf(
                "This is an Examelon estimate, not an official IELTS band. IELTS turns the number of right answers into a band with its own tables; we estimate from your level.",
                "IELTS says its bands never match the CEFR levels exactly. The range around each band is ours.",
                "Writing was marked by software. In the real exam trained examiners mark it, and Task 2 counts for twice as much as Task 1.",
                "The real Speaking test is a live conversation with an examiner. Here you answer recorded questions, and software marks the recording.",
            ),
        )
    }
}
