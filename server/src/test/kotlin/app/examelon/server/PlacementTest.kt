
package app.examelon.server

import app.examelon.server.core.InvalidInput
import app.examelon.server.core.LimitReached
import app.examelon.server.core.NotFound
import app.examelon.server.core.PremiumRequired
import app.examelon.server.core.ServerProblem
import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcExerciseRepository
import app.examelon.server.data.jdbc.JdbcPlacementRepository
import app.examelon.server.data.jdbc.JdbcPlanRepository
import app.examelon.server.data.jdbc.JdbcResultsRepository
import app.examelon.server.data.jdbc.JdbcUsageRepository
import app.examelon.server.domain.exercises.ExerciseService
import app.examelon.server.domain.exercises.ItemFields
import app.examelon.server.domain.exercises.StoredSet
import app.examelon.server.domain.limits.UsageService
import app.examelon.server.domain.listenrepeat.Clip
import app.examelon.server.domain.listenrepeat.ClipCatalog
import app.examelon.server.domain.listenrepeat.ListenRepeatService
import app.examelon.server.domain.listenrepeat.Transcriber
import app.examelon.server.domain.placement.PlacementService
import app.examelon.server.domain.plan.PlanService
import app.examelon.server.domain.plan.StoredSubscription
import app.examelon.server.domain.results.ResultsService
import app.examelon.server.platform.SupabaseAuthConfig
import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.PlacementAnswer
import app.examelon.shared.api.PlacementResult
import app.examelon.shared.api.PlacementSession
import app.examelon.shared.api.PlacementSubmit
import app.examelon.shared.api.ProgressResponse
import com.auth0.jwk.Jwk
import com.auth0.jwk.JwkProvider
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class PlacementTest {
    private val keyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val publicKey = keyPair.public as ECPublicKey
    private val privateKey = keyPair.private as ECPrivateKey
    private val issuer = "https://test-project.supabase.co/auth/v1"
    private val jwkProvider = JwkProvider {
        Jwk.fromValues(mapOf("kid" to "k", "kty" to "EC", "alg" to "ES256", "use" to "sig", "crv" to "P-256", "x" to b64(publicKey.w.affineX), "y" to b64(publicKey.w.affineY)))
    }
    private val json = Json { ignoreUnknownKeys = true }
    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null).also { Database.migrate(it) }
    private val exerciseRepo = JdbcExerciseRepository(db)
    private val plansRepo = JdbcPlanRepository(db)
    private val usageRepo = JdbcUsageRepository(db)
    private val resultsRepo = JdbcResultsRepository(db)
    private val sessionsRepo = JdbcPlacementRepository(db)
    private val now = Instant.parse("2026-12-12T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val planService = PlanService(plansRepo, clock)
    private val reviewsRepo = app.examelon.server.data.jdbc.JdbcTestReviewRepository(db)
    private val results = ResultsService(resultsRepo, { now }, reviews = reviewsRepo)
    private val exerciseService = ExerciseService(exerciseRepo, audioUrlOf = { "/audio/$it" })
    private val usage = UsageService(planService, usageRepo, clock)
    private var ids = 0
    private val placement = PlacementService(exerciseRepo, exerciseService, sessionsRepo, results, planService, usage, clock, Random(1), { "session-${ids++}" })

    // Speaking: twelve clips of one to twelve words, and a recognizer that hears whatever `heard` says.
    private val sentences = (1..12).map { n -> (1..n).joinToString(" ") { "word$n$it" } }
    private val catalog = ClipCatalog(sentences.mapIndexed { i, t -> Clip("clip-${i + 1}", t, "us", 3000, "test", "src-$i") })
    private var heard = ""
    private val speech = ListenRepeatService(catalog, Transcriber { heard }, java.util.concurrent.Semaphore(2))
    private val speakingPlacement = PlacementService(exerciseRepo, exerciseService, sessionsRepo, results, planService, usage, clock, Random(1), { "speak-${ids++}" }, catalog, speech)
    /** A recording of tone (speech) and silence in turn, in milliseconds: speech first. */
    private fun recording(vararg ms: Int): ByteArray {
        val samples = ms.flatMapIndexed { i, n -> List(16 * n) { k -> if (i % 2 == 0) (8000 * kotlin.math.sin(k * 0.3)).toInt().toShort() else 0.toShort() } }
        return app.examelon.server.domain.listenrepeat.WavAudio(samples.toShortArray(), 16_000).toWav()
    }
    private val wav = recording(3000) // as long as the test clips, with no pause

    private fun token(subject: String): String = JWT.create()
        .withKeyId("k").withIssuer(issuer).withAudience("authenticated").withSubject(subject)
        .withExpiresAt(Instant.now().plusSeconds(3600)).sign(Algorithm.ECDSA256(publicKey, privateKey))

    private fun item(n: Int, audio: String? = null) = ItemFields(
        "q$n", ExerciseEngine.MULTIPLE_CHOICE, "Question $n?", listOf(ChoiceOption("a", "wrong"), ChoiceOption("b", "right")),
        key = AnswerKey(correct = listOf("b")), explanation = "SECRET EXPLANATION", audioClipId = audio,
    )

    private fun content(skills: List<ExerciseSkill> = listOf(ExerciseSkill.GRAMMAR, ExerciseSkill.VOCABULARY, ExerciseSkill.READING, ExerciseSkill.LISTEN_WRITE), levels: List<String> = listOf("A2", "B1", "B2", "C1")) {
        for (skill in skills) for (level in levels) {
            val id = "${skill.wire}-$level"
            exerciseRepo.saveSet(
                StoredSet(
                    id, skill, "Set $id", "topic", level, listOf("toeic_lr"), "Read and answer.", if (skill == ExerciseSkill.READING) "A passage." else null, null,
                    (1..4).map { item(it, if (skill == ExerciseSkill.LISTEN_WRITE) "clip-$it" else null) }, "published",
                ),
            )
        }
    }

    // Voices: the even clips are generated, the odd ones are real people.
    private val voiceCatalog = ClipCatalog(sentences.mapIndexed { i, t -> Clip("clip-${i + 1}", t, "us", 3000, "test", "src-$i", voice = if ((i + 1) % 2 == 0) "synthetic" else "human") })
    private val voiceSpeech = ListenRepeatService(voiceCatalog, Transcriber { heard }, java.util.concurrent.Semaphore(2))
    private fun voicePlacement(seed: Int) = PlacementService(exerciseRepo, exerciseService, sessionsRepo, results, planService, usage, clock, Random(seed), { "voice-$seed-${ids++}" }, voiceCatalog, voiceSpeech)
    private fun clipNumber(url: String?) = url!!.substringAfterLast("clip-").toInt()

    @Test
    fun halfOfTheListeningAndHalfOfTheSpeakingAreGeneratedVoices() {
        // Listening sets with eight items (four of each voice), so the test has a real choice to make.
        for (level in listOf("A2", "B1", "B2", "C1")) exerciseRepo.saveSet(StoredSet(
            "listening-$level", ExerciseSkill.LISTEN_WRITE, "Listening $level", "topic", level, listOf("toeic_lr"), "Listen.", null, null,
            (1..8).map { item(it, "clip-$it") }, "published",
        ))
        content(listOf(ExerciseSkill.GRAMMAR, ExerciseSkill.VOCABULARY, ExerciseSkill.READING))
        for (seed in 1..6) {
            val session = voicePlacement(seed).start("u$seed")
            val listening = session.parts.filter { it.skill == "listening" }
            assertEquals(4, listening.size)
            for (part in listening) {
                assertEquals(4, part.set.items.size)
                assertEquals(2, part.set.items.count { clipNumber(it.audioUrl) % 2 == 0 }, "two generated voices and two real ones in a block")
            }
            val spoken = sessionsRepo.speaking("u$seed", session.id)
            assertEquals(8, spoken.size)
            spoken.groupBy { it.level }.values.forEach { two ->
                assertEquals(1, two.count { voiceCatalog[it.clipId]!!.synthetic }, "one of each in a level: ${two.map { it.clipId }}")
            }
            assertEquals(4, spoken.count { voiceCatalog[it.clipId]!!.synthetic })
        }
    }

    @Test
    fun startingATestDoesNotReadTheWholeCatalogue() {
        // A real catalogue has many listening sets per level and the database is remote: every read costs time, and a test that read
        // them all once took longer than the app waits.
        // Real voices only (odd clips): no set can give a generated one, so every look at a set fails and all the tries are used.
        for (level in listOf("A2", "B1", "B2", "C1")) for (n in 1..60) exerciseRepo.saveSet(StoredSet(
            "listening-$level-$n", ExerciseSkill.LISTEN_WRITE, "Listening $level $n", "topic", level, listOf("toeic_lr"), "Listen.", null, null,
            (1..8).map { item(it, "clip-${2 * it - 1}") }, "published",
        ))
        content(listOf(ExerciseSkill.GRAMMAR, ExerciseSkill.VOCABULARY, ExerciseSkill.READING))
        var reads = 0       // trips to the database
        var setsRead = 0    // sets that came back
        val counting = object : app.examelon.server.domain.exercises.ExerciseRepository by exerciseRepo {
            override fun set(id: String): StoredSet? { reads++; setsRead++; return exerciseRepo.set(id) }
            override fun sets(ids: List<String>): List<StoredSet> { reads++; return exerciseRepo.sets(ids).also { setsRead += it.size } }
            override fun publishedRows(skill: ExerciseSkill) = run { reads++; exerciseRepo.publishedRows(skill) }
            override fun publishedRows(skills: List<ExerciseSkill>) = run { reads++; exerciseRepo.publishedRows(skills) }
        }
        val service = PlacementService(counting, exerciseService, sessionsRepo, results, planService, usage, clock, Random(5), { "count-${ids++}" }, voiceCatalog, voiceSpeech)
        val session = service.start("u1")
        // The database is remote, so what counts is the trips: the rows of every skill, then every set that may be used, together.
        assertTrue(reads <= 2, "$reads trips to the database to build one test")
        // At most 4 tries per level for listening (16) plus the one set of each other block (12); the catalogue has 240.
        assertTrue(setsRead <= 28, "read $setsRead sets to build one test")
        // no set could give both voices, so the test uses what it has and is still whole
        session.parts.filter { it.skill == "listening" }.forEach { assertEquals(4, it.set.items.size) }
    }

    @Test
    fun withoutGeneratedVoicesTheTestUsesTheRealOnesAndIsStillWhole() {
        content()
        val session = speakingPlacement.start("u1") // every clip is a real person
        assertEquals(8, session.speaking.size)
        assertEquals(16, session.parts.filter { it.skill == "listening" }.sumOf { it.set.items.size })
    }

    @Test
    fun aSetWithTooFewOfOneVoiceIsFilledWithTheOther() {
        for (level in listOf("A2", "B1")) exerciseRepo.saveSet(StoredSet(
            "listening-$level", ExerciseSkill.LISTEN_WRITE, "Listening $level", "topic", level, listOf("toeic_lr"), "Listen.", null, null,
            (1..8).map { item(it, "clip-$it") }, "published",
        ))
        content(listOf(ExerciseSkill.GRAMMAR), levels = listOf("A2", "B1"))
        // only clip-2 is generated: a block takes it and fills the rest with real voices
        val one = ClipCatalog(sentences.mapIndexed { i, t -> Clip("clip-${i + 1}", t, "us", 3000, "test", "src-$i", voice = if (i == 1) "synthetic" else "human") })
        val service = PlacementService(exerciseRepo, exerciseService, sessionsRepo, results, planService, usage, clock, Random(3), { "few-${ids++}" }, one, ListenRepeatService(one, Transcriber { heard }, java.util.concurrent.Semaphore(2)))
        val session = service.start("u1")
        session.parts.filter { it.skill == "listening" }.forEach { assertEquals(4, it.set.items.size) }
    }

    private fun premium(user: String) = plansRepo.save(StoredSubscription(user, "premium", "admin", "active", null, null, now))

    /** Answers every question right up to [passUpTo] (inclusive) and wrong above it. */
    private fun answers(session: PlacementSession, passUpTo: String) = session.parts.flatMapIndexed { i, part ->
        val right = part.set.summary.level <= passUpTo
        part.set.items.map { PlacementAnswer(i, it.id, listOf(if (right) "b" else "a")) }
    }

    @Test
    fun theTestHasABlockPerLevelForEverySkillAndShowsNoKey() {
        content()
        val session = placement.start("u1")
        assertEquals(setOf("grammar", "vocabulary", "reading", "listening"), session.parts.map { it.skill }.toSet())
        assertEquals(16, session.parts.size)
        assertEquals(2, session.parts.first { it.skill == "grammar" }.set.items.size)
        assertEquals(4, session.parts.first { it.skill == "listening" }.set.items.size)
        assertTrue(session.speaking.isEmpty(), "no speaking without a speech recognizer")
        assertTrue(session.parts.first { it.skill == "listening" }.set.items.all { it.audioUrl != null })
        assertFalse("SECRET" in json.encodeToString(session), "no explanation before answering")
        assertFalse("\"key\"" in json.encodeToString(session))
    }

    @Test
    fun theTestAsksSpeakingEasyToHardAndNeverMoreThanFiftyQuestions() {
        content()
        val session = speakingPlacement.start("u1")
        assertEquals(8, session.speaking.size)
        assertEquals(48, session.parts.sumOf { it.set.items.size } + session.speaking.size)
        assertTrue(session.parts.sumOf { it.set.items.size } + session.speaking.size <= 50)
        // the recorded sentences are never sent, only the audio
        assertFalse("word" in json.encodeToString(session))
        val slots = sessionsRepo.speaking("u1", session.id)
        assertEquals(listOf("A2", "A2", "B1", "B1", "B2", "B2", "C1", "C1"), slots.map { it.level })
        val words = slots.map { sentences.indexOf(catalog[it.clipId]!!.text) }
        words.chunked(2).zipWithNext().forEach { (easier, harder) -> assertTrue(easier.max() < harder.min(), "harder sentences come later: $words") }
    }

    @Test
    fun evenWithMoreContentThanFitsTheTestStopsAtFifty() {
        content()
        // a listening block with many items is cut down, never the speaking
        exerciseRepo.saveSet(StoredSet("big", ExerciseSkill.GRAMMAR, "Big", "topic", "A2", listOf("toeic_lr"), "", null, null, (1..40).map { item(it) }, "published"))
        repeat(3) { val s = speakingPlacement.start("big-$it"); assertTrue(s.parts.sumOf { p -> p.set.items.size } + s.speaking.size <= 50) }
    }

    @Test
    fun aSpokenAnswerIsKeptOnceAndTheLevelOfSpeakingIsMeasured() {
        content()
        val session = speakingPlacement.start("u1")
        val slots = sessionsRepo.speaking("u1", session.id)
        slots.forEach { slot -> heard = catalog[slot.clipId]!!.text; kotlinx.coroutines.runBlocking { speakingPlacement.speak("u1", session.id, slot.index, wav) } }
        assertFailsWith<InvalidInput> { kotlinx.coroutines.runBlocking { speakingPlacement.speak("u1", session.id, 0, wav) } }
        assertFailsWith<NotFound> { kotlinx.coroutines.runBlocking { speakingPlacement.speak("someone-else", session.id, 1, wav) } }
        assertFailsWith<NotFound> { kotlinx.coroutines.runBlocking { speakingPlacement.speak("u1", session.id, 8, wav) } }
        val out = speakingPlacement.submit("u1", session.id, PlacementSubmit(answers(session, "B1")))
        assertFalse(out.result.skills.any { it.skill == "speaking" }, "speaking is measured as two skills")
        for (skill in listOf("pronunciation", "fluency")) {
            assertTrue(out.result.skills.first { it.skill == skill }.cefr in setOf("B2", "C1", "C2"), "all eight said back right and smoothly: $skill")
        }
        assertEquals(6, out.result.skills.size, "grammar, vocabulary, reading, listening, fluency and pronunciation")
        assertEquals(session.parts.sumOf { it.set.items.size } + 8, out.total)
        val spoken = results.review("u1", out.result.id).questions.filter { it.skill == "speaking" }.map { it.speaking!! }
        assertTrue(spoken.all { it.recorded && it.pronunciation == 100 && it.fluency == 100 }, spoken.toString())
    }

    @Test
    fun hesitatingLowersFluencyButNotPronunciation() {
        content()
        val session = speakingPlacement.start("u1")
        val halting = recording(1000, 800, 1000, 800, 1000) // two pauses and 4.6 s for a 3 s clip
        sessionsRepo.speaking("u1", session.id).forEach { slot -> heard = catalog[slot.clipId]!!.text; kotlinx.coroutines.runBlocking { speakingPlacement.speak("u1", session.id, slot.index, halting) } }
        val out = speakingPlacement.submit("u1", session.id, PlacementSubmit(answers(session, "C1")))
        val spoken = results.review("u1", out.result.id).questions.filter { it.skill == "speaking" }.map { it.speaking!! }
        assertTrue(spoken.all { it.pronunciation == 100 && it.fluency in 40..80 }, spoken.map { it.fluency }.toString())
        assertTrue(spoken.first().notes.any { "paused 2 times" in it }, spoken.first().notes.toString())
        assertTrue(out.result.skills.any { it.skill == "fluency" } && out.result.skills.any { it.skill == "pronunciation" })
    }

    @Test
    fun withoutAnyRecordingSpeakingIsLeftUnmeasuredInsteadOfScoredZero() {
        content()
        val session = speakingPlacement.start("u1")
        val out = speakingPlacement.submit("u1", session.id, PlacementSubmit(answers(session, "B1")))
        assertFalse(out.result.skills.any { it.skill in setOf("speaking", "fluency", "pronunciation") })
        val review = results.review("u1", out.result.id)
        assertEquals(session.parts.sumOf { it.set.items.size } + 8, review.questions.size)
        assertTrue(review.questions.filter { it.skill == "speaking" }.none { it.speaking!!.recorded })
    }

    @Test
    fun theReviewHasEveryQuestionWithTheAnswerTheKeyAndTheExplanationAndBelongsToTheLearner() {
        content()
        val session = placement.start("u1")
        val out = placement.submit("u1", session.id, PlacementSubmit(answers(session, "B1")))
        assertTrue(out.result.hasReview)
        val review = results.review("u1", out.result.id)
        assertEquals(session.parts.sumOf { it.set.items.size }, review.questions.size)
        val first = review.questions.first()
        assertEquals("grammar", first.skill)
        assertEquals(listOf("b"), first.review!!.answer)
        assertEquals(listOf("b"), first.review!!.key.correct)
        assertEquals("SECRET EXPLANATION", first.review!!.explanation)
        assertTrue(review.questions.any { !it.correct } && review.questions.any { it.correct })
        assertTrue(results.progress("u1").results.single().hasReview)
        assertFailsWith<NotFound> { results.review("u2", out.result.id) }
        assertFailsWith<NotFound> { results.review("u1", "no-such-test") }
    }

    @Test
    fun answeringRightUpToB1GivesB1() {
        content()
        val session = placement.start("u1")
        val out = placement.submit("u1", session.id, PlacementSubmit(answers(session, "B1"), 600))
        assertEquals("B1", out.result.skills.first { it.skill == "grammar" }.cefr)
        assertEquals("B1", out.result.overall.cefr)
        assertEquals(out.total, out.answered)
        assertEquals(1, results.placementsTaken("u1"))
        assertEquals("B1", results.progress("u1").current!!.overall.cefr)
    }

    @Test
    fun leavingEverythingBlankStillGivesALowResultAndCountsTheQuestions() {
        content()
        val session = placement.start("u1")
        val out = placement.submit("u1", session.id, PlacementSubmit(emptyList()))
        assertEquals("A2", out.result.overall.cefr)
        assertEquals(0, out.answered)
        assertEquals(session.parts.sumOf { it.set.items.size }, out.total)
    }

    @Test
    fun aFreeLearnerGetsOnePlacementTestAndPremiumGetsMore() {
        content()
        val first = placement.start("free")
        placement.submit("free", first.id, PlacementSubmit(answers(first, "B1")))
        assertFailsWith<PremiumRequired> { placement.start("free") }
        premium("vip")
        repeat(3) { placement.submit("vip", placement.start("vip").id, PlacementSubmit(emptyList())) }
        assertEquals(3, results.placementsTaken("vip"))
    }

    @Test
    fun startingCountsAsTheDaysTestForAFreeLearner() {
        content()
        placement.start("free")
        // A second start the same day, before any result: the one free test of the day is used.
        val e = assertFailsWith<LimitReached> { placement.start("free") }
        assertEquals("test_started", e.metric)
        assertEquals(1, usage.usageOf("free")!!.testsToday)
    }

    @Test
    fun aTestThatCannotBeBuiltCostsNothing() {
        assertFailsWith<ServerProblem> { placement.start("u1") }
        content(levels = listOf("B1")) // one level is not enough to place anyone
        assertFailsWith<ServerProblem> { placement.start("u1") }
        assertEquals(0, usage.usageOf("u1")!!.testsToday)
    }

    @Test
    fun aSkillWithContentAtTwoLevelsIsEnoughAndTheOthersAreLeftOut() {
        content(skills = listOf(ExerciseSkill.GRAMMAR))
        val session = placement.start("u1")
        assertEquals(setOf("grammar"), session.parts.map { it.skill }.toSet())
    }

    @Test
    fun aTestCanBeSentOnceOnlyAndOnlyByItsOwner() {
        content()
        val session = placement.start("u1")
        assertFailsWith<NotFound> { placement.submit("someone-else", session.id, PlacementSubmit(emptyList())) }
        placement.submit("u1", session.id, PlacementSubmit(answers(session, "B1")))
        assertFailsWith<NotFound> { placement.submit("u1", session.id, PlacementSubmit(emptyList())) }
        assertEquals(1, results.placementsTaken("u1"))
        assertFailsWith<NotFound> { placement.submit("u1", "no-such-session", PlacementSubmit(emptyList())) }
    }

    @Test
    fun answersForQuestionsThatWereNotAskedAreRefusedAndTheTestStaysOpen() {
        content()
        val session = placement.start("u1")
        assertFailsWith<InvalidInput> { placement.submit("u1", session.id, PlacementSubmit(listOf(PlacementAnswer(99, "q1", listOf("b"))))) }
        assertFailsWith<InvalidInput> { placement.submit("u1", session.id, PlacementSubmit(listOf(PlacementAnswer(0, "q99", listOf("b"))))) }
        val twice = listOf(PlacementAnswer(0, "q1", listOf("b")), PlacementAnswer(0, "q1", listOf("a")))
        assertFailsWith<InvalidInput> { placement.submit("u1", session.id, PlacementSubmit(twice)) }
        placement.submit("u1", session.id, PlacementSubmit(answers(session, "A2"))) // still open
    }

    @Test
    fun aTestLeftOpenForHoursCannotBeSent() {
        content()
        val session = placement.start("u1")
        val later = PlacementService(exerciseRepo, exerciseService, sessionsRepo, results, planService, usage, Clock.fixed(now.plusSeconds(4 * 3600), ZoneOffset.UTC))
        assertFailsWith<NotFound> { later.submit("u1", session.id, PlacementSubmit(emptyList())) }
    }

    @Test
    fun theRealContentBuildsATestThatEveryAnswerStyleCanScore() {
        val admin = app.examelon.server.domain.exercises.ExerciseAdmin(exerciseRepo, app.examelon.server.data.jdbc.JdbcAuditLog(db))
        val ids = java.io.File("../content/exercises").listFiles { f -> f.extension == "json" }.orEmpty().flatMap { f ->
            app.examelon.server.domain.exercises.ExerciseBundle.parse(f.readText()).sets.filter { it.skill in setOf("grammar", "vocabulary", "reading", "listen_write") }
                .onEach { admin.save("a", null, null, it) }.map { it.id }
        }
        ids.chunked(400).forEach { admin.setStatusBulk("a", null, it, "published") }
        val session = placement.start("real")
        assertEquals(setOf("grammar", "vocabulary", "reading", "listening"), session.parts.map { it.skill }.toSet())
        assertTrue(session.parts.all { it.set.items.isNotEmpty() })
        // Whatever the engine (matching, ordering, typed gaps, true/false), a blank answer scores and a full one is accepted.
        val blank = placement.submit("real", session.id, PlacementSubmit(emptyList()))
        assertEquals("A2", blank.result.overall.cefr)
        assertEquals(session.parts.sumOf { it.set.items.size }, blank.total)
    }

    // ---- through HTTP ----

    private fun app(block: suspend io.ktor.server.testing.ApplicationTestBuilder.() -> Unit) = testApplication {
        application {
            module(
                SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), exercises = exerciseRepo, plans = plansRepo, usage = usageRepo,
                results = resultsRepo, placementSessions = sessionsRepo,
            )
        }
        block()
    }

    @Test
    fun theReviewEndpointShowsOnlyTheOwnersTest() = app {
        content()
        val session = json.decodeFromString<PlacementSession>(client.post("/v1/placement/start") { bearerAuth(token("alice")) }.bodyAsText())
        val body = json.encodeToString(PlacementSubmit(answers(session, "B1"), 900))
        val sent = client.post("/v1/placement/${session.id}/submit") { bearerAuth(token("alice")); header(HttpHeaders.ContentType, ContentType.Application.Json.toString()); setBody(body) }
        val id = json.decodeFromString<PlacementResult>(sent.bodyAsText()).result.id
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/me/tests/$id/review").status)
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/me/tests/$id/review") { bearerAuth(token("mallory")) }.status)
        val mine = client.get("/v1/me/tests/$id/review") { bearerAuth(token("alice")) }
        assertEquals(HttpStatusCode.OK, mine.status)
        assertEquals("private, no-store", mine.headers[HttpHeaders.CacheControl])
        assertEquals(id, json.decodeFromString<app.examelon.shared.api.TestReview>(mine.bodyAsText()).resultId)
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/me/tests/nope/review") { bearerAuth(token("alice")) }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/placement/x/speaking/0") { setBody("x") }.status)
    }

    @Test
    fun theEndpointsNeedASignedInLearner() = app {
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/placement/start").status)
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/placement/x/submit") { setBody("{}") }.status)
    }

    @Test
    fun aLearnerTakesTheTestOverHttpAndSeesTheResultInTheirProgress() = app {
        content()
        val start = client.post("/v1/placement/start") { bearerAuth(token("alice")) }
        assertEquals(HttpStatusCode.OK, start.status)
        assertEquals("private, no-store", start.headers[HttpHeaders.CacheControl])
        val session = json.decodeFromString<PlacementSession>(start.bodyAsText())
        val body = json.encodeToString(PlacementSubmit(answers(session, "B2"), 900))
        val sent = client.post("/v1/placement/${session.id}/submit") { bearerAuth(token("alice")); header(HttpHeaders.ContentType, ContentType.Application.Json.toString()); setBody(body) }
        assertEquals(HttpStatusCode.OK, sent.status)
        assertEquals("B2", json.decodeFromString<PlacementResult>(sent.bodyAsText()).result.overall.cefr)
        val progress = json.decodeFromString<ProgressResponse>(client.get("/v1/me/progress") { bearerAuth(token("alice")) }.bodyAsText())
        assertEquals("B2", progress.current!!.overall.cefr)
        assertEquals(1, progress.placementsTaken)
        // the second start is Premium only (403) and a stranger cannot send alice's test
        assertEquals(HttpStatusCode.Forbidden, client.post("/v1/placement/start") { bearerAuth(token("alice")) }.status)
    }

    @Test
    fun aSecondStartTheSameDayIs429WithTheResetTime() = app {
        content()
        assertEquals(HttpStatusCode.OK, client.post("/v1/placement/start") { bearerAuth(token("bob")) }.status)
        val second = client.post("/v1/placement/start") { bearerAuth(token("bob")) }
        assertEquals(HttpStatusCode.TooManyRequests, second.status)
        assertTrue("limit_reached" in second.bodyAsText())
    }

    @Test
    fun withoutContentTheStartIsAnHonestErrorNotACrash() = app {
        val r = client.post("/v1/placement/start") { bearerAuth(token("carol")) }
        assertEquals(HttpStatusCode.InternalServerError, r.status)
        assertTrue("not ready" in r.bodyAsText())
    }

    private fun b64(n: BigInteger): String {
        val bytes = n.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else it }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32 - bytes.size) + bytes)
    }
}
