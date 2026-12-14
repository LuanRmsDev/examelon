package app.examelon.feature.placement

import app.examelon.core.ApiException
import app.examelon.domain.placement.PlacementBackend
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.api.ExerciseSet
import app.examelon.shared.api.ExerciseSetSummary
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.PlacementClip
import app.examelon.shared.api.PlacementPart
import app.examelon.shared.api.PlacementResult
import app.examelon.shared.api.PlacementSession
import app.examelon.shared.api.PlacementSubmit
import app.examelon.shared.api.PlacementTiming
import app.examelon.shared.api.SkillLevel
import app.examelon.shared.api.TestResult
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain

private fun item(id: String) = ExerciseItem(id, ExerciseEngine.MULTIPLE_CHOICE, "Q $id", listOf(ChoiceOption("a", "x"), ChoiceOption("b", "y")))

private fun part(skill: String, level: String) = PlacementPart(
    skill,
    ExerciseSet(ExerciseSetSummary("$skill-$level", ExerciseSkill.GRAMMAR, "t", "topic", level, itemCount = 2), items = listOf(item("q1"), item("q2"))),
)

// Two blocks with the same item ids: answers must not mix.
private val SESSION = PlacementSession("s1", listOf(part("grammar", "A2"), part("grammar", "B1")), "2026-12-12T15:00:00Z")
private val RESULT = PlacementResult(TestResult("r1", "placement", "2026-12-12T12:10:00Z", SkillLevel("overall", "B1", 40), listOf(SkillLevel("grammar", "B1", 40))), 3, 4)

private val SPEAKING_SESSION = SESSION.copy(speaking = listOf(PlacementClip(0, "http://x/a.mp3", 3000), PlacementClip(1, "http://x/b.mp3", 3000)))

