package app.examelon.feature.listening

import app.examelon.core.ApiException
import app.examelon.domain.listening.ListeningBackend
import app.examelon.domain.listening.TestMode
import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.ListeningEngine
import app.examelon.shared.api.ListeningPart
import app.examelon.shared.api.ListeningQuestion
import app.examelon.shared.api.ListeningResult
import app.examelon.shared.api.ListeningTest
import app.examelon.shared.api.ListeningTestList
import app.examelon.shared.api.ListeningTestSummary
import app.examelon.shared.api.QuestionReview
import app.examelon.shared.api.SubmitRequest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class ListeningViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val q1 = ListeningQuestion("q1", ListeningEngine.MULTIPLE_CHOICE, "?", listOf(ChoiceOption("a", "A"), ChoiceOption("b", "B")))
    private val summary = ListeningTestSummary("t1", "ielts_academic", "Test one", "mini", 1, 3)
    private val test = ListeningTest(
        summary,
        listOf(ListeningPart("p1", "Part 1", accent = "UK", durationMs = 1000, audioUrl = "https://cdn/p1.mp3", replayLimit = 1, questions = listOf(q1))),
    )

    private class FakeBackend(val test: ListeningTest, val summary: ListeningTestSummary, val list: List<ListeningTestSummary> = listOf(summary)) : ListeningBackend {
        var listFails = false
        var submitFails = false
        var testFails = false
        val submitted = mutableListOf<SubmitRequest>()
        var listCalls = 0

        override suspend fun tests(exams: List<String>): ListeningTestList {
            listCalls++
            if (listFails) throw ApiException("offline")
            return ListeningTestList(list)
        }
        override suspend fun test(id: String): ListeningTest {
            if (testFails) throw ApiException("offline")
            return test
        }
        override suspend fun check(questionId: String, answer: List<String>) =
            QuestionReview(questionId, "p1", 1.0, 1.0, true, answer, AnswerKey(correct = listOf("a")), "because", null)
        override suspend fun submit(testId: String, request: SubmitRequest): ListeningResult {
            if (submitFails) throw ApiException("offline")
            submitted += request
            return ListeningResult("attempt", testId, 1.0, 1.0, 100, emptyList(), emptyList())
        }
    }

    private fun TestScope.vm(backend: FakeBackend = FakeBackend(test, summary)) = ListeningViewModel(backend).also {
        it.onIntent(ListeningIntent.Open); advanceUntilIdle()
    }

    @Test
    fun openingLoadsTheListOnceEvenWhenTheScreenIsRecreated() = runTest(dispatcher) {
        val backend = FakeBackend(test, summary)
        val vm = vm(backend)
        assertEquals(Stage.LIST, vm.state.value.stage)
        assertEquals(listOf(summary), vm.state.value.tests)
        vm.onIntent(ListeningIntent.Open) // a rotation opens the screen again
        advanceUntilIdle()
        assertEquals(1, backend.listCalls)
    }

    @Test
    fun choosingATaskTypeListsItsTestsAndLeavingATestKeepsIt() = runTest(dispatcher) {
        val dictation = ListeningTestSummary("t2", "pte_academic", "Dictation", "mini", 5, null, taskType = "dictation")
        val vm = vm(FakeBackend(test, summary, listOf(summary.copy(taskType = "listen_comprehension"), dictation)))
        assertEquals(null, vm.state.value.taskType)
        vm.onIntent(ListeningIntent.ChooseType("dictation"))
        assertEquals(listOf(dictation), vm.state.value.testsOfType)
        vm.onIntent(ListeningIntent.Start(dictation)); runCurrent()
        vm.onIntent(ListeningIntent.ChooseType(null)) // ignored while a test is open
        vm.onIntent(ListeningIntent.LeaveTest)
        assertEquals("dictation", vm.state.value.taskType, "back from a test returns to that type's list")
        vm.onIntent(ListeningIntent.ChooseType(null))
        assertEquals(null, vm.state.value.taskType)
    }

    @Test
    fun aTestFromAnOlderServerWithNoTaskTypeIsListedUnderOther() {
        assertEquals(OTHER_TASK_TYPE, summary.typeCode)
        assertEquals(listOf(summary), ListeningState(tests = listOf(summary), taskType = OTHER_TASK_TYPE).testsOfType)
    }

    @Test
    fun aFailedLoadCanBeRetried() = runTest(dispatcher) {
        val backend = FakeBackend(test, summary).also { it.listFails = true }
        val vm = vm(backend)
        assertEquals(Stage.LIST_FAILED, vm.state.value.stage)
        assertEquals("offline", vm.state.value.message)
        backend.listFails = false
        vm.onIntent(ListeningIntent.Reload); advanceUntilIdle()
        assertEquals(Stage.LIST, vm.state.value.stage)
        assertNull(vm.state.value.message)
    }

    @Test
    fun anExamInProgressSurvivesTheScreenBeingRecreated() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(ListeningIntent.ChangeMode(TestMode.EXAM))
        vm.onIntent(ListeningIntent.Start(summary)); runCurrent() // not advanceUntilIdle: that would run the exam clock out
        vm.onIntent(ListeningIntent.Choose(q1, "b"))
        advanceTimeBy(1_000)
        // Rotation: the screen is gone and a new one opens on the same ViewModel.
        vm.onIntent(ListeningIntent.Open); runCurrent()
        val session = assertNotNull(vm.state.value.session)
        assertEquals(Stage.RUNNING, vm.state.value.stage)
        assertEquals(listOf("b"), session.answer(q1))
        assertEquals(2, session.remainingSec, "the clock kept running")
        vm.onIntent(ListeningIntent.Close)
    }

    @Test
    fun playingIsAnEffectAndTheExamLimitStopsASecondPlay() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(ListeningIntent.ChangeMode(TestMode.EXAM))
        vm.onIntent(ListeningIntent.Start(summary)); runCurrent()
        val effects = mutableListOf<ListeningEffect>()
        val collector = backgroundScope.launch(dispatcher) { vm.effects.collect { effects += it } }
        vm.onIntent(ListeningIntent.TogglePlay(playing = false)); runCurrent()
        vm.onIntent(ListeningIntent.TogglePlay(playing = false)); runCurrent()
        assertEquals(listOf<ListeningEffect>(ListeningEffect.PlayAudio("https://cdn/p1.mp3")), effects, "the limit is one play")
        vm.onIntent(ListeningIntent.TogglePlay(playing = true)); runCurrent()
        assertEquals(ListeningEffect.StopAudio, effects.last())
        collector.cancel()
        vm.onIntent(ListeningIntent.Close)
    }

    @Test
    fun whenTimeIsUpTheAnswersAreSentAndTheResultShown() = runTest(dispatcher) {
        val backend = FakeBackend(test, summary)
        val vm = vm(backend)
        vm.onIntent(ListeningIntent.ChangeMode(TestMode.EXAM))
        vm.onIntent(ListeningIntent.Start(summary)); runCurrent()
        vm.onIntent(ListeningIntent.Choose(q1, "a"))
        advanceTimeBy(3_100); advanceUntilIdle()
        assertEquals(Stage.RESULT, vm.state.value.stage)
        assertEquals(listOf("a"), backend.submitted.single().answers.single().answer)
    }

    @Test
    fun aFailedSubmitKeepsTheAnswersSoTheLearnerCanTryAgain() = runTest(dispatcher) {
        val backend = FakeBackend(test, summary).also { it.submitFails = true }
        val vm = vm(backend)
        vm.onIntent(ListeningIntent.Start(summary)); advanceUntilIdle()
        vm.onIntent(ListeningIntent.Choose(q1, "a"))
        vm.onIntent(ListeningIntent.Submit); advanceUntilIdle()
        assertEquals(Stage.SUBMIT_FAILED, vm.state.value.stage)
        assertEquals("offline", vm.state.value.message)
        assertEquals(listOf("a"), vm.state.value.session!!.answer(q1))
        backend.submitFails = false
        vm.onIntent(ListeningIntent.Submit); advanceUntilIdle()
        assertEquals(Stage.RESULT, vm.state.value.stage)
    }

    @Test
    fun aFailedSendInAnExamStopsTheClockAndKeepsTheAnswers() = runTest(dispatcher) {
        val backend = FakeBackend(test, summary).also { it.submitFails = true }
        val vm = vm(backend)
        vm.onIntent(ListeningIntent.ChangeMode(TestMode.EXAM))
        vm.onIntent(ListeningIntent.Start(summary)); runCurrent()
        vm.onIntent(ListeningIntent.Choose(q1, "a"))
        advanceTimeBy(1_000)
        vm.onIntent(ListeningIntent.Submit); runCurrent()
        assertEquals(Stage.SUBMIT_FAILED, vm.state.value.stage)
        val left = vm.state.value.session!!.remainingSec
        advanceTimeBy(5_000); runCurrent()
        assertEquals(left, vm.state.value.session!!.remainingSec, "time spent on the error screen is not taken from the learner")
        vm.onIntent(ListeningIntent.ResumeAnswering); runCurrent()
        assertEquals(Stage.RUNNING, vm.state.value.stage)
        assertEquals(listOf("a"), vm.state.value.session!!.answer(q1))
        advanceTimeBy(1_000); runCurrent()
        assertEquals(left!! - 1, vm.state.value.session!!.remainingSec, "the clock runs again")
        vm.onIntent(ListeningIntent.Close)
    }

    @Test
    fun aTestThatCannotStartShowsAFailureThatCanBeRetriedWithoutStartingTheClock() = runTest(dispatcher) {
        val backend = FakeBackend(test, summary).also { it.testFails = true }
        val vm = vm(backend)
        vm.onIntent(ListeningIntent.ChangeMode(TestMode.EXAM))
        vm.onIntent(ListeningIntent.Start(summary)); runCurrent()
        assertEquals(Stage.START_FAILED, vm.state.value.stage)
        advanceTimeBy(5_000); runCurrent()
        backend.testFails = false
        vm.onIntent(ListeningIntent.Again); runCurrent()
        assertEquals(Stage.RUNNING, vm.state.value.stage)
        assertEquals(3, vm.state.value.session!!.remainingSec, "the full time is still there")
        vm.onIntent(ListeningIntent.Close)
    }

    @Test
    fun practiceFeedbackNeedsAnAnswerAndIsKeptPerQuestion() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(ListeningIntent.Start(summary)); advanceUntilIdle()
        vm.onIntent(ListeningIntent.Check(q1)); advanceUntilIdle()
        assertTrue(vm.state.value.feedback.isEmpty(), "nothing to check yet")
        vm.onIntent(ListeningIntent.Choose(q1, "a"))
        vm.onIntent(ListeningIntent.Check(q1)); advanceUntilIdle()
        assertEquals(listOf("a"), vm.state.value.feedback.getValue("q1").key.correct)
        assertNull(vm.state.value.checking)
    }

    @Test
    fun closingForgetsTheRunSoTheNextOpeningStartsClean() = runTest(dispatcher) {
        val backend = FakeBackend(test, summary)
        val vm = vm(backend)
        vm.onIntent(ListeningIntent.Start(summary)); advanceUntilIdle()
        vm.onIntent(ListeningIntent.Close)
        assertEquals(Stage.RUNNING, vm.state.value.stage, "the screen sliding out keeps what it shows: no spinner flash")
        vm.onIntent(ListeningIntent.Open); advanceUntilIdle()
        assertEquals(2, backend.listCalls)
        assertEquals(Stage.LIST, vm.state.value.stage)
    }
}
