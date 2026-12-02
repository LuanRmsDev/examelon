package app.examelon.server.listening

import app.examelon.server.auth.RateLimits
import app.examelon.server.auth.SUPABASE_AUTH
import app.examelon.server.auth.limited
import app.examelon.server.auth.authUser
import app.examelon.server.db.AnswerRecord
import app.examelon.server.db.ListeningRepository
import app.examelon.server.db.StoredQuestion
import app.examelon.server.db.StoredTest
import app.examelon.server.listenrepeat.ApiError
import app.examelon.shared.api.CheckRequest
import app.examelon.shared.api.ListeningPart
import app.examelon.shared.api.ListeningQuestion
import app.examelon.shared.api.ListeningResult
import app.examelon.shared.api.ListeningTest
import app.examelon.shared.api.ListeningTestList
import app.examelon.shared.api.ListeningTestSummary
import app.examelon.shared.api.PassageReview
import app.examelon.shared.api.QuestionReview
import app.examelon.shared.api.SubmitRequest
import app.examelon.shared.scoring.ListeningScoring
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val MAX_ANSWER_SLOTS = 40
private const val MAX_ANSWER_LENGTH = 500

/**
 * Listening practice tests.
 *
 * Everything needs a signed-in learner: the question bank is the product's content, so it is not served to visitors.
 *
 * - `GET  /listening/tests?exam=`        the published tests; `exam` (repeatable) narrows them to those exam codes.
 * - `GET  /listening/tests/{id}`         a test with its parts and questions. **No answer keys, explanations or transcripts.**
 * - `POST /listening/questions/{id}/check` the answer to one question in, the review out: practice mode feedback.
 * - `POST /listening/tests/{id}/submit`  every answer in, the score and the full review out. The attempt is saved.
 *
 * Scoring always happens here with the shared scorer; the app's own result is never trusted.
 */
fun Route.listeningRoutes(repository: ListeningRepository, cdnBaseUrl: String, limits: RateLimits = RateLimits()) {
    val audioBase = cdnBaseUrl.trimEnd('/')
    route("/listening") {
        authenticate(SUPABASE_AUTH) {
            get("/tests") {
                call.response.header("Cache-Control", "private, max-age=300")
                val exams = call.request.queryParameters.getAll("exam").orEmpty().filter { it.isNotBlank() }
                val tests = withContext(Dispatchers.IO) { repository.publishedTests(exams).map { summary(it, repository) } }
                call.respond(ListeningTestList(tests))
            }

            get("/tests/{id}") {
                val stored = withContext(Dispatchers.IO) { repository.test(call.parameters["id"].orEmpty()) }
                    ?.takeIf { it.status == "published" }
                    ?: return@get call.respond(HttpStatusCode.NotFound, ApiError("Unknown test"))
                val test = withContext(Dispatchers.IO) { assemble(stored, repository, audioBase) }
                    ?: return@get call.respond(HttpStatusCode.InternalServerError, ApiError("This test is incomplete"))
                call.respond(test)
            }

            post("/questions/{id}/check") {
                if (call.limited(limits.checks)) return@post
                // Only questions of live tests: a draft's key must not be one guess of an id away.
                val question = withContext(Dispatchers.IO) { repository.question(call.parameters["id"].orEmpty())?.takeIf { isLive(it, repository) } }
                    ?: return@post call.respond(HttpStatusCode.NotFound, ApiError("Unknown question"))
                val answer = call.receive<CheckRequest>().answer
                if (!validAnswer(answer)) return@post call.respond(HttpStatusCode.BadRequest, ApiError("Invalid answer"))
                call.respond(review(question, answer))
            }

            post("/tests/{id}/submit") {
                if (call.limited(limits.submits)) return@post
                val stored = withContext(Dispatchers.IO) { repository.test(call.parameters["id"].orEmpty()) }
                    ?.takeIf { it.status == "published" }
                    ?: return@post call.respond(HttpStatusCode.NotFound, ApiError("Unknown test"))
                val request = call.receive<SubmitRequest>()
                if (request.mode != "practice" && request.mode != "exam") {
                    return@post call.respond(HttpStatusCode.BadRequest, ApiError("mode must be practice or exam"))
                }
                val passageIds = stored.parts.map { it.passageId }
                val questions = withContext(Dispatchers.IO) { repository.questionsOf(passageIds) }
                val byId = questions.associateBy { it.id }
                val given = request.answers.associate { it.questionId to it.answer }
                if (given.size != request.answers.size || given.keys.any { it !in byId } || given.values.any { !validAnswer(it) }) {
                    return@post call.respond(HttpStatusCode.BadRequest, ApiError("Answers must be unique, for this test's questions"))
                }
                val reviews = questions.sortedBy { passageIds.indexOf(it.passageId) * 1000 + it.order }
                    .map { review(it, given[it.id].orEmpty()) }
                val attemptId = withContext(Dispatchers.IO) {
                    repository.saveAttempt(
                        call.authUser.id, stored.id, request.mode,
                        request.replaysUsed.coerceAtLeast(0), request.durationSec.coerceAtLeast(0),
                        reviews.map { AnswerRecord(it.questionId, it.answer, it.earned, it.max) },
                    )
                }
                val passages = withContext(Dispatchers.IO) { repository.passages(passageIds) }.associateBy { it.id }
                val earned = reviews.sumOf { it.earned }
                val max = reviews.sumOf { it.max }
                call.respond(
                    ListeningResult(
                        attemptId = attemptId,
                        testId = stored.id,
                        earned = earned,
                        max = max,
                        percent = if (max > 0) (100 * earned / max).roundToInt() else 0,
                        questions = reviews,
                        passages = passageIds.mapNotNull { id -> passages[id]?.let { PassageReview(it.id, it.transcript) } },
                    ),
                )
            }
        }
    }
}

