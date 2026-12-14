package app.examelon.domain.auth

import app.examelon.core.ApiException

/** What signing in needs from the identity service. Failures come as an [ApiException] with a message the learner can act on. */
interface AuthRepository {
    suspend fun signIn(email: String, password: String)

    /** True when the account must be confirmed from the e-mail before it can sign in. */
    suspend fun signUp(email: String, password: String): Boolean

    suspend fun sendResetLink(email: String)
}
