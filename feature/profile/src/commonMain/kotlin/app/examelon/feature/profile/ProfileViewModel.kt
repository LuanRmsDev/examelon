package app.examelon.feature.profile

import app.examelon.core.ApiException
import app.examelon.domain.profile.ProfileBackend
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The learner's answers about themselves, one instance for the whole app. */
class ProfileViewModel(private val backend: ProfileBackend) : ViewModel() {
    private val _state = MutableStateFlow(ProfileState())
    val state: StateFlow<ProfileState> = _state.asStateFlow()

    private var job: Job? = null

    fun onIntent(intent: ProfileIntent) {
        when (intent) {
            ProfileIntent.Load -> load()
            ProfileIntent.Clear -> {
                job?.cancel()
                _state.value = ProfileState()
            }
            is ProfileIntent.Save -> save(intent)
        }
    }

    private fun load() {
        if (job?.isActive == true) return
        _state.update { it.copy(loading = true, failed = false) }
        job = viewModelScope.launch {
            try {
                _state.value = ProfileState(profile = backend.profile())
            } catch (e: ApiException) {
                // Keep what we knew; with nothing known the app shows "Try again", with the reason.
                _state.update { it.copy(loading = false, failed = it.profile == null, failure = e.message, sessionEnded = e.sessionEnded) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, failed = it.profile == null, failure = "Something unexpected happened.") }
            }
        }
    }

    private fun save(intent: ProfileIntent.Save) {
        if (_state.value.saving) return
        _state.update { it.copy(saving = true, saveError = null) }
        job = viewModelScope.launch {
            try {
                _state.value = ProfileState(profile = backend.save(intent.request))
            } catch (e: ApiException) {
                _state.update { it.copy(saving = false, saveError = e.message) }
            }
        }
    }
}