private class FakeBackend : PlacementBackend {
    var withSpeaking = false
    var speakFails: String? = null
    var speakGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    val spoken = mutableListOf<Int>()
    var startFails: String? = null
    var startStatus: Int? = null
    var startBreaks = false
    var startEmpty = false
    var submitFails: String? = null
    var starts = 0
    val submitted = mutableListOf<PlacementSubmit>()
    override suspend fun start(): PlacementSession {
        starts++
        startFails?.let { throw ApiException(it, startStatus) }
        if (startBreaks) throw IllegalStateException("cannot decode")
        if (startEmpty) return PlacementSession("empty", emptyList(), "2999-01-01T00:00:00Z")
        return if (withSpeaking) SPEAKING_SESSION else SESSION
    }
    override suspend fun speak(sessionId: String, index: Int, wav: ByteArray) {
        speakGate?.await()
        speakFails?.let { throw ApiException(it) }
        spoken += index
    }
    override suspend fun submit(sessionId: String, request: PlacementSubmit): PlacementResult {
        submitFails?.let { throw ApiException(it) }
        submitted += request
        return RESULT
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PlacementViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val backend = FakeBackend()
    private var clock = 0L
    private val model = PlacementViewModel(backend) { clock }

    private fun started() {
        model.onIntent(PlacementIntent.Start)
        dispatcher.scheduler.runCurrent()
    }

    @Test
    fun theTestDoesNotStartUntilTheLearnerChoosesTo() {
        assertEquals(PlacementStep.INTRO, model.state.value.step)
        assertEquals(0, backend.starts)
    }

    @Test
    fun startingShowsTheFirstQuestionOfTheWholeTest() {
        model.onIntent(PlacementIntent.Start)
        assertEquals(PlacementStep.STARTING, model.state.value.step)
        dispatcher.scheduler.runCurrent()
        assertEquals(PlacementStep.PLAYING, model.state.value.step)
        assertEquals(4, model.state.value.questions.size)
        assertEquals(0, model.state.value.position)
    }

    @Test
    fun startingTwiceCountsOnceBecauseASecondTapIsIgnoredWhileStarting() {
        model.onIntent(PlacementIntent.Start)
        model.onIntent(PlacementIntent.Start)
        dispatcher.scheduler.runCurrent()
        assertEquals(1, backend.starts)
    }

    @Test
    fun anAnswerTheAppCannotReadShowsAFailureInsteadOfLoadingForEver() {
        backend.startBreaks = true
        model.onIntent(PlacementIntent.Start)
        dispatcher.scheduler.runCurrent()
        assertEquals(PlacementStep.START_FAILED, model.state.value.step)
        assertEquals("Something went wrong with the test. Try again.", model.state.value.message)
        backend.startBreaks = false
        model.onIntent(PlacementIntent.Retry)
        dispatcher.scheduler.runCurrent()
        assertEquals(PlacementStep.PLAYING, model.state.value.step)
    }

    @Test
    fun aTestWithNoQuestionsIsAFailureNotABlankScreen() {
        backend.startEmpty = true
        model.onIntent(PlacementIntent.Start)
        dispatcher.scheduler.runCurrent()
        assertEquals(PlacementStep.START_FAILED, model.state.value.step)
        assertTrue(model.state.value.message!!.contains("no questions"))
        backend.startEmpty = false
        model.onIntent(PlacementIntent.Retry)
        dispatcher.scheduler.runCurrent()
        assertEquals(PlacementStep.PLAYING, model.state.value.step)
    }

    @Test
    fun retryFromABrokenStateBeginsAgainFromTheIntroduction() {
        started()
        assertEquals(PlacementStep.PLAYING, model.state.value.step)
        model.onIntent(PlacementIntent.Retry)
        dispatcher.scheduler.runCurrent()
        assertEquals(PlacementStep.PLAYING, model.state.value.step)
        assertEquals(0, model.state.value.position)
        assertEquals(2, backend.starts)
    }

    @Test
    fun theFreePlansLimitIsExplainedNotOfferedAsARetry() {
        for (status in listOf(403, 429)) {
            val limited = FakeBackend()
            limited.startFails = "The free plan includes one placement test. Premium lets you take it again."
            limited.startStatus = status
            val vm = PlacementViewModel(limited)
            vm.onIntent(PlacementIntent.Start)
            dispatcher.scheduler.runCurrent()
            assertEquals(PlacementStep.LIMIT_REACHED, vm.state.value.step, "status $status")
            assertEquals("The free plan includes one placement test. Premium lets you take it again.", vm.state.value.message)
            // asking again changes nothing: no request is made
            vm.onIntent(PlacementIntent.Retry)
            dispatcher.scheduler.runCurrent()
            assertEquals(PlacementStep.LIMIT_REACHED, vm.state.value.step)
            assertEquals(1, limited.starts)
        }
    }

    @Test
    fun aRefusedStartShowsTheServersReasonAndCanBeRetried() {
        backend.startFails = "You have used today's free test."
        model.onIntent(PlacementIntent.Start)
        dispatcher.scheduler.runCurrent()
        assertEquals(PlacementStep.START_FAILED, model.state.value.step)
        assertEquals("You have used today's free test.", model.state.value.message)
        backend.startFails = null
        model.onIntent(PlacementIntent.Retry)
        dispatcher.scheduler.runCurrent()
        assertEquals(PlacementStep.PLAYING, model.state.value.step)
    }

    @Test
    fun answersInDifferentBlocksStayApartEvenWithTheSameItemId() {
        started()
        val item = item("q1")
        model.onIntent(PlacementIntent.Choose(0, item, "a"))
        model.onIntent(PlacementIntent.Choose(1, item, "b"))
        assertEquals(listOf("a"), model.state.value.answers[answerKey(0, "q1")])
        assertEquals(listOf("b"), model.state.value.answers[answerKey(1, "q1")])
    }

    @Test
    fun theTestOnlyMovesForwardAndTheLastNextSendsIt() {
        started()
        repeat(3) { i -> model.onIntent(PlacementIntent.Choose(if (i < 2) 0 else 1, item(if (i % 2 == 0) "q1" else "q2"), "b")); model.onIntent(PlacementIntent.Next) }
        assertEquals(3, model.state.value.position)
        assertTrue(model.state.value.isLast)
        assertEquals(1, (model.state.value.current as ExerciseQuestion).part)
        model.onIntent(PlacementIntent.Choose(1, item("q2"), "b"))
        model.onIntent(PlacementIntent.Next)
        assertEquals(PlacementStep.SUBMITTING, model.state.value.step)
    }

    @Test
    fun nextWorksOnlyOnceTheQuestionIsAnsweredButTheTimerAlwaysMovesOn() {
        started()
        assertEquals(false, model.state.value.canContinue)
        model.onIntent(PlacementIntent.Next)
        assertEquals(0, model.state.value.position, "no answer, no Next")
        model.onIntent(PlacementIntent.SetSlot(0, item("q1"), 0, "   "))
        assertEquals(false, model.state.value.canContinue, "a blank answer is not an answer")
        model.onIntent(PlacementIntent.Choose(0, item("q1"), "a"))
        assertEquals(true, model.state.value.canContinue)
        model.onIntent(PlacementIntent.Next)
        assertEquals(1, model.state.value.position)
        model.onIntent(PlacementIntent.TimeUp) // time ran out with nothing answered
        assertEquals(2, model.state.value.position)
    }

    @Test
    fun aSpeakingQuestionCanBeLeftOnlyAfterTheRecordingIsKept() {
        backend.withSpeaking = true
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        backend.speakGate = gate
        started()
        repeat(4) { model.onIntent(PlacementIntent.TimeUp) }
        assertEquals(4, model.state.value.position)
        model.onIntent(PlacementIntent.Speak(0, byteArrayOf(1)))
        dispatcher.scheduler.runCurrent()
        assertEquals(false, model.state.value.canContinue, "still on its way")
        model.onIntent(PlacementIntent.Next)
        assertEquals(4, model.state.value.position)
        gate.complete(Unit)
        dispatcher.scheduler.runCurrent()
        assertEquals(true, model.state.value.canContinue)
        model.onIntent(PlacementIntent.Next)
        assertEquals(5, model.state.value.position)
    }

    @Test
    fun everyQuestionHasItsOwnTimeFromTheMomentItIsShown() {
        clock = 1_000
        started()
        // grammar: 30 seconds
        assertEquals(1_000 + 30_000L, model.state.value.deadlineMs)
        clock = 11_000
        model.onIntent(PlacementIntent.TimeUp)
        assertEquals(11_000 + 30_000L, model.state.value.deadlineMs)
    }

    @Test
    fun whenTheTimeRunsOutTheAnswerStaysAndTheTestMovesOnOrIsSent() {
        started()
        model.onIntent(PlacementIntent.Choose(0, item("q1"), "b"))
        model.onIntent(PlacementIntent.TimeUp)
        assertEquals(1, model.state.value.position)
        assertEquals(listOf("b"), model.state.value.answers[answerKey(0, "q1")])
        repeat(2) { model.onIntent(PlacementIntent.TimeUp) }
        model.onIntent(PlacementIntent.TimeUp) // the last question
        dispatcher.scheduler.runCurrent()
        assertEquals(PlacementStep.RESULT, model.state.value.step)
        assertEquals(1, backend.submitted.single().answers.size)
    }

    @Test
    fun speakingQuestionsComeAfterTheOthersAndTakeTheirOwnTime() {
        backend.withSpeaking = true
        started()
        val qs = model.state.value.questions
        assertEquals(6, qs.size)
        assertTrue(qs.take(4).all { it is ExerciseQuestion })
        assertTrue(qs.drop(4).all { it is SpeakingQuestion })
        assertEquals(PlacementTiming.SPEAKING_SEC, qs.last().seconds)
        assertEquals(6, model.state.value.unanswered)
    }

    @Test
    fun aRecordingIsSentOnItsOwnAndSendingTheTestWaitsForIt() {
        backend.withSpeaking = true
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        backend.speakGate = gate
        started()
        model.onIntent(PlacementIntent.Speak(0, byteArrayOf(1)))
        dispatcher.scheduler.runCurrent()
        assertEquals(SpeakStatus.SENDING, model.state.value.speak[0])
        model.onIntent(PlacementIntent.Speak(0, byteArrayOf(1))) // a second tap while it travels is ignored
        model.onIntent(PlacementIntent.Submit)
        dispatcher.scheduler.runCurrent()
        assertTrue(backend.submitted.isEmpty(), "the answers wait for the recording")
        gate.complete(Unit)
        dispatcher.scheduler.runCurrent()
        assertEquals(listOf(0), backend.spoken)
        assertEquals(PlacementStep.RESULT, model.state.value.step)
        assertEquals(1, backend.submitted.size)
    }

    @Test
    fun aRecordingThatCouldNotBeSentCanBeMadeAgain() {
        backend.withSpeaking = true
        backend.speakFails = "We could not analyze your recording."
        started()
        model.onIntent(PlacementIntent.Speak(1, byteArrayOf(1)))
        dispatcher.scheduler.runCurrent()
        assertEquals(SpeakStatus.FAILED, model.state.value.speak[1])
        assertEquals("We could not analyze your recording.", model.state.value.speakMessage)
        backend.speakFails = null
        model.onIntent(PlacementIntent.Speak(1, byteArrayOf(1)))
        dispatcher.scheduler.runCurrent()
        assertEquals(SpeakStatus.SENT, model.state.value.speak[1])
        assertEquals(5, model.state.value.unanswered)
    }

    @Test
    fun sendingGivesTheLevelAndOnlyIncludesAnsweredQuestionsAndTheTime() {
        started()
        clock = 90_000
        model.onIntent(PlacementIntent.Choose(0, item("q1"), "b"))
        model.onIntent(PlacementIntent.SetSlot(1, item("q2"), 0, "   "))
        assertEquals(3, model.state.value.unanswered)
        model.onIntent(PlacementIntent.Submit)
        assertEquals(PlacementStep.SUBMITTING, model.state.value.step)
        dispatcher.scheduler.runCurrent()
        assertEquals(PlacementStep.RESULT, model.state.value.step)
        assertEquals("B1", model.state.value.result?.result?.overall?.cefr)
        val sent = backend.submitted.single()
        assertEquals(1, sent.answers.size)
        assertEquals(0, sent.answers.single().part)
        assertEquals(90, sent.durationSec)
    }

    @Test
    fun aFailedSendKeepsEveryAnswerAndCanBeSentAgain() {
        started()
        model.onIntent(PlacementIntent.Choose(0, item("q1"), "b"))
        backend.submitFails = "offline"
        model.onIntent(PlacementIntent.Submit)
        dispatcher.scheduler.runCurrent()
        assertEquals(PlacementStep.SUBMIT_FAILED, model.state.value.step)
        assertEquals("offline", model.state.value.message)
        model.onIntent(PlacementIntent.KeepEditing)
        assertEquals(PlacementStep.PLAYING, model.state.value.step)
        assertEquals(listOf("b"), model.state.value.answers[answerKey(0, "q1")])
        backend.submitFails = null
        model.onIntent(PlacementIntent.Submit)
        dispatcher.scheduler.runCurrent()
        assertEquals(PlacementStep.RESULT, model.state.value.step)
    }

    @Test
    fun retryAfterAFailedSendSendsAgainWithoutStartingANewTest() {
        started()
        backend.submitFails = "offline"
        model.onIntent(PlacementIntent.Submit)
        dispatcher.scheduler.runCurrent()
        backend.submitFails = null
        model.onIntent(PlacementIntent.Retry)
        dispatcher.scheduler.runCurrent()
        assertEquals(PlacementStep.RESULT, model.state.value.step)
        assertEquals(1, backend.starts)
    }

    @Test
    fun answersAreIgnoredOutsideTheQuestions() {
        model.onIntent(PlacementIntent.Choose(0, item("q1"), "a"))
        assertTrue(model.state.value.answers.isEmpty())
        assertNull(model.state.value.result)
    }
}
