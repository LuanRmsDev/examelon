package app.examelon.server.placement

import app.examelon.server.exercises.ExerciseRepository
import app.examelon.server.exercises.ExerciseService
import app.examelon.server.limits.Metrics
import app.examelon.server.limits.UsageService
import app.examelon.server.plan.PlanService
import app.examelon.server.platform.InvalidInput
import app.examelon.server.platform.NotFound
import app.examelon.server.platform.PremiumRequired
import app.examelon.server.platform.ServerProblem
import app.examelon.server.results.ResultsService
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.PlacementPart
import app.examelon.shared.api.PlacementResult
import app.examelon.shared.api.PlacementSession
import app.examelon.shared.api.PlacementSubmit
import app.examelon.shared.api.TestKinds
import app.examelon.shared.level.Cefr
import app.examelon.shared.level.Evidence
import java.time.Clock
import java.time.Duration
import java.util.UUID
import kotlin.random.Random

/**
 * The placement test: a ladder of short blocks (A2, B1, B2, C1) in grammar, vocabulary, reading and listening, built on the server
 * from published exercise sets. It is the first form of the test in `docs/14-plans-limits-and-progress-plan.md`: fixed, not
 * adaptive, and it leaves speaking and writing out for now. The server remembers which questions it handed out, scores the answers
 * with the shared scorer, and gives the evidence to [ResultsService], the one place that sets a level. No answer is stored.
 *
 * A free learner may take it once; a premium learner as often as they like. It counts as the day's one test for a free learner
 * from the moment it starts.
 */
class PlacementService(
    private val exerciseRepository: ExerciseRepository,
    private val exercises: ExerciseService,
    private val sessions: PlacementRepository,
    private val results: ResultsService,
    private val plans: PlanService,
    private val usage: UsageService?,
    private val clock: Clock = Clock.systemUTC(),
    private val random: Random = Random.Default,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    fun start(userId: String): PlacementSession {
        if (!plans.isPremium(userId) && results.placementsTaken(userId) >= 1) {
            throw PremiumRequired("The free plan includes one placement test. Premium lets you take it again.")
        }
        val built = build()
        // Counted when it starts, after the test exists, so a server that cannot build one costs the learner nothing.
        usage?.consume(userId, Metrics.TEST)
        val id = newId()
        val now = clock.instant()
        sessions.purgeBefore(now.minus(KEEP))
        sessions.create(StoredPlacementSession(id, userId, now, built.map { it.issued }))
        return PlacementSession(id, built.map { it.part }, now.plus(OPEN_FOR).toString())
    }

    fun submit(userId: String, sessionId: String, request: PlacementSubmit): PlacementResult {
        val session = sessions.open(userId, sessionId, clock.instant().minus(OPEN_FOR)) ?: throw NotFound("This test is no longer open. Start a new one.")
        val given = HashMap<Pair<Int, String>, List<String>>()
        for (a in request.answers) {
            val part = session.parts.getOrNull(a.part)
            if (part == null || a.itemId !in part.itemIds || given.put(a.part to a.itemId, a.answer) != null) {
                throw InvalidInput("Answers must be unique, for the questions of this test")
            }
            if (a.answer.size > MAX_SLOTS) throw InvalidInput("An answer is too long")
        }
        val evidence = HashMap<String, MutableList<Evidence>>()
        var answered = 0
        var total = 0
        session.parts.forEachIndexed { index, part ->
            val stored = exerciseRepository.set(part.setId) ?: throw ServerProblem("This test could not be scored. Try again later.")
            val level = Cefr.fromCode(part.level) ?: throw ServerProblem("This test could not be scored. Try again later.")
            for (itemId in part.itemIds) {
                val item = stored.items.firstOrNull { it.id == itemId } ?: throw ServerProblem("This test could not be scored. Try again later.")
                val answer = given[index to itemId].orEmpty()
                if (answer.any { it.isNotBlank() }) answered++
                total++
                val review = exercises.scoreItem(item, answer)
                evidence.getOrPut(part.skill) { ArrayList() } += Evidence(level, review.earned, review.max)
            }
        }
        // Only now is the session used up: scoring that fails above leaves the learner's test open.
        if (!sessions.claim(userId, sessionId, clock.instant())) throw NotFound("This test is no longer open. Start a new one.")
        val result = results.record(userId, TestKinds.PLACEMENT, evidence, request.durationSec.coerceIn(0, MAX_DURATION_SEC))
            ?: throw ServerProblem("This test could not be scored. Try again later.")
        return PlacementResult(result, answered, total)
    }

    private class Built(val part: PlacementPart, val issued: IssuedPart)

    /** One block per level for each skill that has content at two levels or more; fewer than that cannot place anyone. */
    private fun build(): List<Built> {
        val blocks = ArrayList<Built>()
        for ((source, skill, perBlock) in SKILLS) {
            val rows = exerciseRepository.publishedRows(source)
            val perSkill = ArrayList<Built>()
            for (level in LADDER) {
                val candidates = rows.filter { it.level == level.name && it.itemCount >= MIN_ITEMS }
                val row = candidates.randomOrNull(random) ?: continue
                val set = exercises.set(row.id)
                val items = set.items.take(perBlock)
                perSkill += Built(PlacementPart(skill, set.copy(items = items)), IssuedPart(skill, level.name, row.id, items.map { it.id }))
            }
            if (perSkill.size >= MIN_LEVELS) blocks += perSkill
        }
        if (blocks.isEmpty()) throw ServerProblem("The placement test is not ready yet. Try again later.")
        return blocks
    }

    private data class Spec(val source: ExerciseSkill, val skill: String, val itemsPerBlock: Int)

    private companion object {
        val LADDER = listOf(Cefr.A2, Cefr.B1, Cefr.B2, Cefr.C1)
        val SKILLS = listOf(
            Spec(ExerciseSkill.GRAMMAR, "grammar", 3),
            Spec(ExerciseSkill.VOCABULARY, "vocabulary", 3),
            Spec(ExerciseSkill.READING, "reading", 3),
            Spec(ExerciseSkill.LISTEN_WRITE, "listening", 2),
        )
        const val MIN_ITEMS = 2
        const val MIN_LEVELS = 2
        const val MAX_SLOTS = 40
        const val MAX_DURATION_SEC = 6 * 3600
        val OPEN_FOR: Duration = Duration.ofHours(3)
        val KEEP: Duration = Duration.ofDays(2)
    }
}
