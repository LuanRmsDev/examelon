package app.examelon.feature.review

import app.examelon.core.ApiException
import app.examelon.domain.review.ReviewBackend
import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.api.ItemReview
import app.examelon.shared.api.ReviewQuestion
import app.examelon.shared.api.SpeakingReview
import app.examelon.shared.api.TestReview
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain

private fun question(skill: String, right: Boolean) = ReviewQuestion(
    skill, "B1",
    item = ExerciseItem("q", ExerciseEngine.MULTIPLE_CHOICE, "Q?", listOf(ChoiceOption("a", "x"), ChoiceOption("b", "y"))),
    review = ItemReview("q", if (right) 1.0 else 0.0, 1.0, right, listOf(if (right) "b" else "a"), AnswerKey(correct = listOf("b")), "Because."),
    earned = if (right) 1.0 else 0.0,
)

private val REVIEW = TestReview(
    "r1", "placement", "2026-12-13T10:00:00Z",
    listOf(
        question("grammar", true), question("grammar", false), question("listening", false),
        ReviewQuestion("speaking", "A2", speaking = SpeakingReview("Good morning", "good morning", 95, recorded = true), earned = 0.95),
    ),
)

private class FakeReviews : ReviewBackend {
    var fails: String? = null
    var calls = 0
    override suspend fun review(resultId: String): TestReview {
        calls++
        fails?.let { throw ApiException(it) }
        return REVIEW
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val backend = FakeReviews()
    private val model = ReviewViewModel("r1", backend)

    @Test
    fun theReviewLoadsOnceAndCountsWhatWasRightBySkill() {
        model.onIntent(ReviewIntent.Load)
        dispatcher.scheduler.runCurrent()
        model.onIntent(ReviewIntent.Load) // a rotation asks again: nothing is fetched twice
        dispatcher.scheduler.runCurrent()
        assertEquals(1, backend.calls)
        val s = model.state.value
        assertNotNull(s.review)
        assertEquals(2, s.correctCount)
        assertEquals(listOf(Triple("grammar", 1, 2), Triple("listening", 0, 1), Triple("speaking", 1, 1)), s.bySkill)
    }

    @Test
    fun onlyMistakesKeepsTheNumbersOfTheWholeTest() {
        model.onIntent(ReviewIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertEquals(4, model.state.value.shown.size)
        model.onIntent(ReviewIntent.ToggleMistakes)
        assertEquals(listOf(2, 3), model.state.value.shown.map { it.first })
        model.onIntent(ReviewIntent.ToggleMistakes)
        assertEquals(4, model.state.value.shown.size)
    }

    @Test
    fun aFailedLoadShowsTheReasonAndCanBeTriedAgain() {
        backend.fails = "There is no review for this test."
        model.onIntent(ReviewIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertEquals("There is no review for this test.", model.state.value.error)
        assertNull(model.state.value.review)
        backend.fails = null
        model.onIntent(ReviewIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertNotNull(model.state.value.review)
        assertNull(model.state.value.error)
    }
}
