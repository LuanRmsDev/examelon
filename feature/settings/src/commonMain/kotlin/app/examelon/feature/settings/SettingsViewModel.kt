package app.examelon.feature.settings

import app.examelon.core.ApiException
import app.examelon.domain.listenrepeat.ListenRepeatBackend
import app.examelon.domain.settings.SettingsStorage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The learner's settings. One instance for the whole app, so Appearance applies to sign-in too and a change made in
 * Settings is there when practice starts. Every change is saved on the device as soon as it is made.
 */
class SettingsViewModel(
    private val storage: SettingsStorage,
    private val backend: ListenRepeatBackend,
) : ViewModel() {
    private val _state = MutableStateFlow(SettingsState(themeMode = storage.theme(), defaultAccents = storage.accents()))
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    private var loading: Job? = null

    fun onIntent(intent: SettingsIntent) {
        when (intent) {
            SettingsIntent.Open -> loadOptions()
            is SettingsIntent.ChooseTheme -> {
                storage.saveTheme(intent.mode)
                _state.update { it.copy(themeMode = intent.mode) }
            }
            is SettingsIntent.ToggleAccent -> saveAccents(_state.value.defaultAccents.let { if (intent.name in it) it - intent.name else it + intent.name })
            SettingsIntent.UseRecommended -> saveAccents(SettingsStorage.RECOMMENDED_ACCENTS)
            SettingsIntent.ClearAccents -> saveAccents(emptySet())
        }
    }

    private fun saveAccents(accents: Set<String>) {
        storage.saveAccents(accents)
        _state.update { it.copy(defaultAccents = accents) }
    }

    private fun loadOptions() {
        if (_state.value.accentOptions != null || loading?.isActive == true) return
        _state.update { it.copy(optionsFailed = false) }
        loading = viewModelScope.launch {
            try {
                val options = backend.filterOptions().accents
                _state.update { it.copy(accentOptions = options) }
            } catch (e: ApiException) {
                _state.update { it.copy(optionsFailed = true) }
            }
        }
    }
}
