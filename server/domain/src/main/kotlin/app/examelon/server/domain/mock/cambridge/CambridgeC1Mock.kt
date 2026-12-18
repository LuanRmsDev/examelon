package app.examelon.server.domain.mock.cambridge

import app.examelon.server.domain.mock.MockExamDefinition
import app.examelon.server.domain.mock.MockScoreReport
import app.examelon.server.domain.mock.TaskSource
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.MockScore
import app.examelon.shared.exam.cambridge.CambridgeC1Advanced
import app.examelon.shared.level.SkillEstimate

/** Cambridge C1 Advanced. What it needs and where it is documented: `exams/cambridge-c1/README.md`. */
object CambridgeC1Mock : MockExamDefinition {
    override val profile = CambridgeC1Advanced.profile

    private fun reading(topic: String) = TaskSource(listOf(ExerciseSkill.READING), setOf(topic))
    private fun listening(topic: String) = TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf(topic))

    override val differences = listOf(
        "Speaking is eight recorded questions marked by software. The real test is paired, with pictures and two examiners.",
        "Writing is marked by software, and Part 2 gives one task instead of a choice of three.",
        "Key word transformations are marked right or wrong. The real exam gives a mark for each half of the answer.",
        "Texts and recordings are shorter than the real ones, with two voices at most.",
        "In the real exam you can go back inside a paper. Here you cannot go back.",
        "The question pool is small, so you will see repeats after a few tests.",
        "The recordings use generated voices.",
    )

    override val sources: Map<String, TaskSource> = mapOf(
        "multiple_choice_cloze" to reading("cambridge_multiple_choice_cloze"),
        "open_cloze" to reading("cambridge_open_cloze"),
        "word_formation" to reading("cambridge_word_formation"),
        // Key word transformations are single sentences with no passage, so they are grammar sets.
        "key_word_transformation" to TaskSource(listOf(ExerciseSkill.GRAMMAR), setOf("cambridge_key_word_transformation")),
        "multiple_choice_text" to reading("cambridge_multiple_choice_text"),
        "cross_text_matching" to reading("cambridge_cross_text_matching"),
        "gapped_text" to reading("cambridge_gapped_text"),
        "multiple_matching" to reading("cambridge_multiple_matching"),
        "write_essay" to TaskSource(listOf(ExerciseSkill.WRITING), setOf("cambridge_essay")),
        "write_choice_task" to TaskSource(listOf(ExerciseSkill.WRITING), setOf("cambridge_part_two")),
        // Recording task types allow no digits, so the listening parts are named by what they are.
        "extracts" to listening("cambridge_extracts"),
        "sentence_completion" to listening("cambridge_sentence_completion"),
        "interview" to listening("cambridge_interview"),
        "multiple_matching_listening" to listening("cambridge_listening_matching"),
    )

    override fun report(skills: Map<String, SkillEstimate>): MockScoreReport {
        val r = CambridgeC1Advanced.result(skills)
        fun score(label: String, s: CambridgeC1Advanced.Score) = MockScore(label, s.bestText, s.lowText, s.highText, s.cefr?.name.orEmpty(), s.grade)
        val labels = mapOf(
            "reading" to "Reading", "use_of_english" to "Use of English", "writing" to "Writing", "listening" to "Listening", "speaking" to "Speaking",
        )
        return MockScoreReport(
            scale = "Cambridge English Scale, 160 to 210",
            overall = r?.let { score("Overall", it.overall) },
            sections = CambridgeC1Advanced.COMPONENTS.mapNotNull { key -> r?.components?.get(key)?.let { score(labels.getValue(key), it) } },
            notes = listOf(
                "This test does not change your Examelon level: Cambridge reports no level below B2, so it cannot place every learner. Your level comes from the placement test and the exams that cover A1 to C2.",
                "This is an Examelon estimate, not an official Cambridge score. Cambridge converts marks to its scale with its own tables; we estimate from your level.",
                "Cambridge reports a grade and a level only from 160. Under that this test shows \"Below 160\" and \"Below B2\".",
                "Reading and Use of English are one paper in the real exam, with a score each; here both come from the same answers unless the test measured them apart.",
                "Writing was marked by software. In the real exam trained examiners mark it.",
                "The real Speaking test is paired, with two examiners. Here you answer recorded questions, and software marks the recording.",
                "The range around each score is ours: Cambridge publishes none.",
            ),
        )
    }
}
