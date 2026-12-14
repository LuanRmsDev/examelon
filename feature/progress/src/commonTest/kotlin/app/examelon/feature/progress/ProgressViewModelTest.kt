package app.examelon.feature.progress

import app.examelon.core.ApiException
import app.examelon.domain.progress.ProgressBackend
import app.examelon.domain.progress.ProgressRepository
import app.examelon.shared.api.LevelSnapshot
import app.examelon.shared.api.ProgressResponse
import app.examelon.shared.api.SkillLevel
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain

private val B1 = SkillLevel("overall", "B1", 40)
private val TAKEN = ProgressResponse(current = LevelSnapshot("2026-12-12T12:00:00Z", B1, listOf(SkillLevel("reading", "B1", 40))), placementsTaken = 1)

private class FakeBackend(var answer: ProgressResponse = TAKEN, var fails: Boolean = false) : ProgressBackend {
    var calls = 0
    override suspend fun progress(): ProgressResponse {
        calls++
        if (fails) throw ApiException("offline")
        return answer
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ProgressViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val backend = FakeBackend()
    private val repository = ProgressRepository(backend)
    private val model = ProgressViewModel(repository)

    @Test
    fun beforeTheFirstAnswerHomeShouldWait() {
        assertTrue(model.state.value.waiting)
        model.onIntent(ProgressIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertFalse(model.state.value.waiting)
        assertEquals(TAKEN, model.state.value.progress)
    }

    @Test
    fun aFailedFirstLoadStopsWaitingSoTheLearnerCanStillUseTheApp() {
        backend.fails = true
        model.onIntent(ProgressIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertTrue(model.state.value.failed)
        assertFalse(model.state.value.waiting)
        assertNull(model.state.value.progress)
    }

    @Test
    fun aDroppedConnectionKeepsTheLevelWeKnew() {
        model.onIntent(ProgressIntent.Load)
        dispatcher.scheduler.runCurrent()
        backend.fails = true
        model.onIntent(ProgressIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertEquals(TAKEN, model.state.value.progress)
        assertTrue(model.state.value.failed)
    }

    @Test
    fun askingWhileALoadIsRunningDoesNotAskTwice() {
        model.onIntent(ProgressIntent.Load)
        model.onIntent(ProgressIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertEquals(1, backend.calls)
    }

    @Test
    fun signingOutForgetsTheLevel() {
        model.onIntent(ProgressIntent.Load)
        dispatcher.scheduler.runCurrent()
        model.onIntent(ProgressIntent.Clear)
        assertNull(model.state.value.progress)
        assertNull(repository.progress.value)
        assertTrue(model.state.value.waiting)
    }
}
