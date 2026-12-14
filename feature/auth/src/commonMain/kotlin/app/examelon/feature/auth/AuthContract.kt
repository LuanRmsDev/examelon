package app.examelon.feature.auth

import app.examelon.shared.auth.CredentialsError

enum class AuthMode { SIGN_IN, SIGN_UP, FORGOT }

/** Everything the sign-in screen draws, including what the learner has typed (it survives rotation). */
data class AuthState(
    val mode: AuthMode = AuthMode.SIGN_IN,
    val email: String = "",
    val password: String = "",
    val fieldErrors: List<CredentialsError> = emptyList(),
    val error: String? = null,
    val notice: String? = null,
    val loading: Boolean = false,
)

sealed interface AuthIntent {
    data class EmailChanged(val text: String) : AuthIntent
    data class PasswordChanged(val text: String) : AuthIntent
    /** The main button, or Done on the keyboard. */
    data object Submit : AuthIntent
    /** The link under the button: sign in <-> create account, or back from the reset step. */
    data object SwitchMode : AuthIntent
    data object ForgotPassword : AuthIntent
}
