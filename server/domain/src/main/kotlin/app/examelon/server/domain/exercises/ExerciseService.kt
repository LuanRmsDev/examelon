package app.examelon.server.domain.exercises

import app.examelon.server.core.InvalidInput
import app.examelon.server.core.NotFound
import app.examelon.shared.api.ExerciseAttemptSummary
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseFacets
import app.examelon.shared.api.ExerciseHistory
import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.api.ExerciseResult
import app.examelon.shared.api.ExerciseSet
import app.examelon.shared.api.ExerciseSetList
import app.examelon.shared.api.ExerciseSetSummary
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.ExerciseSubmit
import app.examelon.shared.api.FacetCount
import app.examelon.shared.api.TopicExams
import app.examelon.shared.api.ItemReview
import app.examelon.shared.scoring.DictationScoring
import app.examelon.shared.scoring.ExerciseScoring
import app.examelon.shared.scoring.WritingScoring
import java.time.Instant
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * The rules of exercise practice: what a learner may see, how an answer is scored, what a submission stores.
 * No HTTP in here, and blocking: call it from `Dispatchers.IO`. Scoring always happens here with the shared scorer.
 */
class ExerciseService(
    private val repository: ExerciseRepository,
    /** Where a Listen & repeat clip's audio is, or null when the clip is unknown. */
    private val audioUrlOf: (String) -> String? = { null },
    private val now: () -> Instant = Instant::now,
    /** Off for now (a product decision): no attempt, answer or score of a learner is stored. */
    private val recordAttempts: Boolean = false,
) {
    /**
     * A page of the published sets of [skill] in a random order fixed by [seed], narrowed by topic, level and exam.
     * Ask again with the same seed and `offset = nextOffset` for the next page. A seed of 0 means "pick one".
     */
    fun sets(skill: ExerciseSkill, topic: String?, level: String?, exam: String?, seed: Long, offset: Int, limit: Int): ExerciseSetList {
        val matching = repository.publishedRows(skill).filter { r ->
            r.topic !in ExerciseContent.MOCK_ONLY_TOPICS && (topic.isNullOrBlank() || r.topic == topic) && (level.isNullOrBlank() || r.level == level) &&
                (exam.isNullOrBlank() || exam in r.exams)
        }
        val useSeed = if (seed != 0L) seed else Random.nextLong(1, Long.MAX_VALUE)
        val shuffled = matching.shuffled(Random(useSeed))
        val from = offset.coerceIn(0, shuffled.size)
        val page = shuffled.drop(from).take(limit.coerceIn(1, MAX_PAGE))
        val next = (from + page.size).takeIf { it < shuffled.size }
        return ExerciseSetList(page.map(::summary), shuffled.size, useSeed, next)
    }

    fun facets(skill: ExerciseSkill): ExerciseFacets {
        val rows = repository.publishedRows(skill).filter { it.topic !in ExerciseContent.MOCK_ONLY_TOPICS }
        fun count(values: List<String>) = values.groupingBy { it }.eachCount().map { FacetCount(it.key, it.value) }.sortedBy { it.value }
        return ExerciseFacets(
            topics = count(rows.map { it.topic }), levels = count(rows.map { it.level }),
            exams = count(rows.flatMap { it.exams }), sets = rows.size, items = rows.sumOf { it.itemCount },
            topicExams = rows.groupBy { it.topic }.map { (topic, sets) -> TopicExams(topic, sets.flatMap { it.exams }.distinct().sorted()) }.sortedBy { it.topic },
        )
    }

    /** A published set as the learner sees it: **no answer keys or explanations**. */
    fun set(id: String): ExerciseSet = shown(published(id))

    /** The same view of a set the caller has already read (and checked is published), so it is not read from the database again. */
    fun shown(s: StoredSet): ExerciseSet {
        return ExerciseSet(
            summary = summary(s), instructions = s.instructions, passage = s.passage,
            items = s.items.map(::shown),
        )
    }

    /** One question as the learner sees it: no key, no explanation. */
    fun shown(it: ItemFields) =
        ExerciseItem(it.id, it.engine, it.prompt, it.options, it.slotLabels, it.selectCount, it.maxScore, it.minWords, it.maxWords, it.audioClipId?.let(audioUrlOf))

    /**
     * Scores every answer and returns the score with the full review. Nothing of what the learner answered is stored unless
     * [recordAttempts] is on (it is off): the answers only live in this request.
     */
    fun submit(userId: String, setId: String, request: ExerciseSubmit): ExerciseResult {
        val s = published(setId)
        if (request.mode != "practice" && request.mode != "exam") throw InvalidInput("mode must be practice or exam")
        val byId = s.items.associateBy { it.id }
        val given = request.answers.associate { it.questionId to it.answer }
        if (given.size != request.answers.size || given.keys.any { it !in byId } ||
            given.values.any { a -> a.size > MAX_SLOTS || a.any { it.length > MAX_WRITTEN } }
        ) throw InvalidInput("Answers must be unique, for this set's items")
        val reviews = s.items.map { q -> scoreItem(q, given[q.id].orEmpty()) }
        val earned = reviews.sumOf { it.earned }
        val max = reviews.sumOf { it.max }
        val attemptId = UUID.randomUUID().toString()
        if (recordAttempts) {
            repository.saveAttempt(
                attemptId, userId, s.id, request.mode, earned, max, request.durationSec.coerceIn(0, MAX_DURATION_SEC),
                Json.encodeToString(ListSerializer(app.examelon.shared.api.AnswerSubmission.serializer()), request.answers), now(),
            )
        }
        return ExerciseResult(attemptId, s.id, earned, max, if (max > 0) (100 * earned / max).roundToInt() else 0, reviews)
    }

    /**
     * Scores one answer against its item's key. The one place an exercise answer is scored, shared with the placement test.
     * [words]: the length a mock test's task asks for, in place of the item's own range (written responses only).
     */
    fun scoreItem(q: ItemFields, answer: List<String>, words: IntRange? = null): ItemReview {
        if (q.engine == ExerciseEngine.WRITTEN_RESPONSE) {
            val text = answer.firstOrNull().orEmpty()
            val a = WritingScoring.assess(text, words?.first ?: q.minWords, words?.last ?: q.maxWords, q.key.slots)
            val earned = (a.fraction * q.maxScore * 2).roundToInt() / 2.0
            return ItemReview(q.id, earned, q.maxScore.toDouble(), earned >= q.maxScore * 0.8, answer, q.key, q.explanation, a.feedback)
        }
        if (q.engine == ExerciseEngine.DICTATION) {
            val a = DictationScoring.assess(q.key.correct.first(), answer.firstOrNull().orEmpty(), q.key.slots.mapNotNull { it.firstOrNull() })
            val earned = (a.fraction * q.maxScore * 2).roundToInt() / 2.0
            return ItemReview(q.id, earned, q.maxScore.toDouble(), a.fraction >= 0.999, answer, q.key, q.explanation, a.feedback)
        }
        if (answer.any { it.length > MAX_ANSWER }) throw InvalidInput("An answer is too long")
        val score = ExerciseScoring.score(q.engine, q.key, answer, q.maxScore.toDouble())
        return ItemReview(q.id, score.earned, score.max, score.correct, answer, q.key, q.explanation)
    }

    fun history(userId: String): ExerciseHistory = ExerciseHistory(
        repository.attempts(userId, HISTORY_LIMIT).map {
            ExerciseAttemptSummary(it.id, it.setId, it.title, it.skill, if (it.max > 0) (100 * it.earned / it.max).roundToInt() else 0, it.earned, it.max, it.finishedAt.toString())
        },
    )

    /** A set Practice may open: published, and not one kept for mock tests. */
    private fun published(id: String): StoredSet =
        repository.set(id)?.takeIf { it.status == "published" && it.topic !in ExerciseContent.MOCK_ONLY_TOPICS } ?: throw NotFound("Unknown set")

    private fun summary(s: StoredSet) = ExerciseSetSummary(s.id, s.skill, s.title, s.topic, s.level, s.exams, s.items.size, s.passage != null, s.timeLimitSec)

    private fun summary(r: SetRow) = ExerciseSetSummary(r.id, r.skill, r.title, r.topic, r.level, r.exams, r.itemCount, r.hasPassage, r.timeLimitSec)

    private companion object {
        const val MAX_PAGE = 30
        const val MAX_SLOTS = 40
        const val MAX_ANSWER = 500
        const val MAX_WRITTEN = 6000
        const val MAX_DURATION_SEC = 24 * 3600
        const val HISTORY_LIMIT = 100
    }
}
