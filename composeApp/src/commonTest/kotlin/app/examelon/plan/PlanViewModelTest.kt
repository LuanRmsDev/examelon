
package app.examelon.plan

import app.examelon.core.ApiException
import app.examelon.di.ServerEntitlements
import app.examelon.domain.plan.PlanBackend
import app.examelon.domain.plan.PlanRepository
import app.examelon.feature.plan.PlanIntent
import app.examelon.feature.plan.PlanViewModel
import app.examelon.shared.api.PlanLimits
import app.examelon.shared.api.PlanNames
import app.examelon.shared.api.PlanResponse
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

private val FREE = PlanResponse(PlanNames.FREE, limits = PlanLimits(testsPerDay = 1, practicePerDay = null, placementTests = 1))
private val PREMIUM = PlanResponse(PlanNames.PREMIUM, "admin", null, PlanLimits())

private class FakeBackend(var answer: PlanResponse = FREE, var fails: Boolean = false) : PlanBackend {
    var calls = 0
    override suspend fun plan(): PlanResponse {
        calls++
        if (fails) throw ApiException("offline")
        return answer
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PlanViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val backend = FakeBackend()
    private val repository = PlanRepository(backend)
    private val model = PlanViewModel(repository)

    @Test
    fun nothingIsKnownUntilTheServerAnswers() {
        assertNull(model.state.value.plan)
        assertFalse(ServerEntitlements(repository).known)
    }

    @Test
    fun loadingShowsThePlanTheServerSent() {
        model.onIntent(PlanIntent.Load)
        assertTrue(model.state.value.loading)
        dispatcher.scheduler.runCurrent()
        assertEquals(FREE, model.state.value.plan)
        assertFalse(model.state.value.loading)
        assertFalse(model.state.value.failed)
    }

    @Test
    fun aSecondLoadWhileOneIsRunningDoesNotAskAgain() {
        model.onIntent(PlanIntent.Load)
        model.onIntent(PlanIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertEquals(1, backend.calls)
    }

    @Test
    fun aFailureIsStateAndAnAnswerKeptFromBeforeIsNotDroppedByIt() {
        model.onIntent(PlanIntent.Load)
        dispatcher.scheduler.runCurrent()
        backend.answer = PREMIUM
        backend.fails = true
        model.onIntent(PlanIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertTrue(model.state.value.failed)
        assertEquals(FREE, model.state.value.plan, "keeps the last answer")
        backend.fails = false
        model.onIntent(PlanIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertFalse(model.state.value.failed)
        assertEquals(PREMIUM, model.state.value.plan)
    }

    @Test
    fun signingOutForgetsThePlanSoTheNextAccountNeverSeesIt() {
        backend.answer = PREMIUM
        model.onIntent(PlanIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertTrue(ServerEntitlements(repository).adFree)
        model.onIntent(PlanIntent.Clear)
        assertNull(model.state.value.plan)
        assertNull(repository.plan.value)
        assertFalse(ServerEntitlements(repository).known)
    }

    @Test
    fun onlyPremiumTurnsAdsOff() {
        val entitlements = ServerEntitlements(repository)
        model.onIntent(PlanIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertTrue(entitlements.known)
        assertFalse(entitlements.adFree)
        backend.answer = PREMIUM
        model.onIntent(PlanIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertTrue(entitlements.adFree)
    }
}
