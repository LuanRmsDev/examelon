package app.examelon.feature.auth

import app.examelon.domain.auth.SessionRepository
import app.examelon.domain.auth.SessionState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Who is signed in. MVVM rather than MVI (composeApp/CLAUDE.md, "When MVVM is allowed instead"): one stream of state and
 * two independent actions, no multi-step flow.
 */
class SessionViewModel(private val sessions: SessionRepository) : ViewModel() {
    val state: StateFlow<SessionState> =
        sessions.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionState.Initializing)

    fun signOut() {
        viewModelScope.launch { sessions.signOut() }
    }

    /** Suspends so the delete dialog can show its own progress and error; it runs in the dialog's scope. */
    suspend fun deleteAccount() = sessions.deleteAccount()
}
