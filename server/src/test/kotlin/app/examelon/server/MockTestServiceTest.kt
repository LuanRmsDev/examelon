package app.examelon.server

import app.examelon.server.core.InvalidInput
import app.examelon.server.core.NotFound
import app.examelon.server.core.Unavailable
import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcExerciseRepository
import app.examelon.server.data.jdbc.JdbcMockRepository
import app.examelon.server.data.jdbc.JdbcPlanRepository
import app.examelon.server.data.jdbc.JdbcResultsRepository
import app.examelon.server.data.jdbc.JdbcUsageRepository
import app.examelon.server.domain.exercises.ExerciseService
import app.examelon.server.domain.exercises.ItemFields
import app.examelon.server.domain.exercises.StoredSet
import app.examelon.server.domain.listenrepeat.Clip
import app.examelon.server.domain.listenrepeat.ClipCatalog
import app.examelon.server.domain.listenrepeat.ListenRepeatService
import app.examelon.server.domain.listenrepeat.Transcriber
import app.examelon.server.domain.listenrepeat.WavAudio
import app.examelon.server.domain.mock.MockTestService
import app.examelon.server.domain.mock.toefl.ToeflMock
import app.examelon.server.domain.plan.PlanService
import app.examelon.server.domain.results.ResultsService
import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.MockSubmit
import app.examelon.shared.api.PlacementAnswer
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MockTestServiceTest {
    private class MovingClock(var at: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("UTC")
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = at
    }

    private val clock = MovingClock(Instant.parse("2026-12-14T10:00:00Z"))
    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null).also { Database.migrate(it) }
    private val exerciseRepo = JdbcExerciseRepository(db)
    private val plans = PlanService(JdbcPlanRepository(db), clock)
    private val results = ResultsService(JdbcResultsRepository(db), { clock.instant() })
    private var ids = 0
    private fun service(partial: Boolean = true) = MockTestService(
        exerciseRepo, ExerciseService(exerciseRepo, audioUrlOf = { "/audio/$it" }), listOf(ToeflMock), JdbcMockRepository(db), results, plans, null, clock, Random(3), { "mock-${ids++}" }, allowPartial = partial, listening = listeningRepo, cdnBaseUrl = "https://cdn.test",
    )

    private fun item(n: Int) = ItemFields("q$n", ExerciseEngine.MULTIPLE_CHOICE, "Question $n?", listOf(ChoiceOption("a", "wrong"), ChoiceOption("b", "right")), key = AnswerKey(correct = listOf("b")), explanation = "SECRET")

    private fun content() {
        recordings()
        val topics = mapOf(
            ExerciseSkill.READING to listOf("complete_words", "notices_and_ads", "academic_texts"),
            ExerciseSkill.WRITING to listOf("academic_discussion"),
        )
        for ((skill, list) in topics) for (topic in list) for (level in listOf("A2", "B1", "B2", "C1")) for (n in 1..6) exerciseRepo.saveSet(
            StoredSet("$topic-$level-$n", skill, "T", topic, level, listOf("toefl_ibt"), "Read.", if (skill == ExerciseSkill.READING) "A passage." else null, null, (1..8).map(::item), "published"),
        )
    }

    private val listeningRepo = app.examelon.server.data.jdbc.JdbcListeningRepository(db)

    private fun recordings() {
        for (task in listOf("toefl_choose_response", "toefl_conversation", "toefl_announcement", "toefl_talk")) for (level in listOf("A2", "B1", "B2", "C1")) for (n in 1..6) {
            val id = "$task-$level-$n"
            listeningRepo.savePassage(app.examelon.server.domain.listening.StoredPassage(id, task, "R $id", "US", level, emptyList(),
                listOf(app.examelon.shared.api.TranscriptSegment(0, 1000, "SECRET TRANSCRIPT")), "audio/$id.m4a", 1000, "published"))
            for (q in 1..3) listeningRepo.saveQuestion(app.examelon.server.domain.listening.StoredQuestion("$id-$q", id, q, app.examelon.shared.api.ListeningEngine.MULTIPLE_CHOICE,
                "Question $q?", listOf(ChoiceOption("a", "wrong"), ChoiceOption("b", "right")), emptyList(), 1, AnswerKey(correct = listOf("b")), "SECRET", null, 1))
        }
    }

    private fun answerAll(parts: List<app.examelon.shared.api.PlacementPart>, right: Boolean) = MockSubmit(
        parts.flatMapIndexed { i, p -> p.set.items.map { PlacementAnswer(i, it.id, listOf(if (right) "b" else "a")) } },
    )

    @Test
    fun anExamWithoutContentForEveryTaskIsNotOffered() {
        kotlinx.coroutines.runBlocking {
            content()
            val exam = service(partial = false).exams().exams.single()
            assertTrue(!exam.available)
            assertNotNull(exam.note)
            assertFailsWith<Unavailable> { service(partial = false).start("u1", "toefl_ibt") }
        }
    }

    @Test
    fun sectionsGoInOrderAndEachHasItsOwnClock() { kotlinx.coroutines.runBlocking {
        content()
        val s = service()
        val session = s.start("u1", "toefl_ibt")
        assertFailsWith<InvalidInput> { s.startSection("u1", session.id, 1) }
        val reading = s.startSection("u1", session.id, 0)
        assertEquals(30 * 60L, Duration.between(Instant.parse(reading.startedAt), Instant.parse(reading.endsAt)).seconds)
        assertEquals(1, reading.stage)
        assertEquals(2, reading.stages)
        assertTrue(reading.parts.all { it.task.isNotBlank() })
        // Asking again hands out the same stage: an app that lost its place can carry on.
        assertEquals(reading.parts.map { it.set.summary.id }, s.startSection("u1", session.id, 0).parts.map { it.set.summary.id })
        // Listening: the recording's audio comes with every question, once, and the transcript does not come at all.
        s.submit("u1", session.id, 0, MockSubmit(emptyList())).next!!.let { s.submit("u1", session.id, 0, MockSubmit(emptyList())) }
        val listeningStart = s.startSection("u1", session.id, 1)
        assertTrue(listeningStart.parts.flatMap { it.set.items }.all { it.audioUrl?.startsWith("https://cdn.test/audio/") == true })
        assertTrue(listeningStart.parts.all { it.set.passage == null })
        assertEquals(1, session.sections[1].audioPlays)
    } }

    @Test
    fun anotherLearnerCannotTouchTheTest() { kotlinx.coroutines.runBlocking {
        content()
        val s = service()
        val session = s.start("u1", "toefl_ibt")
        assertFailsWith<NotFound> { s.startSection("u2", session.id, 0) }
        assertFailsWith<NotFound> { s.finish("u2", session.id) }
    } }

    @Test
    fun aGoodFirstStageGivesAHarderSecondStage() { kotlinx.coroutines.runBlocking {
        content()
        val s = service()
        val good = s.start("u1", "toefl_ibt")
        val first = s.startSection("u1", good.id, 0)
        val second = s.submit("u1", good.id, 0, answerAll(first.parts, true)).next
        assertNotNull(second)
        assertEquals(2, second.stage)
        val levelsGood = second.parts.map { it.set.summary.level }.toSet()
        assertTrue(levelsGood.all { it in listOf("B2", "C1") }, "$levelsGood")

        val poor = s.start("u1", "toefl_ibt")
        val p1 = s.startSection("u1", poor.id, 0)
        val p2 = s.submit("u1", poor.id, 0, answerAll(p1.parts, false)).next
        assertTrue(p2!!.parts.map { it.set.summary.level }.all { it in listOf("A2", "B1") })
        // The second stage ends the section.
        assertNull(s.submit("u1", poor.id, 0, answerAll(p2.parts, false)).next)
    } }

    @Test
    fun answersAfterTheTimeAreNotCounted() { kotlinx.coroutines.runBlocking {
        content()
        val s = service()
        val session = s.start("u1", "toefl_ibt")
        val reading = s.startSection("u1", session.id, 0)
        clock.at = clock.at.plusSeconds(30 * 60 + 120)
        assertNull(s.submit("u1", session.id, 0, answerAll(reading.parts, true)).next)
        assertFailsWith<InvalidInput> { s.startSection("u1", session.id, 0) }
        // The next section can now start, and the late answers left no evidence for Reading.
        assertNotNull(s.startSection("u1", session.id, 1))
        assertFailsWith<InvalidInput> { s.finish("u1", session.id) }
    } }

    @Test
    fun answersMustBeForTheQuestionsAskedAndOnlyOnce() { kotlinx.coroutines.runBlocking {
        content()
        val s = service()
        val session = s.start("u1", "toefl_ibt")
        val reading = s.startSection("u1", session.id, 0)
        assertFailsWith<InvalidInput> { s.submit("u1", session.id, 0, MockSubmit(listOf(PlacementAnswer(0, "nope", listOf("b"))))) }
        val first = reading.parts[0].set.items[0].id
        assertFailsWith<InvalidInput> { s.submit("u1", session.id, 0, MockSubmit(listOf(PlacementAnswer(0, first, listOf("b")), PlacementAnswer(0, first, listOf("a"))))) }
    } }

    @Test
    fun theSpeakingSectionHasSevenSentencesToRepeatAndEachRecordingCountsOnce() { kotlinx.coroutines.runBlocking {
        content()
        var heard = ""
        val sentences = (1..12).map { n -> (1..n).joinToString(" ") { "word$n$it" } }
        val catalog = ClipCatalog(sentences.mapIndexed { i, t -> Clip("clip-${i + 1}", t, "us", 3000, "test", "src-$i", voice = "synthetic") })
        val speech = ListenRepeatService(catalog, Transcriber { heard }, java.util.concurrent.Semaphore(2))
        val s = MockTestService(
            exerciseRepo, ExerciseService(exerciseRepo, audioUrlOf = { "/audio/$it" }), listOf(ToeflMock), JdbcMockRepository(db), results, plans, null, clock, Random(3), { "speak-${ids++}" },
            clips = catalog, speech = speech, allowPartial = true, listening = listeningRepo, cdnBaseUrl = "https://cdn.test",
        )
        val session = s.start("u1", "toefl_ibt")
        // The first three sections run out of time; speaking follows them.
        for (i in 0..2) { s.startSection("u1", session.id, i); clock.at = clock.at.plusSeconds(session.sections[i].seconds + 60L) }
        val speaking = s.startSection("u1", session.id, 3)
        assertEquals(7, speaking.speaking.size)
        assertTrue(speaking.speaking.all { it.kind == "repeat" && it.audioUrl != null })
        val samples = List(16 * 3000) { k -> (8000 * kotlin.math.sin(k * 0.3)).toInt().toShort() }
        val wav = WavAudio(samples.toShortArray(), 16_000).toWav()
        heard = catalog[s.speakingClip("u1", session.id, 0)]!!.text
        s.speak("u1", session.id, 0, wav)
        assertFailsWith<InvalidInput> { s.speak("u1", session.id, 0, wav) }
        assertFailsWith<NotFound> { s.speak("u2", session.id, 1, wav) }
        s.submit("u1", session.id, 3, MockSubmit(emptyList()))
        val result = s.finish("u1", session.id)
        assertTrue(result.result.skills.any { it.skill == "pronunciation" } && result.result.skills.any { it.skill == "fluency" })
        assertNull(result.overall, "no Reading, Listening or Writing was taken, so there is no overall score")
        assertEquals("mock", result.result.kind)
        assertEquals("toefl_ibt", result.result.exam, "Home shows a level per exam, so the result says which exam it was")
    } }

    @Test
    fun aSecondStageIsFilledFromOtherLevelsWhenItsOwnRunOut() { kotlinx.coroutines.runBlocking {
        // Reading content at A2 only: a good first stage asks for B2 and C1, which do not exist.
        for (topic in listOf("complete_words", "notices_and_ads", "academic_texts")) for (n in 1..8) exerciseRepo.saveSet(
            StoredSet("$topic-A2-$n", ExerciseSkill.READING, "T", topic, "A2", listOf("toefl_ibt"), "Read.", "A passage.", null, (1..8).map(::item), "published"),
        )
        val s = service()
        val session = s.start("u1", "toefl_ibt")
        val first = s.startSection("u1", session.id, 0)
        val second = s.submit("u1", session.id, 0, answerAll(first.parts, true)).next
        assertNotNull(second)
        assertTrue(second.parts.sumOf { it.set.items.size } > 0)
    } }
}
