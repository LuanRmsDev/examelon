package app.examelon.feature.mocktest

import app.examelon.core.ApiException
import app.examelon.domain.mock.MockBackend
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.api.ExerciseSet
import app.examelon.shared.api.ExerciseSetSummary
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.MockCheck
import app.examelon.shared.api.MockChecked
import app.examelon.shared.api.MockExam
import app.examelon.shared.api.MockExamList
import app.examelon.shared.api.MockResult
import app.examelon.shared.api.MockSectionInfo
import app.examelon.shared.api.MockSectionStart
import app.examelon.shared.api.MockSession
import app.examelon.shared.api.MockSubmit
import app.examelon.shared.api.MockSubmitted
import app.examelon.shared.api.PlacementPart
import app.examelon.shared.api.SkillLevel
import app.examelon.shared.api.TestResult
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain

private fun item(id: String, audio: String? = null, from: Int? = null, to: Int? = null, engine: ExerciseEngine = ExerciseEngine.MULTIPLE_CHOICE) =
    ExerciseItem(id, engine, "Q $id", listOf(ChoiceOption("a", "x"), ChoiceOption("b", "y")), audioUrl = audio, audioStartMs = from, audioEndMs = to)
private fun part(task: String, items: List<ExerciseItem> = listOf(item("q1"), item("q2"))) =
    PlacementPart("reading", ExerciseSet(ExerciseSetSummary("s-$task", ExerciseSkill.READING, "t", "topic", "B1", itemCount = items.size), items = items), task)
private fun stage(section: Int, n: Int, stages: Int = 1, left: Int = 600, parts: List<PlacementPart> = listOf(part("Daily life"))) =
    MockSectionStart(section, n, stages, "2026-12-14T10:00:00Z", "2026-12-14T10:10:00Z", parts, secondsLeft = left)

private val SECTIONS = listOf(MockSectionInfo("reading", "Reading", 600, 4, listOf("Daily life"), adaptive = true), MockSectionInfo("writing", "Writing", 300, 2, listOf("Email")))
private val EXAM = MockExam("toefl_ibt", "TOEFL iBT", 900, SECTIONS, available = true)
private val RESULT = MockResult(TestResult("r1", "mock", "2026-12-14T10:30:00Z", SkillLevel("overall", "B2", 60), listOf(SkillLevel("reading", "B2", 60))), "toefl_ibt", "TOEFL iBT, 1 to 6", null, emptyList(), 3, 4)

private class FakeBackend : MockBackend {
    var exam = EXAM
    var startStatus: Int? = null
    var submitFails = 0
    var openFails = false
    var finishes = 0
    val opened = mutableListOf<Int>()
    val submitted = mutableListOf<Pair<Int, MockSubmit>>()
    /** The blocks a section hands out; null: the default reading block. */
    var parts: List<PlacementPart>? = null
    var checkFails = false
    val checks = mutableListOf<MockCheck>()
    override suspend fun exams() = MockExamList(listOf(exam))
    override suspend fun start(exam: String): MockSession {
        startStatus?.let { throw ApiException("Today's free test is used.", it) }
        return MockSession("m1", exam, "TOEFL iBT", this.exam.sections, "2026-12-14T12:00:00Z")
    }
    override suspend fun startSection(sessionId: String, section: Int): MockSectionStart { if (openFails) throw ApiException("Not ready"); opened += section; return parts?.let { stage(section, 1, parts = it) } ?: stage(section, 1, stages = if (section == 0) 2 else 1) }
    override suspend fun check(sessionId: String, section: Int, request: MockCheck): MockChecked {
        if (checkFails) throw ApiException("No connection.")
        checks += request
        return MockChecked(request.answer == listOf("a"), listOf("a"))
    }
    override suspend fun submit(sessionId: String, section: Int, request: MockSubmit): MockSubmitted {
        if (submitFails > 0) { submitFails--; throw ApiException("No connection.") }
        submitted += section to request
        // The first section is adaptive: its first stage is followed by a second one.
        return MockSubmitted(if (parts == null && section == 0 && submitted.count { it.first == 0 } == 1) stage(0, 2, stages = 2) else null)
    }
    override suspend fun speak(sessionId: String, index: Int, wav: ByteArray) = Unit
    override suspend fun finish(sessionId: String): MockResult { finishes++; return RESULT }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MockViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private var clock = 1_000_000L

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun model(backend: FakeBackend) = MockViewModel("toefl_ibt", backend, now = { clock })
    private fun MockViewModel.send(vararg intents: MockIntent) { intents.forEach { onIntent(it); dispatcher.scheduler.runCurrent() } }

