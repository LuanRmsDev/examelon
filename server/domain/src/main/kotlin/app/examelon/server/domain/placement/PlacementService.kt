package app.examelon.server.domain.placement

import app.examelon.server.core.InvalidInput
import app.examelon.server.core.NotFound
import app.examelon.server.core.PremiumRequired
import app.examelon.server.core.ServerProblem
import app.examelon.server.domain.exercises.ExerciseRepository
import app.examelon.server.domain.exercises.ExerciseService
import app.examelon.server.domain.exercises.SetRow
import app.examelon.server.domain.exercises.StoredSet
import app.examelon.server.domain.limits.Metrics
import app.examelon.server.domain.limits.UsageService
import app.examelon.server.domain.listenrepeat.Clip
import app.examelon.server.domain.listenrepeat.ClipCatalog
import app.examelon.server.domain.listenrepeat.ListenRepeatService
import app.examelon.server.domain.listenrepeat.WavAudio
import app.examelon.server.domain.plan.PlanService
import app.examelon.server.domain.results.ResultsService
import app.examelon.shared.api.AttemptResponse
import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.PlacementClip
import app.examelon.shared.api.PlacementPart
import app.examelon.shared.api.PlacementResult
import app.examelon.shared.api.PlacementSession
import app.examelon.shared.api.PlacementSpeakingAck
import app.examelon.shared.api.PlacementSubmit
import app.examelon.shared.api.ReviewQuestion
import app.examelon.shared.api.SpeakingReview
import app.examelon.shared.api.TestKinds
import app.examelon.shared.level.Cefr
import app.examelon.shared.level.Evidence
import app.examelon.shared.scoring.FluencyScoring
import app.examelon.shared.scoring.PronunciationScoring
import app.examelon.shared.scoring.SpeechTiming
import java.time.Clock
import java.time.Duration
import java.util.UUID
import kotlin.math.ceil
import kotlin.random.Random
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

