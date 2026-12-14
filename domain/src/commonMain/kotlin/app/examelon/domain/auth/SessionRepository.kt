package app.examelon.domain.auth

import kotlinx.coroutines.flow.Flow

/** Whether anyone is signed in, in the app's own words (no identity-provider types leak out of `auth/`). */
sealed interface SessionState {
    /** The stored session is still being read. */
    data object Initializing : SessionState
    data object SignedOut : SessionState
    data class SignedIn(val account: Account) : SessionState
}

/** The signed-in session: who it is, and ending it. Signing in is [AuthRepository]. */
interface SessionRepository {
    val state: Flow<SessionState>

    /** Forgets the session. Does not throw: if the server cannot be told, the session is still dropped on this device. */
    suspend fun signOut()

    /**
     * Permanently deletes the signed-in account (the `delete_own_account` database function, see migration V5), then
     * forgets the session on this device so the app returns to Sign in. Throws if the server refused or is unreachable,
     * and in that case the account is still there.
     */
    suspend fun deleteAccount()
}