    @Test
    fun loadsTheExamAndOffersItsIntro() {
        val vm = model(FakeBackend()); dispatcher.scheduler.runCurrent()
        assertEquals(MockStep.INTRO, vm.state.value.step)
        assertEquals("TOEFL iBT", vm.state.value.exam?.title)
    }

    @Test
    fun anExamThatIsNotAvailableCannotBeStarted() {
        val backend = FakeBackend().apply { exam = EXAM.copy(available = false, note = "Not available yet") }
        val vm = model(backend); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start)
        assertEquals(MockStep.INTRO, vm.state.value.step)
    }

    @Test
    fun theFreePlansDayLimitIsNotAFailure() {
        val vm = model(FakeBackend().apply { startStatus = 429 }); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start)
        assertEquals(MockStep.LIMIT_REACHED, vm.state.value.step)
    }

    @Test
    fun aSectionStartsItsClockFromTheSecondsTheServerSays() {
        val vm = model(FakeBackend()); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start)
        assertEquals(MockStep.SECTION_INTRO, vm.state.value.step)
        vm.send(MockIntent.BeginSection)
        assertEquals(MockStep.PLAYING, vm.state.value.step)
        assertEquals(clock + 600_000, vm.state.value.deadlineMs)
    }

    @Test
    fun anAdaptiveSectionGoesOnToItsSecondStageThenToTheNextSectionAndTheResult() {
        val backend = FakeBackend()
        val vm = model(backend); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start, MockIntent.BeginSection)
        val q = vm.state.value.questions.first() as ItemQuestion
        vm.send(MockIntent.Choose(q.part, q.item, "b"))
        vm.send(MockIntent.FinishStage)
        // Answers go to the server under the block and the item, and the second stage is on screen at once.
        assertEquals(listOf("b"), backend.submitted.single().second.answers.single().answer)
        assertEquals(MockStep.PLAYING, vm.state.value.step)
        assertEquals(2, vm.state.value.stage?.stage)
        // The second stage reuses the block number and the item id (q1): it must not open with the first stage's answer.
        assertTrue(vm.state.value.answers.isEmpty(), "a new stage starts with no answers: ${vm.state.value.answers}")
        vm.send(MockIntent.FinishStage)
        assertEquals(MockStep.SECTION_INTRO, vm.state.value.step)
        assertEquals(1, vm.state.value.section)
        vm.send(MockIntent.BeginSection, MockIntent.FinishStage)
        assertEquals(MockStep.RESULT, vm.state.value.step)
        assertNotNull(vm.state.value.result)
        assertEquals(1, backend.finishes)
    }

    @Test
    fun timeUpSendsWhatWasAnsweredAndAnAnswerFailureKeepsIt() {
        val backend = FakeBackend().apply { submitFails = 1 }
        val vm = model(backend); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start, MockIntent.BeginSection)
        val q = vm.state.value.questions.first() as ItemQuestion
        vm.send(MockIntent.Choose(q.part, q.item, "a"), MockIntent.TimeUp)
        assertEquals(MockStep.SUBMIT_FAILED, vm.state.value.step)
        vm.send(MockIntent.Retry)
        assertEquals(listOf("a"), backend.submitted.single().second.answers.single().answer)
    }

    @Test
    fun aSectionCanBeLeftBehindWhenItsAnswersCannotBeSent() {
        val backend = FakeBackend().apply { submitFails = 5 }
        val vm = model(backend); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start, MockIntent.BeginSection, MockIntent.FinishStage)
        assertEquals(MockStep.SUBMIT_FAILED, vm.state.value.step)
        vm.send(MockIntent.SkipSection)
        assertEquals(MockStep.SECTION_INTRO, vm.state.value.step)
        assertEquals(1, vm.state.value.section)
    }

    @Test
    fun aSectionThatCannotOpenCanBeSkipped() {
        val backend = FakeBackend().apply { openFails = true }
        val vm = model(backend); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start, MockIntent.BeginSection)
        assertEquals(MockStep.OPEN_FAILED, vm.state.value.step)
        vm.send(MockIntent.SkipSection)
        assertEquals(MockStep.SECTION_INTRO, vm.state.value.step)
        assertEquals(1, vm.state.value.section)
    }

    @Test
    fun thereIsNoWayBack() {
        val vm = model(FakeBackend()); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start, MockIntent.BeginSection, MockIntent.Next)
        assertEquals(1, vm.state.value.position)
        vm.send(MockIntent.Next)
        assertEquals(1, vm.state.value.position, "the last question stays")
    }

    @Test
    fun aRecordingPlaysAsManyTimesAsTheSectionAllowsAndNoMore() {
        val backend = FakeBackend().apply {
            exam = EXAM.copy(sections = listOf(MockSectionInfo("listening", "Listening", 600, 2, listOf("Extracts"), audioPlays = 2)))
            parts = listOf(part("Extracts", listOf(item("q1", "a.m4a"), item("q2", "b.m4a"))))
        }
        val vm = model(backend); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start, MockIntent.BeginSection)
        val first = vm.state.value.current!!
        assertEquals(2, vm.state.value.playsLeft(first))
        vm.send(MockIntent.Played("a.m4a"))
        assertEquals(1, vm.state.value.playsLeft(first))
        vm.send(MockIntent.Played("a.m4a"), MockIntent.Played("a.m4a"))
        assertEquals(0, vm.state.value.playsLeft(first))
        assertEquals(2, vm.state.value.plays["a.m4a"], "a third press is not counted")
        vm.send(MockIntent.Played("b.m4a"))
        assertEquals(null, vm.state.value.plays["b.m4a"], "only the question on screen can be played")
        vm.send(MockIntent.Choose(0, (first as ItemQuestion).item, "a"), MockIntent.Next)
        assertEquals(2, vm.state.value.playsLeft(vm.state.value.current!!), "another recording has its own plays")
    }

    @Test
    fun aSectionWithoutARuleAllowsOnePlay() {
        val vm = model(FakeBackend().apply { parts = listOf(part("x", listOf(item("q1", "a.m4a")))) }); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start, MockIntent.BeginSection, MockIntent.Played("a.m4a"))
        assertEquals(0, vm.state.value.playsLeft(vm.state.value.current!!))
    }

    @Test
    fun aBlocksOwnRuleWinsAndUnlimitedNeverRunsOut() {
        val backend = FakeBackend().apply { parts = listOf(part("Scenario", listOf(item("q1", "s.m4a", engine = ExerciseEngine.FILL_BLANKS))).copy(audioPlays = 99)) }
        val vm = model(backend); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start, MockIntent.BeginSection)
        repeat(5) { vm.send(MockIntent.Played("s.m4a")) }
        assertTrue(vm.state.value.playsLeft(vm.state.value.current!!) >= 99)
    }

    @Test
    fun linesOfOneRecordingAreCountedApart() {
        val backend = FakeBackend().apply { parts = listOf(part("Turns", listOf(item("q1", "c.m4a", 0, 2000), item("q2", "c.m4a", 2000, 4000)))) }
        val vm = model(backend); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start, MockIntent.BeginSection)
        val first = vm.state.value.current!!
        assertEquals("c.m4a#0-2000", playKey(first))
        vm.send(MockIntent.Played("c.m4a#0-2000"))
        vm.send(MockIntent.Choose(0, (first as ItemQuestion).item, "a"), MockIntent.Next)
        assertEquals(1, vm.state.value.playsLeft(vm.state.value.current!!), "the next line has not been heard")
    }

    @Test
    fun aQuestionWithItsOwnTimeMovesOnWhenItRunsOutAndTheLastOneEndsTheStage() {
        val backend = FakeBackend().apply { parts = listOf(part("Read and Select").copy(itemSeconds = 5)) }
        val vm = model(backend); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start, MockIntent.BeginSection)
        assertEquals(clock + 5_000, vm.state.value.itemDeadlineMs)
        vm.send(MockIntent.QuestionTimeUp(5))
        assertEquals(0, vm.state.value.position, "a tick for another question is ignored")
        clock += 5_000
        vm.send(MockIntent.QuestionTimeUp(0))
        assertEquals(1, vm.state.value.position)
        assertEquals(clock + 5_000, vm.state.value.itemDeadlineMs, "the next question gets its own time")
        clock += 5_000
        vm.send(MockIntent.QuestionTimeUp(1))
        assertEquals(1, backend.submitted.size, "the last question's time sends the stage")
        assertTrue(backend.submitted.single().second.answers.isEmpty(), "an unanswered question is sent as unanswered")
    }

    @Test
    fun aBlocksTimeSkipsToTheNextBlock() {
        val backend = FakeBackend().apply { parts = listOf(part("Passage").copy(partSeconds = 420), part("Next passage")) }
        val vm = model(backend); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start, MockIntent.BeginSection)
        val ends = vm.state.value.partDeadlineMs
        assertEquals(clock + 420_000, ends)
        val q = vm.state.value.current as ItemQuestion
        vm.send(MockIntent.Choose(q.part, q.item, "a"), MockIntent.Next)
        assertEquals(ends, vm.state.value.partDeadlineMs, "the block's clock keeps running across its questions")
        clock += 420_000
        vm.send(MockIntent.QuestionTimeUp(1))
        assertEquals(2, vm.state.value.position, "the first question of the next block")
        assertEquals(0, vm.state.value.partDeadlineMs, "the next block has no time of its own")
    }

    @Test
    fun aChoiceMarkedAsItGoesIsSentOnceFixedAndShowsTheRightOne() {
        val backend = FakeBackend().apply { parts = listOf(part("Listen and Respond").copy(feedback = true)) }
        val vm = model(backend); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start, MockIntent.BeginSection)
        val q = vm.state.value.current as ItemQuestion
        assertTrue(vm.state.value.marksAsItGoes(q))
        assertEquals(false, vm.state.value.isAnswered(q))
        vm.send(MockIntent.Choose(q.part, q.item, "b"))
        assertEquals(MockCheck(0, "q1", listOf("b")), backend.checks.single())
        assertEquals(MockChecked(false, listOf("a")), vm.state.value.checked[q.key])
        assertTrue(vm.state.value.isAnswered(q))
        vm.send(MockIntent.Choose(q.part, q.item, "a"))
        assertEquals(1, backend.checks.size, "a marked choice cannot change")
        assertEquals(listOf("b"), vm.state.value.answers[q.key])
    }

    @Test
    fun aChoiceThatCouldNotBeMarkedCanBeMadeAgain() {
        val backend = FakeBackend().apply { parts = listOf(part("Listen and Respond").copy(feedback = true)); checkFails = true }
        val vm = model(backend); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start, MockIntent.BeginSection)
        val q = vm.state.value.current as ItemQuestion
        vm.send(MockIntent.Choose(q.part, q.item, "a"))
        assertEquals("No connection.", vm.state.value.checkMessage)
        assertEquals(null, vm.state.value.answers[q.key])
        backend.checkFails = false
        vm.send(MockIntent.Choose(q.part, q.item, "a"))
        assertEquals(true, vm.state.value.checked[q.key]?.correct)
    }
}
