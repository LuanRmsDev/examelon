package app.examelon.feature.mocktest

import app.examelon.core.ApiException
import app.examelon.domain.mock.MockBackend
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.api.ExerciseSet
import app.examelon.shared.api.ExerciseSetSummary
import app.examelon.shared.api.ExerciseSkill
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

private fun item(id: String) = ExerciseItem(id, ExerciseEngine.MULTIPLE_CHOICE, "Q $id", listOf(ChoiceOption("a", "x"), ChoiceOption("b", "y")))
private fun part(task: String) = PlacementPart("reading", ExerciseSet(ExerciseSetSummary("s-$task", ExerciseSkill.READING, "t", "topic", "B1", itemCount = 2), items = listOf(item("q1"), item("q2"))), task)
private fun stage(section: Int, n: Int, stages: Int = 1, left: Int = 600) = MockSectionStart(section, n, stages, "2026-12-14T10:00:00Z", "2026-12-14T10:10:00Z", listOf(part("Daily life")), secondsLeft = left)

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
    override suspend fun exams() = MockExamList(listOf(exam))
    override suspend fun start(exam: String): MockSession {
        startStatus?.let { throw ApiException("Today's free test is used.", it) }
        return MockSession("m1", exam, "TOEFL iBT", this.exam.sections, "2026-12-14T12:00:00Z")
    }
    override suspend fun startSection(sessionId: String, section: Int): MockSectionStart { if (openFails) throw ApiException("Not ready"); opened += section; return stage(section, 1, stages = if (section == 0) 2 else 1) }
    override suspend fun submit(sessionId: String, section: Int, request: MockSubmit): MockSubmitted {
        if (submitFails > 0) { submitFails--; throw ApiException("No connection.") }
        submitted += section to request
        // The first section is adaptive: its first stage is followed by a second one.
        return MockSubmitted(if (section == 0 && submitted.count { it.first == 0 } == 1) stage(0, 2, stages = 2) else null)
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
        assertTrue(vm.state.value.answers.isEmpty().not(), "answers are kept until the section ends")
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
        val backend = FakeBackend().apply { exam = EXAM.copy(sections = listOf(MockSectionInfo("listening", "Listening", 600, 2, listOf("Extracts"), audioPlays = 2))) }
        val vm = model(backend); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start, MockIntent.BeginSection)
        assertEquals(2, vm.state.value.playsLeft("a.m4a"))
        vm.send(MockIntent.Played("a.m4a"))
        assertEquals(1, vm.state.value.playsLeft("a.m4a"))
        vm.send(MockIntent.Played("a.m4a"), MockIntent.Played("a.m4a"))
        assertEquals(0, vm.state.value.playsLeft("a.m4a"))
        assertEquals(2, vm.state.value.plays["a.m4a"], "a third press is not counted")
        assertEquals(2, vm.state.value.playsLeft("b.m4a"), "another recording has its own plays")
    }

    @Test
    fun aSectionWithoutARuleAllowsOnePlay() {
        val vm = model(FakeBackend()); dispatcher.scheduler.runCurrent()
        vm.send(MockIntent.Start, MockIntent.BeginSection, MockIntent.Played("a.m4a"))
        assertEquals(0, vm.state.value.playsLeft("a.m4a"))
    }
}
