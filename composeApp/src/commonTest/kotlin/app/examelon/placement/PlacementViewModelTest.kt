package app.examelon.placement

import app.examelon.core.ApiException
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.api.ExerciseSet
import app.examelon.shared.api.ExerciseSetSummary
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.PlacementPart
import app.examelon.shared.api.PlacementResult
import app.examelon.shared.api.PlacementSession
import app.examelon.shared.api.PlacementSubmit
import app.examelon.shared.api.SkillLevel
import app.examelon.shared.api.TestResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun item(id: String) = ExerciseItem(id, ExerciseEngine.MULTIPLE_CHOICE, "Q $id", listOf(ChoiceOption("a", "x"), ChoiceOption("b", "y")))

private fun part(skill: String, level: String) = PlacementPart(
    skill,
    ExerciseSet(ExerciseSetSummary("$skill-$level", ExerciseSkill.GRAMMAR, "t", "topic", level, itemCount = 2), items = listOf(item("q1"), item("q2"))),
)

// Two blocks with the same item ids: answers must not mix.
private val SESSION = PlacementSession("s1", listOf(part("grammar", "A2"), part("grammar", "B1")), "2026-12-12T15:00:00Z")
private val RESULT = PlacementResult(TestResult("r1", "placement", "2026-12-12T12:10:00Z", SkillLevel("overall", "B1", 40), listOf(SkillLevel("grammar", "B1", 40))), 3, 4)

private class FakeBackend : PlacementBackend {
    var startFails: String? = null
    var submitFails: String? = null
    var starts = 0
    val submitted = mutableListOf<PlacementSubmit>()
    override suspend fun start(): PlacementSession {
        starts++
        startFails?.let { throw ApiException(it) }
        return SESSION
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
    fun movingStaysInsideTheTest() {
        started()
        model.onIntent(PlacementIntent.Previous)
        assertEquals(0, model.state.value.position)
        repeat(10) { model.onIntent(PlacementIntent.Next) }
        assertEquals(3, model.state.value.position)
        assertTrue(model.state.value.isLast)
        assertEquals(1, model.state.value.current?.part)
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
