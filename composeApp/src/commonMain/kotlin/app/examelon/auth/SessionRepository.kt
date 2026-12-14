package app.examelon.auth

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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

class SupabaseSessionRepository(private val supabase: SupabaseClient) : SessionRepository {
    override val state: Flow<SessionState> = supabase.auth.sessionStatus.map { status ->
        when (status) {
            SessionStatus.Initializing -> SessionState.Initializing
            is SessionStatus.Authenticated -> SessionState.SignedIn(status.session.user.toAccount())
            // A failed token refresh (e.g. offline) keeps the stored session; Auth retries on its own.
            is SessionStatus.RefreshFailure -> SessionState.SignedIn(supabase.auth.currentUserOrNull().toAccount())
            is SessionStatus.NotAuthenticated -> SessionState.SignedOut
        }
    }

    override suspend fun signOut() {
        try {
            supabase.auth.signOut()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // The server could not be told (offline, or it already refuses this session): drop the session on this device anyway,
            // so a sign-in the server rejects cannot be loaded again on the next visit.
            try {
                supabase.auth.clearSession()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
            }
        }
    }

    override suspend fun deleteAccount() {
        supabase.postgrest.rpc("delete_own_account")
        // The user no longer exists, so a server-side sign-out would fail: just drop the local session.
        supabase.auth.clearSession()
    }
}
