package app.examelon.settings

import app.examelon.storage.KeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals

private class MemoryStore(val values: MutableMap<String, String> = mutableMapOf()) : KeyValueStore {
    override fun getString(key: String) = values[key]
    override fun putString(key: String, value: String) { values[key] = value }
    override fun remove(key: String) { values.remove(key) }
}

class UserSettingsTest {
    @Test
    fun startsWithAmericanAndBritish() = assertEquals(setOf("United States", "England"), UserSettings(MemoryStore()).defaultAccents)

    @Test
    fun choicesSurviveARestart() {
        val store = MemoryStore()
        UserSettings(store).apply { clearAccents(); toggleAccent("Ireland"); toggleAccent("Scotland"); toggleAccent("Ireland") }
        assertEquals(setOf("Scotland"), UserSettings(store).defaultAccents)
    }

    @Test
    fun choosingAllAccentsIsRememberedAndNotMistakenForNeverChoosing() {
        val store = MemoryStore()
        UserSettings(store).clearAccents()
        assertEquals(emptySet(), UserSettings(store).defaultAccents)
        UserSettings(store).useRecommended()
        assertEquals(UserSettings.RECOMMENDED_ACCENTS, UserSettings(store).defaultAccents)
    }

    @Test
    fun aDamagedSavedValueIsIgnored() =
        assertEquals(UserSettings.RECOMMENDED_ACCENTS, UserSettings(MemoryStore(mutableMapOf("settings.default_accents" to "{oops"))).defaultAccents)

    @Test
    fun themeFollowsTheDeviceUntilChosenAndThenSticks() {
        val store = MemoryStore()
        assertEquals(ThemeMode.System, UserSettings(store).themeMode)
        UserSettings(store).chooseTheme(ThemeMode.Dark)
        assertEquals(ThemeMode.Dark, UserSettings(store).themeMode)
    }
}
