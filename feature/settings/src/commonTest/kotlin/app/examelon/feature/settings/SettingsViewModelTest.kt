package app.examelon.feature.settings

import app.examelon.core.ApiException
import app.examelon.core.storage.KeyValueStore
import app.examelon.domain.listenrepeat.ListenRepeatBackend
import app.examelon.domain.settings.SettingsStorage
import app.examelon.domain.settings.ThemeMode
import app.examelon.shared.api.AccentOption
import app.examelon.shared.api.AttemptResponse
import app.examelon.shared.api.ClipLength
import app.examelon.shared.api.ClipListResponse
import app.examelon.shared.api.ClipSummary
import app.examelon.shared.api.FilterOptions
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private class Memory(val values: MutableMap<String, String> = mutableMapOf()) : KeyValueStore {
        override fun getString(key: String) = values[key]
        override fun putString(key: String, value: String) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
    }

    private class Backend : ListenRepeatBackend {
        var fails = false
        var calls = 0
        override fun audioUrl(clip: ClipSummary) = ""
        override suspend fun filterOptions(): FilterOptions {
            calls++
            if (fails) throw ApiException("offline")
            return FilterOptions(listOf(AccentOption("England", 3), AccentOption("Ireland", 1)), emptyList())
        }
        override suspend fun clips(accents: Set<String>, lengths: Set<ClipLength>, seed: Long?, offset: Int, limit: Int): ClipListResponse = error("unused")
        override suspend fun attempt(clipId: String, wav: ByteArray): AttemptResponse = error("unused")
    }

    @Test
    fun startsFromWhatIsSavedOnTheDevice() {
        val store = Memory()
        SettingsStorage(store).saveTheme(ThemeMode.Dark)
        SettingsStorage(store).saveAccents(setOf("Ireland"))
        val state = SettingsViewModel(SettingsStorage(store), Backend()).state.value
        assertEquals(ThemeMode.Dark, state.themeMode)
        assertEquals(setOf("Ireland"), state.defaultAccents)
    }

    @Test
    fun everyChangeIsShownAndSavedAtOnce() {
        val store = Memory()
        val vm = SettingsViewModel(SettingsStorage(store), Backend())
        vm.onIntent(SettingsIntent.ChooseTheme(ThemeMode.Light))
        vm.onIntent(SettingsIntent.ClearAccents)
        vm.onIntent(SettingsIntent.ToggleAccent("Scotland"))
        vm.onIntent(SettingsIntent.ToggleAccent("Ireland"))
        vm.onIntent(SettingsIntent.ToggleAccent("Scotland"))
        assertEquals(ThemeMode.Light, vm.state.value.themeMode)
        assertEquals(setOf("Ireland"), vm.state.value.defaultAccents)
        assertEquals(setOf("Ireland"), SettingsStorage(store).accents(), "a restart sees the same")
        vm.onIntent(SettingsIntent.UseRecommended)
        assertEquals(SettingsStorage.RECOMMENDED_ACCENTS, vm.state.value.defaultAccents)
    }

    @Test
    fun theAccentListLoadsOnceAndAFailureCanBeRetriedByOpeningAgain() = runTest(dispatcher) {
        val backend = Backend().also { it.fails = true }
        val vm = SettingsViewModel(SettingsStorage(Memory()), backend)
        vm.onIntent(SettingsIntent.Open); runCurrent()
        assertTrue(vm.state.value.optionsFailed)
        backend.fails = false
        vm.onIntent(SettingsIntent.Open); runCurrent()
        assertEquals(listOf("England", "Ireland"), assertNotNull(vm.state.value.accentOptions).map { it.name })
        assertTrue(!vm.state.value.optionsFailed)
        vm.onIntent(SettingsIntent.Open); runCurrent() // a rotation
        assertEquals(2, backend.calls)
    }
}
