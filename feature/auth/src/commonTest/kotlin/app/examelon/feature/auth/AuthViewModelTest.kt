package app.examelon.feature.auth

import app.examelon.core.ApiException
import app.examelon.domain.auth.AuthRepository
import app.examelon.shared.auth.CredentialsError
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private class FakeAuth : AuthRepository {
        val calls = mutableListOf<String>()
        var failure: String? = null
        var confirmationNeeded = true
        var gate: CompletableDeferred<Unit>? = null

        private suspend fun record(call: String) {
            calls += call
            gate?.await()
            failure?.let { throw ApiException(it) }
        }
        override suspend fun signIn(email: String, password: String) = record("signIn $email")
        override suspend fun signUp(email: String, password: String): Boolean { record("signUp $email"); return confirmationNeeded }
        override suspend fun sendResetLink(email: String) = record("reset $email")
    }

    private fun vm(auth: FakeAuth = FakeAuth()) = AuthViewModel(auth)

    private fun AuthViewModel.type(email: String, password: String = "") {
        onIntent(AuthIntent.EmailChanged(email)); onIntent(AuthIntent.PasswordChanged(password))
    }

    @Test
    fun whatIsTypedIsKeptInTheState() {
        val vm = vm().also { it.type("maya@example.com", "secret123") }
        assertEquals("maya@example.com", vm.state.value.email)
        assertEquals("secret123", vm.state.value.password)
    }

    @Test
    fun badInputIsReportedOnTheFieldsAndNothingIsSent() = runTest(dispatcher) {
        val auth = FakeAuth()
        val vm = vm(auth).also { it.type("not-an-email", "") }
        vm.onIntent(AuthIntent.Submit); runCurrent()
        assertEquals(listOf(CredentialsError.EmailInvalid, CredentialsError.PasswordMissing), vm.state.value.fieldErrors)
        assertTrue(auth.calls.isEmpty())
    }

    @Test
    fun signInSendsTheTrimmedAddress() = runTest(dispatcher) {
        val auth = FakeAuth()
        val vm = vm(auth).also { it.type("  maya@example.com ", "secret123") }
        vm.onIntent(AuthIntent.Submit); runCurrent()
        assertEquals(listOf("signIn maya@example.com"), auth.calls)
        assertTrue(!vm.state.value.loading)
        assertNull(vm.state.value.error)
    }

    @Test
    fun aRefusalShowsItsMessageAndStopsLoading() = runTest(dispatcher) {
        val auth = FakeAuth().also { it.failure = "Wrong email or password." }
        val vm = vm(auth).also { it.type("maya@example.com", "secret123") }
        vm.onIntent(AuthIntent.Submit); runCurrent()
        assertEquals("Wrong email or password.", vm.state.value.error)
        assertTrue(!vm.state.value.loading)
    }

    @Test
    fun aSecondTapWhileWaitingIsIgnored() = runTest(dispatcher) {
        val auth = FakeAuth().also { it.gate = CompletableDeferred() }
        val vm = vm(auth).also { it.type("maya@example.com", "secret123") }
        vm.onIntent(AuthIntent.Submit); runCurrent()
        assertTrue(vm.state.value.loading)
        vm.onIntent(AuthIntent.Submit); runCurrent()
        assertEquals(1, auth.calls.size)
        auth.gate!!.complete(Unit); runCurrent()
        assertTrue(!vm.state.value.loading)
    }

    @Test
    fun signUpNeedingConfirmationReturnsToSignInWithANoticeAndClearsThePassword() = runTest(dispatcher) {
        val auth = FakeAuth()
        val vm = vm(auth).also { it.type("maya@example.com", "secret123") }
        vm.onIntent(AuthIntent.SwitchMode)
        assertEquals(AuthMode.SIGN_UP, vm.state.value.mode)
        vm.onIntent(AuthIntent.Submit); runCurrent()
        assertEquals(AuthMode.SIGN_IN, vm.state.value.mode)
        assertTrue(vm.state.value.notice!!.contains("maya@example.com"))
        assertEquals("", vm.state.value.password)
    }

    @Test
    fun signUpEnforcesTheMinimumPasswordLengthButSignInDoesNot() = runTest(dispatcher) {
        val auth = FakeAuth()
        val vm = vm(auth).also { it.type("maya@example.com", "short") }
        vm.onIntent(AuthIntent.Submit); runCurrent()
        assertEquals(listOf("signIn maya@example.com"), auth.calls, "an old account keeps whatever password it has")
        vm.onIntent(AuthIntent.SwitchMode)
        vm.onIntent(AuthIntent.Submit); runCurrent()
        assertEquals(listOf(CredentialsError.PasswordTooShort), vm.state.value.fieldErrors)
        assertEquals(1, auth.calls.size)
    }

    @Test
    fun theResetStepNeedsOnlyAnEmailAndGivesTheSameAnswerForAnyAddress() = runTest(dispatcher) {
        val auth = FakeAuth()
        val vm = vm(auth).also { it.type("maya@example.com") }
        vm.onIntent(AuthIntent.ForgotPassword)
        assertEquals(AuthMode.FORGOT, vm.state.value.mode)
        vm.onIntent(AuthIntent.Submit); runCurrent()
        assertEquals(listOf("reset maya@example.com"), auth.calls)
        assertTrue(vm.state.value.notice!!.startsWith("If maya@example.com has an Examelon account"))
        vm.onIntent(AuthIntent.SwitchMode)
        assertEquals(AuthMode.SIGN_IN, vm.state.value.mode)
        assertNull(vm.state.value.notice)
    }
}