/** A question is live when its recording is published and a published test uses it. */
private fun isLive(q: StoredQuestion, repository: ListeningRepository): Boolean =
    repository.passage(q.passageId)?.status == "published" &&
        repository.publishedTests().any { test -> test.parts.any { it.passageId == q.passageId } }

private fun validAnswer(answer: List<String>) =
    answer.size <= MAX_ANSWER_SLOTS && answer.all { it.length <= MAX_ANSWER_LENGTH }

private fun review(q: StoredQuestion, answer: List<String>): QuestionReview {
    val score = ListeningScoring.score(q.engine, q.key, answer, q.maxScore.toDouble())
    return QuestionReview(
        questionId = q.id, passageId = q.passageId, earned = score.earned, max = score.max, correct = score.correct,
        answer = answer, key = q.key, explanation = q.explanation, evidence = q.evidence,
    )
}

private fun summary(test: StoredTest, repository: ListeningRepository): ListeningTestSummary =
    ListeningTestSummary(
        id = test.id, exam = test.exam, title = test.title, kind = test.kind,
        questionCount = repository.questionsOf(test.parts.map { it.passageId }).size,
        timeLimitSec = test.timeLimitSec,
    )

/** Builds the learner's view of a test. Returns null when a part's recording or questions are missing. */
private fun assemble(test: StoredTest, repository: ListeningRepository, audioBase: String): ListeningTest? {
    val passages = repository.passages(test.parts.map { it.passageId }).associateBy { it.id }
    val questions = repository.questionsOf(passages.keys).groupBy { it.passageId }
    val parts = test.parts.map { part ->
        val passage = passages[part.passageId] ?: return null
        ListeningPart(
            passageId = passage.id, title = part.title, instructions = part.instructions, accent = passage.accent,
            durationMs = passage.durationMs, audioUrl = "$audioBase/${passage.audioKey}", replayLimit = part.replayLimit,
            questions = questions[passage.id].orEmpty().map { it.forLearner() },
        )
    }
    return ListeningTest(
        summary = ListeningTestSummary(
            test.id, test.exam, test.title, test.kind, parts.sumOf { it.questions.size }, test.timeLimitSec,
        ),
        parts = parts,
    )
}

/** Drops everything the learner must not see before answering: the key, the explanation, the evidence. */
private fun StoredQuestion.forLearner() = ListeningQuestion(
    id = id, engine = engine, prompt = prompt, options = options, slotLabels = slotLabels,
    selectCount = selectCount, maxScore = maxScore,
)
