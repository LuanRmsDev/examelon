package app.examelon

import app.examelon.auth.AuthRepository
import app.examelon.auth.SupabaseAuthRepository
import app.examelon.listening.ListeningApi
import app.examelon.listening.ListeningBackend
import app.examelon.listenrepeat.ListenRepeatApi
import app.examelon.listenrepeat.ListenRepeatBackend
import app.examelon.storage.KeyValueStore

/**
 * What the screens' ViewModels are built from. One place that creates the app's services, so a screen never builds its
 * own (see composeApp/CLAUDE.md, "Dependency injection"). Replace with Koin modules when Koin is added.
 */
object AppContainer {
    val authRepository: AuthRepository by lazy { SupabaseAuthRepository() }
    val listeningBackend: ListeningBackend by lazy { ListeningApi() }

    private var listenRepeat: ListenRepeatBackend? = null

    /** One backend (and one HTTP client) for Listen & repeat and Settings. The store is the platform's, so the caller passes it. */
    fun listenRepeatBackend(store: KeyValueStore): ListenRepeatBackend = listenRepeat ?: ListenRepeatApi(store).also { listenRepeat = it }
}
