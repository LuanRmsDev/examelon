package app.examelon.shared.auth

/** Minimum password length. Keep it in sync with Supabase: Authentication → Providers → Email. */
const val MIN_PASSWORD_LENGTH = 8

enum class CredentialsError { EmailMissing, EmailInvalid, PasswordMissing, PasswordTooShort }

// Deliberately loose: one @, something before it, a dot in the domain. The server is the real check.
private val EMAIL_SHAPE = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

/**
 * Checks credentials before they are sent to Supabase, so users get instant feedback.
 * Password length is only enforced on sign-up; sign-in must accept whatever the account has.
 */
fun validateCredentials(email: String, password: String, isSignUp: Boolean): List<CredentialsError> = buildList {
    val trimmed = email.trim()
    when {
        trimmed.isEmpty() -> add(CredentialsError.EmailMissing)
        !EMAIL_SHAPE.matches(trimmed) -> add(CredentialsError.EmailInvalid)
    }
    when {
        password.isEmpty() -> add(CredentialsError.PasswordMissing)
        isSignUp && password.length < MIN_PASSWORD_LENGTH -> add(CredentialsError.PasswordTooShort)
    }
}