/**
 * The placement test: a ladder of short blocks (A2, B1, B2, C1) in grammar, vocabulary, reading and listening, built on the server
 * from published exercise sets, plus speaking (four sentences to listen to and say back, one per level, easier to harder, from the Listen & repeat
 * clips) when a speech recognizer is set up. The speaking sentences are in a generated (text-to-speech) voice, which is clear and
 * easy to follow; half of the listening questions are in a generated voice and half in a real person's, because learners hear
 * generated voices all day and real ones in the exam; a clip's `voice` says which. Without clips of the wanted kind the test uses
 * what it has. Speaking is not one level: it gives two, **pronunciation** (how clearly the words came
 * out) and **fluency** (pace, pauses and completeness), so a test measures six skills. At most [MAX_QUESTIONS] questions. It is the first form of the test in
 * `docs/14-plans-limits-and-progress-plan.md`: fixed, not adaptive, and it leaves writing out for now. The server remembers which
 * questions it handed out, scores the answers with the shared scorer, and gives the evidence to [ResultsService], the one place
 * that sets a level. When the test is sent the server keeps a review of every question (what was asked, answered and the right
 * answer) for the learner to look at again; recordings are never kept.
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
    /** The clips and the scorer for the speaking questions. Without them (or without a speech recognizer) the test has no speaking. */
    private val clips: ClipCatalog? = null,
    private val speech: ListenRepeatService? = null,
) {
    private val log = LoggerFactory.getLogger(PlacementService::class.java)

    fun start(userId: String): PlacementSession {
        val began = System.nanoTime()
        val allowed = plans.freeLimits().placementTests
        if (allowed != null && !plans.isPremium(userId) && results.placementsTaken(userId) >= allowed) {
            throw PremiumRequired(
                if (allowed == 1) "The free plan includes one placement test. Premium lets you take it again."
                else "The free plan includes $allowed placement tests. Premium lets you take it again.",
            )
        }
        val built = build()
        val speaking = buildSpeaking()
        // Counted when it starts, after the test exists, so a server that cannot build one costs the learner nothing.
        usage?.consume(userId, Metrics.TEST)
        val id = newId()
        val now = clock.instant()
        sessions.purgeBefore(now.minus(KEEP))
        sessions.create(StoredPlacementSession(id, userId, now, built.map { it.issued }))
        if (speaking.isNotEmpty()) sessions.createSpeaking(id, userId, speaking)
        val asked = speaking.mapIndexed { i, c ->
            val clip = clips!![c.clipId]!!
            PlacementClip(i, clips.audioUrl(c.clipId) ?: "/v1/listen-repeat/clips/${c.clipId}/audio", clip.durationMs)
        }
        // The server logs no requests, so this line is how a slow start shows up: the database is remote and each read costs time.
        log.info("Placement test built in {} ms ({} questions, {} speaking)", (System.nanoTime() - began) / 1_000_000, built.sumOf { it.part.set.items.size }, asked.size)
        return PlacementSession(id, built.map { it.part }, now.plus(OPEN_FOR).toString(), asked)
    }

    /**
     * Scores the recording of speaking question [index] and keeps the result with the test. Nothing is told to the learner (no
     * score, no sentence): that is for the review. A question is answered once; a recording that could not be analysed does not use it up.
     */
    suspend fun speak(userId: String, sessionId: String, index: Int, wav: ByteArray): PlacementSpeakingAck {
        val speech = speech ?: throw NotFound("This test has no speaking questions.")
        sessions.open(userId, sessionId, clock.instant().minus(OPEN_FOR)) ?: throw NotFound("This test is no longer open. Start a new one.")
        val slot = sessions.speaking(userId, sessionId).getOrNull(index) ?: throw NotFound("There is no such speaking question.")
        if (slot.result != null) throw InvalidInput("This speaking question was already answered")
        val attempt = speech.attempt(slot.clipId, wav)
        val spoken = measure(attempt, wav, clips?.get(slot.clipId)?.durationMs ?: 0)
        if (!sessions.recordSpeaking(userId, sessionId, index, Json.encodeToString(SpokenAttempt.serializer(), spoken))) {
            throw InvalidInput("This speaking question was already answered")
        }
        return PlacementSpeakingAck(index)
    }

    /** What the recording shows (pace and pauses, from the audio) and what the recognizer understood, as the two scores. */
    private fun measure(attempt: AttemptResponse, wav: ByteArray, referenceMs: Int): SpokenAttempt {
        val audio = WavAudio.parse(wav)?.trimmed(paddingMs = 0)
        val timing = if (audio == null || audio.samples.isEmpty()) SpeechTiming(0, 0, 0)
        else audio.pauses(FluencyScoring.PAUSE_MS).let { (count, longest) -> SpeechTiming((audio.seconds * 1000).toInt(), count, longest) }
        return SpokenAttempt(
            attempt, PronunciationScoring.score(attempt.words), FluencyScoring.score(timing, referenceMs, attempt.words),
            FluencyScoring.notes(timing, referenceMs, attempt.words),
        )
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
        val questions = ArrayList<ReviewQuestion>()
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
                val scored = exercises.scoreItem(item, answer)
                evidence.getOrPut(part.skill) { ArrayList() } += Evidence(level, scored.earned, scored.max)
                questions += ReviewQuestion(part.skill, part.level, stored.instructions, stored.passage, item = exercises.shown(item), review = scored, earned = scored.earned, max = scored.max)
            }
        }
        // Speaking: a question that was not recorded scores nothing, but when nothing at all was recorded (no microphone) the skill is left unmeasured.
        val slots = sessions.speaking(userId, sessionId)
        val attempts = slots.map { it.result?.let { json -> Json.decodeFromString(SpokenAttempt.serializer(), json) } }
        if (attempts.any { it != null }) {
            slots.forEachIndexed { i, slot ->
                val level = Cefr.fromCode(slot.level) ?: throw ServerProblem("This test could not be scored. Try again later.")
                val attempt = attempts[i]
                evidence.getOrPut("pronunciation") { ArrayList() } += Evidence(level, (attempt?.pronunciation ?: 0) / 100.0, 1.0)
                evidence.getOrPut("fluency") { ArrayList() } += Evidence(level, (attempt?.fluency ?: 0) / 100.0, 1.0)
                questions += speakingReview(slot.clipId, slot.level, attempt)
            }
        } else {
            slots.forEach { questions += speakingReview(it.clipId, it.level, null) }
        }
        answered += attempts.count { it != null }
        total += slots.size
        // Only now is the session used up: scoring that fails above leaves the learner's test open.
        if (!sessions.claim(userId, sessionId, clock.instant())) throw NotFound("This test is no longer open. Start a new one.")
        val result = results.record(userId, TestKinds.PLACEMENT, evidence, request.durationSec.coerceIn(0, MAX_DURATION_SEC))
            ?: throw ServerProblem("This test could not be scored. Try again later.")
        // The review is for the learner to look at again: if it cannot be kept they still get their level.
        val kept = try { results.saveReview(userId, result.id, questions); true } catch (e: Exception) { log.warn("Could not keep the review of a placement test", e); false }
        return PlacementResult(result.copy(hasReview = kept), answered, total)
    }

    private fun speakingReview(clipId: String, level: String, spoken: SpokenAttempt?): ReviewQuestion {
        val attempt = spoken?.attempt
        return ReviewQuestion(
            "speaking", level,
            speaking = SpeakingReview(
                referenceText = attempt?.referenceText ?: clips?.get(clipId)?.text.orEmpty(), transcript = attempt?.transcript, score = attempt?.score ?: 0,
                rating = attempt?.rating ?: app.examelon.shared.api.Rating.RETRY, words = attempt?.words.orEmpty(),
                audioUrl = clips?.let { it.audioUrl(clipId) ?: "/v1/listen-repeat/clips/$clipId/audio" }, recorded = attempt != null,
                pronunciation = spoken?.pronunciation ?: 0, fluency = spoken?.fluency ?: 0, notes = spoken?.notes.orEmpty(),
            ),
            earned = ((spoken?.pronunciation ?: 0) + (spoken?.fluency ?: 0)) / 200.0, max = 1.0,
        )
    }

    /** Speaking questions from the clips, easier to harder: the clips sorted by length are cut into four bands, one per level. */
    private fun buildSpeaking(): List<IssuedClip> {
        val catalog = clips ?: return emptyList()
        if (speech?.canListen != true) return emptyList()
        val sorted = catalog.clips.sortedWith(compareBy({ it.wordCount }, { it.id }))
        if (sorted.size < SPEAKING_PER_LEVEL * MIN_LEVELS) return emptyList()
        val bands = sorted.chunked(ceil(sorted.size / LADDER.size.toDouble()).toInt())
        if (bands.size < MIN_LEVELS) return emptyList()
        return bands.flatMapIndexed { i, band -> pickGenerated(band, SPEAKING_PER_LEVEL).map { IssuedClip(it.id, LADDER[i].name) } }
    }

    /**
     * [n] clips from [band], in a generated (text-to-speech) voice: a learner repeating a sentence is helped by hearing it clearly, so the
     * speaking questions use generated voices. A band with too few of them is filled with real ones, so the test is never short.
     */
    private fun pickGenerated(band: List<Clip>, n: Int): List<Clip> =
        (band.filter { it.synthetic }.shuffled(random) + band.filterNot { it.synthetic }.shuffled(random)).take(n)

    /** Half from each list (the extra one of an odd number from [second]); when one list is short the other fills the rest. */
    private fun <T> mixHalf(first: List<T>, second: List<T>, n: Int): List<T> {
        var a = minOf(n / 2, first.size)
        var b = minOf(n - n / 2, second.size)
        a += minOf(n - a - b, first.size - a)
        b += minOf(n - a - b, second.size - b)
        return first.take(a) + second.take(b)
    }

    /** The ids of the listening items of [stored] that a generated voice says: their clip says so. Unknown clips count as real. */
    private fun syntheticItems(stored: StoredSet?): Set<String> {
        val catalog = clips ?: return emptySet()
        return stored?.items.orEmpty().filter { q -> q.audioClipId?.let { catalog[it]?.synthetic } == true }.map { it.id }.toSet()
    }

    /** [n] listening items of a set, half in a generated voice and half in a real one when the set has both, in the set's own order. */
    private fun mixedListening(stored: StoredSet?, shown: List<ExerciseItem>, n: Int): List<ExerciseItem> {
        val synthetic = syntheticItems(stored)
        val chosen = mixHalf(shown.filter { it.id in synthetic }.shuffled(random), shown.filter { it.id !in synthetic }.shuffled(random), n)
            .map { it.id }.toSet()
        return shown.filter { it.id in chosen }
    }

    /**
     * A listening set that can give both voices is preferred. Only the few random sets in [tried] ([MAX_SET_TRIES] per level) are
     * looked at, and they were all read together beforehand: the database is remote and every read costs time.
     */
    private fun pickListeningSet(tried: List<SetRow>, perBlock: Int, loaded: Map<String, StoredSet>): SetRow? =
        tried.firstOrNull { row ->
            val stored = loaded[row.id]
            val synthetic = syntheticItems(stored).size
            synthetic >= perBlock / 2 && (stored?.items?.size ?: 0) - synthetic >= perBlock - perBlock / 2
        } ?: tried.firstOrNull { loaded[it.id] != null }

    private class Built(val part: PlacementPart, val issued: IssuedPart)

    /**
     * One block per level for each skill that has content at two levels or more; fewer than that cannot place anyone. Two reads
     * in all: the rows of every skill, then every set that could be used (a few per level) together.
     */
    private fun build(): List<Built> {
        val blocks = ArrayList<Built>()
        val rowsBySkill = exerciseRepository.publishedRows(SKILLS.map { it.source }).groupBy { it.skill }
        // Decide which sets to look at first, then read them all in one go.
        val looks = SKILLS.associateWith { spec ->
            LADDER.map { level ->
                val candidates = rowsBySkill[spec.source].orEmpty().filter { it.level == level.name && it.itemCount >= MIN_ITEMS }.shuffled(random)
                if (spec.source == ExerciseSkill.LISTEN_WRITE) candidates.take(MAX_SET_TRIES) else candidates.take(1)
            }
        }
        val loaded = exerciseRepository.sets(looks.values.flatten().flatten().map { it.id }.distinct()).filter { it.status == "published" }.associateBy { it.id }
        for (spec in SKILLS) {
            val perSkill = ArrayList<Built>()
            LADDER.forEachIndexed { i, level ->
                val tried = looks.getValue(spec)[i]
                val listening = spec.source == ExerciseSkill.LISTEN_WRITE
                val row = (if (listening) pickListeningSet(tried, spec.itemsPerBlock, loaded) else tried.firstOrNull { loaded[it.id] != null }) ?: return@forEachIndexed
                val stored = loaded.getValue(row.id)
                val set = exercises.shown(stored)
                val items = if (listening) mixedListening(stored, set.items, spec.itemsPerBlock) else set.items.take(spec.itemsPerBlock)
                perSkill += Built(PlacementPart(spec.skill, set.copy(items = items)), IssuedPart(spec.skill, level.name, row.id, items.map { it.id }))
            }
            if (perSkill.size >= MIN_LEVELS) blocks += perSkill
        }
        if (blocks.isEmpty()) throw ServerProblem("The placement test is not ready yet. Try again later.")
        // The test never has more than MAX_QUESTIONS questions, speaking included: shorten the longest block until it fits.
        val room = MAX_QUESTIONS - SPEAKING_PER_LEVEL * LADDER.size
        var left = blocks.sumOf { it.part.set.items.size }
        val kept = blocks.map { it.part.set.items.size }.toMutableList()
        while (left > room) { val i = kept.indices.maxBy { kept[it] }; kept[i]--; left-- }
        return blocks.mapIndexed { i, b ->
            if (kept[i] == b.part.set.items.size) b
            else Built(b.part.copy(set = b.part.set.copy(items = b.part.set.items.take(kept[i]))), IssuedPart(b.issued.skill, b.issued.level, b.issued.setId, b.issued.itemIds.take(kept[i])))
        }
    }

    private data class Spec(val source: ExerciseSkill, val skill: String, val itemsPerBlock: Int)

    private companion object {
        val LADDER = listOf(Cefr.A2, Cefr.B1, Cefr.B2, Cefr.C1)
        val SKILLS = listOf(
            Spec(ExerciseSkill.GRAMMAR, "grammar", 2),
            Spec(ExerciseSkill.VOCABULARY, "vocabulary", 2),
            Spec(ExerciseSkill.READING, "reading", 2),
            Spec(ExerciseSkill.LISTEN_WRITE, "listening", 4),
        )
        /** Per level: 1 speaking question, so the whole test is 8 + 8 + 8 + 16 + 4 = 44 questions. */
        const val SPEAKING_PER_LEVEL = 1
        const val MAX_QUESTIONS = 50
        const val MIN_ITEMS = 2
        /** How many random sets of a level are looked at for one that has both voices. */
        const val MAX_SET_TRIES = 4
        const val MIN_LEVELS = 2
        const val MAX_SLOTS = 40
        const val MAX_DURATION_SEC = 6 * 3600
        val OPEN_FOR: Duration = Duration.ofHours(3)
        val KEEP: Duration = Duration.ofDays(2)
    }
}
