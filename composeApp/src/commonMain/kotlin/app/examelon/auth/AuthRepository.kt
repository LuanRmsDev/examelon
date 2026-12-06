package app.examelon.auth

import app.examelon.AppConfig
import app.examelon.core.ApiException
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import kotlinx.coroutines.CancellationException

/** What signing in needs from the identity service. Failures come as an [ApiException] with a message the learner can act on. */
interface AuthRepository {
    suspend fun signIn(email: String, password: String)

    /** True when the account must be confirmed from the e-mail before it can sign in. */
    suspend fun signUp(email: String, password: String): Boolean

    suspend fun sendResetLink(email: String)
}

/** Supabase Auth. On success the session status changes and `App()` shows the signed-in screen. */
class SupabaseAuthRepository(private val supabase: SupabaseClient) : AuthRepository {
    override suspend fun signIn(email: String, password: String) = guarded {
        supabase.auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
    }

    override suspend fun signUp(email: String, password: String): Boolean = guarded {
        supabase.auth.signUpWith(Email, redirectUrl = AppConfig.EMAIL_CONFIRMED_URL) {
            this.email = email
            this.password = password
        }
        // With email confirmation on, sign-up returns no session until the link is clicked.
        supabase.auth.currentSessionOrNull() == null
    }

    override suspend fun sendResetLink(email: String) = guarded {
        supabase.auth.resetPasswordForEmail(email, redirectUrl = AppConfig.PASSWORD_RESET_URL)
    }

    private suspend fun <T> guarded(call: suspend () -> T): T = try {
        call()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        throw ApiException(e.authMessage())
    }
}
