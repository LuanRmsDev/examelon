package app.examelon.feature.settings

import app.examelon.domain.settings.SettingsStorage
import app.examelon.domain.settings.ThemeMode
import app.examelon.shared.api.AccentOption

/** Everything Settings and the app's theme draw from. */
data class SettingsState(
    val themeMode: ThemeMode = ThemeMode.System,
    val defaultAccents: Set<String> = SettingsStorage.RECOMMENDED_ACCENTS,
    /** The accents the catalog has. Null until loaded. */
    val accentOptions: List<AccentOption>? = null,
    val optionsFailed: Boolean = false,
)

sealed interface SettingsIntent {
    /** Settings opened: load the accent list unless it is there. */
    data object Open : SettingsIntent
    data class ChooseTheme(val mode: ThemeMode) : SettingsIntent
    data class ToggleAccent(val name: String) : SettingsIntent
    data object UseRecommended : SettingsIntent
    data object ClearAccents : SettingsIntent
}
