package app.examelon.feature.auth

import app.examelon.domain.auth.Account
import app.examelon.domain.auth.SessionRepository
import app.examelon.domain.auth.SessionState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class SessionViewModelTest {
    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private class FakeSessions : SessionRepository {
        val current = MutableStateFlow<SessionState>(SessionState.Initializing)
        override val state = current
        var signedOut = 0
        var deleted = 0
        override suspend fun signOut() { signedOut++ }
        override suspend fun deleteAccount() { deleted++ }
    }

    @Test
    fun followsTheSession() = runTest {
        val sessions = FakeSessions()
        val model = SessionViewModel(sessions)
        // The state is only live while somebody watches it, as in the app.
        val watcher = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }
        assertEquals(SessionState.Initializing, model.state.value)
        val ana = Account("Ana Souza", "ana@example.com")
        sessions.current.value = SessionState.SignedIn(ana)
        assertEquals(SessionState.SignedIn(ana), model.state.value)
        assertEquals("Ana", ana.firstName)
        sessions.current.value = SessionState.SignedOut
        assertEquals(SessionState.SignedOut, model.state.value)
        watcher.cancel()
    }

    @Test
    fun signOutAndDeleteGoToTheRepository() = runTest {
        val sessions = FakeSessions()
        val model = SessionViewModel(sessions)
        model.signOut()
        model.deleteAccount()
        assertEquals(1, sessions.signedOut)
        assertEquals(1, sessions.deleted)
    }
}
