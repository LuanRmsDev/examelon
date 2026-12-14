package app.examelon.domain.settings

import app.examelon.core.storage.KeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals

private class MemoryStore(val values: MutableMap<String, String> = mutableMapOf()) : KeyValueStore {
    override fun getString(key: String) = values[key]
    override fun putString(key: String, value: String) { values[key] = value }
    override fun remove(key: String) { values.remove(key) }
}

class SettingsStorageTest {
    @Test
    fun startsWithAmericanAndBritish() = assertEquals(setOf("United States", "England"), SettingsStorage(MemoryStore()).accents())

    @Test
    fun choicesSurviveARestart() {
        val store = MemoryStore()
        SettingsStorage(store).saveAccents(setOf("Scotland"))
        assertEquals(setOf("Scotland"), SettingsStorage(store).accents())
    }

    @Test
    fun choosingAllAccentsIsRememberedAndNotMistakenForNeverChoosing() {
        val store = MemoryStore()
        SettingsStorage(store).saveAccents(emptySet())
        assertEquals(emptySet(), SettingsStorage(store).accents())
    }

    @Test
    fun aDamagedSavedValueIsIgnored() =
        assertEquals(SettingsStorage.RECOMMENDED_ACCENTS, SettingsStorage(MemoryStore(mutableMapOf("settings.default_accents" to "{oops"))).accents())

    @Test
    fun themeFollowsTheDeviceUntilChosenAndThenSticks() {
        val store = MemoryStore()
        assertEquals(ThemeMode.System, SettingsStorage(store).theme())
        SettingsStorage(store).saveTheme(ThemeMode.Dark)
        assertEquals(ThemeMode.Dark, SettingsStorage(store).theme())
    }
}
