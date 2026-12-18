package app.examelon.server.domain.listening

import app.examelon.server.core.InvalidInput
import app.examelon.server.core.NotFound
import app.examelon.server.core.ServerProblem
import app.examelon.shared.api.ListeningPart
import app.examelon.shared.api.ListeningQuestion
import app.examelon.shared.api.ListeningResult
import app.examelon.shared.api.ListeningTest
import app.examelon.shared.api.ListeningTestList
import app.examelon.shared.api.ListeningTestSummary
import app.examelon.shared.api.PassageReview
import app.examelon.shared.api.QuestionReview
import app.examelon.shared.api.SubmitRequest
import app.examelon.shared.exercise.TaskTypes
import app.examelon.shared.scoring.ListeningScoring
import kotlin.math.roundToInt

/**
 * The rules of listening practice: what a learner may see, how an answer is scored, what a submission stores.
 * No HTTP in here (the routes translate), and blocking: call it from `Dispatchers.IO`.
 *
 * Scoring always happens here with the shared scorer; the app's own result is never trusted.
 */
class ListeningService(
    private val repository: ListeningRepository,
    /** Where the recordings are served from (the CDN), without a trailing slash. */
    cdnBaseUrl: String,
    /** Off for now (a product decision): no attempt, answer or score of a learner is stored. */
    private val recordAttempts: Boolean = false,
) {
    private val audioBase = cdnBaseUrl.trimEnd('/')

    /** The published tests, narrowed to the given exam codes when there are any. */
    fun tests(exams: List<String>): ListeningTestList {
        val tests = repository.publishedTests(exams.filter { it.isNotBlank() })
        // One query for every test's questions: a query per test is slow when the database is a network hop away.
        val passageIds = tests.flatMap { t -> t.parts.map { it.passageId } }.distinct()
        val perPassage = repository.questionsOf(passageIds).groupingBy { it.passageId }.eachCount()
        val taskTypes = repository.passages(passageIds).associate { it.id to it.taskType }
        return ListeningTestList(tests.map { summary(it, it.parts.sumOf { part -> perPassage[part.passageId] ?: 0 }, mainTaskType(it, taskTypes)) })
    }

    /** A published test as the learner sees it: **no answer keys, explanations or transcripts**. */
    fun test(id: String): ListeningTest {
        val stored = published(id) ?: throw NotFound("Unknown test")
        return assemble(stored) ?: throw ServerProblem("This test is incomplete")
    }

    /** Practice feedback for one question. Only questions of live tests: a draft's key must not be one guess of an id away. */
    fun check(questionId: String, answer: List<String>): QuestionReview {
        val question = repository.question(questionId)?.takeIf(::isLive) ?: throw NotFound("Unknown question")
        if (!validAnswer(answer)) throw InvalidInput("Invalid answer")
        return review(question, answer)
    }

    /** Scores every answer and returns the score with the full review. The attempt is stored only when [recordAttempts] is on (it is off). */
    fun submit(userId: String, testId: String, request: SubmitRequest): ListeningResult {
        val stored = published(testId) ?: throw NotFound("Unknown test")
        if (request.mode != "practice" && request.mode != "exam") throw InvalidInput("mode must be practice or exam")
        val passageIds = stored.parts.map { it.passageId }
        val questions = repository.questionsOf(passageIds)
        val byId = questions.associateBy { it.id }
        val given = request.answers.associate { it.questionId to it.answer }
        if (given.size != request.answers.size || given.keys.any { it !in byId } || given.values.any { !validAnswer(it) }) {
            throw InvalidInput("Answers must be unique, for this test's questions")
        }
        val reviews = questions.sortedBy { passageIds.indexOf(it.passageId) * 1000 + it.order }.map { review(it, given[it.id].orEmpty()) }
        val attemptId = if (!recordAttempts) java.util.UUID.randomUUID().toString() else repository.saveAttempt(
            userId, stored.id, request.mode,
            // Reported by the app and never used for scoring: kept inside sane bounds so the table stays tidy.
            request.replaysUsed.coerceIn(0, MAX_REPLAYS), request.durationSec.coerceIn(0, MAX_DURATION_SEC),
            reviews.map { AnswerRecord(it.questionId, it.answer, it.earned, it.max) },
        )
        val passages = repository.passages(passageIds).associateBy { it.id }
        val earned = reviews.sumOf { it.earned }
        val max = reviews.sumOf { it.max }
        return ListeningResult(
            attemptId = attemptId,
            testId = stored.id,
            earned = earned,
            max = max,
            percent = if (max > 0) (100 * earned / max).roundToInt() else 0,
            questions = reviews,
            passages = passageIds.mapNotNull { id -> passages[id]?.let { PassageReview(it.id, it.transcript) } },
        )
    }

    private fun published(id: String): StoredTest? = repository.test(id)?.takeIf { it.status == "published" }

    /** A question is live when its recording is published and a published test uses it. */
    private fun isLive(q: StoredQuestion): Boolean =
        repository.passage(q.passageId)?.status == "published" &&
            repository.publishedTests().any { test -> test.parts.any { it.passageId == q.passageId } }

    private fun summary(test: StoredTest, questionCount: Int, taskType: String?) = ListeningTestSummary(
        id = test.id, exam = test.exam, title = test.title, kind = test.kind, questionCount = questionCount, timeLimitSec = test.timeLimitSec,
        taskType = taskType,
    )

    /**
     * The task type most of a test's recordings have, as the shared type (an exam's own name for a task is grouped with
     * the same kind of task from other exams); a tie goes to the one that comes first in the test.
     */
    private fun mainTaskType(test: StoredTest, taskTypes: Map<String, String>): String? {
        val inOrder = test.parts.mapNotNull { taskTypes[it.passageId]?.let { t -> TaskTypes.canonical(TaskTypes.LISTENING, t) } }
        val counts = inOrder.groupingBy { it }.eachCount()
        return inOrder.distinct().maxByOrNull { counts.getValue(it) }
    }

    /** Builds the learner's view of a test. Null when a part's recording is missing. */
    private fun assemble(test: StoredTest): ListeningTest? {
        val passages = repository.passages(test.parts.map { it.passageId }).associateBy { it.id }
        val questions = repository.questionsOf(passages.keys).groupBy { it.passageId }
        val parts = test.parts.map { part ->
            val passage = passages[part.passageId] ?: return null
            ListeningPart(
                passageId = passage.id, title = part.title, instructions = part.instructions, accent = passage.accent,
                durationMs = passage.durationMs, audioUrl = "$audioBase/${passage.audioKey}", replayLimit = part.replayLimit,
                questions = questions[passage.id].orEmpty().map { it.forLearner() },
                imageUrl = passage.imageKey?.let { "$audioBase/$it" }, imageAlt = passage.imageAlt.takeIf { passage.imageKey != null },
            )
        }
        return ListeningTest(
            summary = summary(test, parts.sumOf { it.questions.size }, mainTaskType(test, passages.mapValues { it.value.taskType })),
            parts = parts,
        )
    }

    private fun review(q: StoredQuestion, answer: List<String>): QuestionReview {
        val score = ListeningScoring.score(q.engine, q.key, answer, q.maxScore.toDouble())
        return QuestionReview(
            questionId = q.id, passageId = q.passageId, earned = score.earned, max = score.max, correct = score.correct,
            answer = answer, key = q.key, explanation = q.explanation, evidence = q.evidence,
        )
    }

    private fun validAnswer(answer: List<String>) = answer.size <= MAX_ANSWER_SLOTS && answer.all { it.length <= MAX_ANSWER_LENGTH }

    /** Drops everything the learner must not see before answering: the key, the explanation, the evidence. */
    private fun StoredQuestion.forLearner() = ListeningQuestion(
        id = id, engine = engine, prompt = prompt, options = options, slotLabels = slotLabels,
        selectCount = selectCount, maxScore = maxScore,
    )

    private companion object {
        const val MAX_ANSWER_SLOTS = 40
        const val MAX_ANSWER_LENGTH = 500
        const val MAX_REPLAYS = 1_000
        const val MAX_DURATION_SEC = 24 * 3600
    }
}
