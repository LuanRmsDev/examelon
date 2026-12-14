package app.examelon.domain.settings

import app.examelon.core.storage.KeyValueStore
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** The Appearance setting: follow the device, or force light or dark. */
enum class ThemeMode(val label: String) { System("System"), Light("Light"), Dark("Dark") }

/** What the learner chose in Settings, kept on the device. Plain reads and writes: the state lives in [SettingsViewModel]. */
class SettingsStorage(private val store: KeyValueStore) {
    /** System, until the learner chooses. */
    fun theme(): ThemeMode = ThemeMode.entries.firstOrNull { it.name == store.getString(THEME_KEY) } ?: ThemeMode.System

    fun saveTheme(mode: ThemeMode) = store.putString(THEME_KEY, mode.name)

    /**
     * Accents a practice session starts with. Until the learner chooses, American and British English
     * ([RECOMMENDED_ACCENTS]). An empty set that they saved on purpose means "all accents".
     */
    fun accents(): Set<String> =
        store.getString(ACCENTS_KEY)?.let { runCatching { json.decodeFromString(serializer, it).toSet() }.getOrNull() } ?: RECOMMENDED_ACCENTS

    fun saveAccents(accents: Set<String>) = store.putString(ACCENTS_KEY, json.encodeToString(serializer, accents.sorted()))

    companion object {
        /** American and British English, as the catalog names them. */
        val RECOMMENDED_ACCENTS = setOf("United States", "England")

        private const val THEME_KEY = "settings.theme"
        private const val ACCENTS_KEY = "settings.default_accents"
        private val json = Json
        private val serializer = ListSerializer(String.serializer())
    }
}
