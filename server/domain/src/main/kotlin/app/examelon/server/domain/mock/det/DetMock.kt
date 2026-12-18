package app.examelon.server.domain.mock.det

import app.examelon.server.domain.mock.MockExamDefinition
import app.examelon.server.domain.mock.MockScoreReport
import app.examelon.server.domain.mock.TaskSource
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.MockScore
import app.examelon.shared.exam.det.DuolingoEnglishTest
import app.examelon.shared.level.SkillEstimate

/** The Duolingo English Test. What it needs and where it is documented: `exams/det/README.md`. */
object DetMock : MockExamDefinition {
    override val profile = DuolingoEnglishTest.profile

    private fun source(skill: ExerciseSkill, topic: String) = TaskSource(listOf(skill), setOf(topic))

    override val differences = listOf(
        "The real test mixes the skills and adapts after every question. Here each skill has its own section, which adapts once, halfway through.",
        "Writing and speaking are marked by our software only. Duolingo also uses its own AI and human review.",
        "Interactive Speaking asks fixed questions. In the real test they follow from your answers.",
        "Listen and Complete is marked against a list of accepted answers, not by meaning.",
        "The Speaking Sample lasts up to 2 minutes (the real one allows 3). The Writing and Speaking Samples are not sent to anyone.",
        "The recordings use generated voices, and the photos are our own.",
    )

    override val sources: Map<String, TaskSource> = mapOf(
        "read_and_select" to source(ExerciseSkill.VOCABULARY, "det_read_and_select"),
        "fill_in_the_blanks" to source(ExerciseSkill.VOCABULARY, "det_fill_in_the_blanks"),
        "read_and_complete" to source(ExerciseSkill.READING, "det_read_and_complete"),
        "interactive_reading" to source(ExerciseSkill.READING, "det_interactive_reading"),
        // The shared dictation clips that are tagged for this exam.
        "listen_and_type" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("dictation"), setOf(ExerciseEngine.DICTATION), taggedFor = DuolingoEnglishTest.CODE),
        "interactive_listening" to source(ExerciseSkill.LISTEN_WRITE, "det_scenario"),
        // The same pictures serve the written and the spoken description.
        "write_about_photo" to source(ExerciseSkill.LISTEN_WRITE, "det_photo"),
        "speak_about_photo" to source(ExerciseSkill.LISTEN_WRITE, "det_photo"),
        "interactive_writing" to source(ExerciseSkill.WRITING, "det_interactive_writing"),
        "writing_sample" to TaskSource(listOf(ExerciseSkill.WRITING), setOf("short_opinion", "personal_response"), taggedFor = DuolingoEnglishTest.CODE),
    )

    override fun report(skills: Map<String, SkillEstimate>): MockScoreReport {
        val r = DuolingoEnglishTest.result(skills)
        fun score(label: String, s: DuolingoEnglishTest.Score) = MockScore(label, s.best.toString(), s.low.toString(), s.high.toString(), s.cefrLabel)
        val labels = mapOf("listening" to "Listening", "speaking" to "Speaking", "reading" to "Reading", "writing" to "Writing")
        val combined = mapOf(
            "comprehension" to "Comprehension (reading and listening)", "conversation" to "Conversation (speaking and listening)",
            "literacy" to "Literacy (reading and writing)", "production" to "Production (speaking and writing)",
        )
        return MockScoreReport(
            scale = "Duolingo English Test, 10 to 160",
            overall = r?.let { score("Overall", it.overall) },
            sections = r?.let { res ->
                DuolingoEnglishTest.SUBSCORES.map { score(labels.getValue(it), res.subscores.getValue(it)) } +
                    DuolingoEnglishTest.COMBINED.keys.map { score(combined.getValue(it), res.combined.getValue(it)) }
            }.orEmpty(),
            notes = listOf(
                "This is an Examelon estimate, not an official Duolingo English Test score. Duolingo scores every answer with its own models; we estimate from your level.",
                "The real test adapts after every question; this one adapts once per section, after its first half.",
                "The real test mixes the skills; here each skill has its own section, with the same question types and timers.",
                "Writing and speaking were marked by software. Duolingo also uses its own AI and human review.",
                "The Writing and Speaking Samples are only marked here; they are not sent to anyone.",
                "The range around each score is ours: Duolingo publishes none.",
            ),
        )
    }
}
