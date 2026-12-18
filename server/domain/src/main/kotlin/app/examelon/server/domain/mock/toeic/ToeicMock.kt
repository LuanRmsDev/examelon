package app.examelon.server.domain.mock.toeic

import app.examelon.server.domain.mock.MockExamDefinition
import app.examelon.server.domain.mock.MockScoreReport
import app.examelon.server.domain.mock.TaskSource
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.MockScore
import app.examelon.shared.exam.toeic.ToeicLr
import app.examelon.shared.level.SkillEstimate

/** TOEIC Listening & Reading. What it needs and where it is documented: `exams/toeic-lr/README.md`. */
object ToeicMock : MockExamDefinition {
    override val profile = ToeicLr.profile

    private val CHOICE = setOf(ExerciseEngine.MULTIPLE_CHOICE)

    override val differences = listOf(
        "The real Listening section is paced by the recording. Here you move on when you are ready, inside the same 45 minutes.",
        "In the real Reading section you can go back to earlier questions. Here you cannot go back.",
        "Part 1 photos are free-licence pictures, mostly of scenes and objects. The real ones show more people doing things.",
        "Reading passages and talks are shorter than the real ones. Part 6 has no \"insert the sentence\" questions, and Part 7 has no text-message chains or charts.",
        "Part 3 conversations have two speakers at most and no questions about a graphic. Accents are US and UK only.",
        "The question pool is small, so a second test repeats many questions.",
        "The recordings use generated voices.",
    )

    override val sources: Map<String, TaskSource> = mapOf(
        "photographs" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("toeic_photographs")),
        "question_response" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("toeic_question_response")),
        "conversations" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("toeic_conversation")),
        "talks" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("toeic_talk")),
        // Part 5 is the shared grammar and vocabulary content that is tagged for this exam; only the multiple-choice items, as in the real part.
        "incomplete_sentences" to TaskSource(
            listOf(ExerciseSkill.GRAMMAR, ExerciseSkill.VOCABULARY),
            setOf(
                "agreement", "articles", "comparatives", "conditionals", "gerunds_infinitives", "linking", "modals", "passive", "prepositions",
                "quantifiers", "relative_clauses", "reported_speech", "tenses", "word_order",
                "collocations", "confusing_words", "everyday", "prepositions_vocab", "synonyms", "word_formation", "workplace",
            ),
            CHOICE, taggedFor = ToeicLr.CODE,
        ),
        "text_completion" to TaskSource(listOf(ExerciseSkill.READING), setOf("text_completion"), CHOICE, taggedFor = ToeicLr.CODE),
        "single_passages" to TaskSource(
            listOf(ExerciseSkill.READING), setOf("emails_and_letters", "notices_and_ads", "workplace_documents"), CHOICE, taggedFor = ToeicLr.CODE,
        ),
        "multiple_passages" to TaskSource(listOf(ExerciseSkill.READING), setOf("toeic_multiple_passages"), CHOICE),
    )

    override fun report(skills: Map<String, SkillEstimate>): MockScoreReport {
        val r = ToeicLr.result(skills)
        fun score(label: String, s: ToeicLr.Score) = MockScore(label, s.best.toString(), s.low.toString(), s.high.toString(), s.cefr.name)
        return MockScoreReport(
            scale = "TOEIC Listening & Reading, 10 to 990",
            overall = r?.let { score("Total", it.total) },
            sections = listOfNotNull(r?.let { score("Listening", it.listening) }, r?.let { score("Reading", it.reading) }),
            notes = listOf(
                "This is an Examelon estimate, not an official TOEIC score. ETS turns the number of right answers into a score with its own equating; we estimate from your level.",
                "The scores follow the CEFR minimums ETS recommends for each section. The range around each score is ours.",
                "The real Listening section is paced by the recording; here you move on when you are ready, inside the same 45 minutes.",
                "This test does not change your Examelon level: TOEIC levels stop at C1, so it cannot place every learner. Your level comes from the placement test and the exams that cover A1 to C2.",
            ),
        )
    }
}
