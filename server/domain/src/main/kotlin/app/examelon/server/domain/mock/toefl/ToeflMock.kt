package app.examelon.server.domain.mock.toefl

import app.examelon.server.domain.mock.MockExamDefinition
import app.examelon.server.domain.mock.MockScoreReport
import app.examelon.server.domain.mock.TaskSource
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.MockScore
import app.examelon.shared.exam.toefl.ToeflIbt
import app.examelon.shared.level.SkillEstimate

/** TOEFL iBT (2026 format). What it needs and where it is documented: `exams/toefl-ibt/README.md`. */
object ToeflMock : MockExamDefinition {
    override val profile = ToeflIbt.profile

    override val differences = listOf(
        "Writing and Speaking are marked by software only. In the real exam trained raters also mark them.",
        "Reading passages and listening talks are shorter than the real ones: talks run about one minute, not two.",
        "Some reading sets include heading-matching questions, which the real TOEFL does not use.",
        "The second stage of Reading and Listening is chosen by our own rule, not by ETS's calibrated model.",
        "The question pool is small, so a second test repeats some questions.",
        "The recordings use generated voices.",
    )

    override val sources: Map<String, TaskSource> = mapOf(
        "complete_words" to TaskSource(listOf(ExerciseSkill.READING), setOf("complete_words")),
        "read_daily_life" to TaskSource(listOf(ExerciseSkill.READING), setOf("notices_and_ads", "emails_and_letters", "workplace_documents")),
        "read_academic" to TaskSource(listOf(ExerciseSkill.READING), setOf("academic_texts", "news_and_features")),
        "build_sentence" to TaskSource(listOf(ExerciseSkill.GRAMMAR), setOf("build_sentence"), setOf(ExerciseEngine.ORDERING)),
        "write_email" to TaskSource(listOf(ExerciseSkill.READ_WRITE), setOf("email_to_friend")),
        "write_discussion" to TaskSource(listOf(ExerciseSkill.WRITING), setOf("academic_discussion")),
        "choose_response" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("toefl_choose_response")),
        "listen_conversation" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("toefl_conversation")),
        "listen_announcement" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("toefl_announcement")),
        "listen_talk" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("toefl_talk")),
    )

    override fun report(skills: Map<String, SkillEstimate>): MockScoreReport {
        val r = ToeflIbt.result(skills)
        fun score(label: String, e: ToeflIbt.Estimate) = MockScore(label, e.best.toString(), e.low.toString(), e.high.toString(), e.best.cefr.name)
        return MockScoreReport(
            scale = "TOEFL iBT, 1 to 6",
            overall = r?.let { score("Overall", it.overall) },
            sections = profile.sections.mapNotNull { s -> r?.sections?.get(s.skill)?.let { score(s.label, it) } },
            notes = listOf(
                "This is an Examelon estimate, not an official TOEFL score.",
                "Writing and Speaking were marked by software. In the real exam trained raters also mark them.",
                "In the real exam the second stage of Reading and Listening is chosen by a different, calibrated model.",
            ),
        )
    }
}
