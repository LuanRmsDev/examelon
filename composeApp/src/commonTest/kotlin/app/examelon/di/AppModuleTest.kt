package app.examelon.di

import app.examelon.core.ApiClient
import app.examelon.listening.ListeningBackend
import app.examelon.listenrepeat.ListenRepeatBackend
import app.examelon.settings.SettingsStorage
import app.examelon.speaking.SpeakingBackend
import app.examelon.storage.KeyValueStore
import org.koin.dsl.koinApplication
import kotlin.test.Test
import kotlin.test.assertSame

/** The module is the app's wiring: a missing or misspelled binding shows up here, not on a user's phone. */
class AppModuleTest {
    // Not resolved here: the Supabase client (and what is built on it) needs the platform's session storage, which a plain JVM test lacks.
    private class Memory : KeyValueStore {
        private val values = mutableMapOf<String, String>()
        override fun getString(key: String) = values[key]
        override fun putString(key: String, value: String) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
    }

    @Test
    fun everyBindingResolvesAndTheHttpClientIsShared() {
        val koin = koinApplication { modules(appModule(Memory())) }.koin
        koin.get<ListeningBackend>()
        koin.get<ListenRepeatBackend>()
        koin.get<SpeakingBackend>()
        koin.get<SettingsStorage>()
        assertSame(koin.get<ApiClient>(), koin.get<ApiClient>())
    }
}
