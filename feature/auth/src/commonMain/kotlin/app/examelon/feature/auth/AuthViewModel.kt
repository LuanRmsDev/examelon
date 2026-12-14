package app.examelon.feature.auth

import app.examelon.core.ApiException
import app.examelon.domain.auth.AuthRepository
import app.examelon.shared.auth.validateCredentials
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Email and password sign-in, sign-up and the "forgot password" step. */
class AuthViewModel(private val repository: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(AuthState())
    val state: StateFlow<AuthState> = _state.asStateFlow()

    fun onIntent(intent: AuthIntent) {
        when (intent) {
            is AuthIntent.EmailChanged -> _state.update { it.copy(email = intent.text) }
            is AuthIntent.PasswordChanged -> _state.update { it.copy(password = intent.text) }
            AuthIntent.Submit -> submit()
            AuthIntent.SwitchMode -> _state.update {
                it.copy(
                    mode = when (it.mode) { AuthMode.FORGOT -> AuthMode.SIGN_IN; AuthMode.SIGN_IN -> AuthMode.SIGN_UP; AuthMode.SIGN_UP -> AuthMode.SIGN_IN },
                    fieldErrors = emptyList(), error = null, notice = null,
                )
            }
            AuthIntent.ForgotPassword -> _state.update { it.copy(mode = AuthMode.FORGOT, fieldErrors = emptyList(), error = null, notice = null) }
        }
    }

    private fun submit() {
        val s = _state.value
        if (s.loading) return
        // The reset step has no password, so a placeholder keeps the shared check quiet about it.
        val errors = validateCredentials(s.email, if (s.mode == AuthMode.FORGOT) "-" else s.password, s.mode == AuthMode.SIGN_UP)
        _state.update { it.copy(error = null, notice = null, fieldErrors = errors) }
        if (errors.isNotEmpty()) return
        val address = s.email.trim()
        _state.update { it.copy(loading = true) }
        viewModelScope.launch {
            try {
                when (s.mode) {
                    AuthMode.FORGOT -> {
                        repository.sendResetLink(address)
                        // Same answer whether or not the address has an account, so this can't be used to find out who does.
                        _state.update { it.copy(notice = "If $address has an Examelon account, we sent a link to reset the password. It works for an hour.") }
                    }
                    AuthMode.SIGN_UP -> if (repository.signUp(address, s.password)) {
                        _state.update { it.copy(notice = "Check your inbox at $address and tap the link to confirm your account. Then sign in.", mode = AuthMode.SIGN_IN, password = "") }
                    }
                    AuthMode.SIGN_IN -> repository.signIn(address, s.password)
                }
            } catch (e: ApiException) {
                _state.update { it.copy(error = e.message) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }
}
