package app.examelon.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.examelon.storage.KeyValueStore
import app.examelon.storage.rememberKeyValueStore
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** What the learner chose in Settings. Saved on the device as soon as it changes. */
class UserSettings(private val store: KeyValueStore) {
    /**
     * Accents a practice session starts with. Until the learner chooses, American and British English
     * ([RECOMMENDED_ACCENTS]). An empty set that they saved on purpose means "all accents".
     */
    var defaultAccents by mutableStateOf(load())
        private set

    fun toggleAccent(name: String) = save(if (name in defaultAccents) defaultAccents - name else defaultAccents + name)

    fun clearAccents() = save(emptySet())

    fun useRecommended() = save(RECOMMENDED_ACCENTS)

    private fun save(accents: Set<String>) {
        defaultAccents = accents
        store.putString(KEY, json.encodeToString(serializer, accents.sorted()))
    }

    private fun load(): Set<String> =
        store.getString(KEY)?.let { runCatching { json.decodeFromString(serializer, it).toSet() }.getOrNull() } ?: RECOMMENDED_ACCENTS

    companion object {
        /** American and British English, as the catalog names them. */
        val RECOMMENDED_ACCENTS = setOf("United States", "England")

        private const val KEY = "settings.default_accents"
        private val json = Json
        private val serializer = ListSerializer(String.serializer())
    }
}

@Composable
fun rememberUserSettings(): UserSettings {
    val store = rememberKeyValueStore()
    return remember(store) { UserSettings(store) }
}
