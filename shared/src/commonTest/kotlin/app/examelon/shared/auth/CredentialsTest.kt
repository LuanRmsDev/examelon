package app.examelon.shared.auth

import app.examelon.shared.auth.CredentialsError.EmailInvalid
import app.examelon.shared.auth.CredentialsError.EmailMissing
import app.examelon.shared.auth.CredentialsError.PasswordMissing
import app.examelon.shared.auth.CredentialsError.PasswordTooShort
import kotlin.test.Test
import kotlin.test.assertEquals

class CredentialsTest {
    @Test
    fun validCredentialsPass() {
        assertEquals(emptyList(), validateCredentials(" learner@example.com ", "longenough", isSignUp = true))
    }

    @Test
    fun emailIsRequiredAndShaped() {
        assertEquals(listOf(EmailMissing), validateCredentials("  ", "longenough", isSignUp = false))
        assertEquals(listOf(EmailInvalid), validateCredentials("learner@example", "longenough", isSignUp = false))
        assertEquals(listOf(EmailInvalid), validateCredentials("learner example.com", "longenough", isSignUp = false))
    }

    @Test
    fun passwordLengthOnlyMattersOnSignUp() {
        assertEquals(listOf(PasswordTooShort), validateCredentials("a@b.co", "short", isSignUp = true))
        assertEquals(emptyList(), validateCredentials("a@b.co", "short", isSignUp = false))
        assertEquals(listOf(PasswordMissing), validateCredentials("a@b.co", "", isSignUp = false))
    }
}
