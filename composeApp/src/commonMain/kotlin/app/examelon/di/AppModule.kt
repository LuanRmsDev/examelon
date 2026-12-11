package app.examelon.di

import app.examelon.AppConfig
import app.examelon.auth.AuthRepository
import app.examelon.auth.AuthViewModel
import app.examelon.auth.SessionRepository
import app.examelon.auth.SessionViewModel
import app.examelon.auth.SupabaseAuthRepository
import app.examelon.auth.SupabaseSessionRepository
import app.examelon.auth.createSupabase
import app.examelon.core.ApiClient
import app.examelon.listening.ListeningApi
import app.examelon.listening.ListeningBackend
import app.examelon.listening.ListeningViewModel
import app.examelon.listenrepeat.ListenRepeatApi
import app.examelon.listenrepeat.ListenRepeatBackend
import app.examelon.listenrepeat.ListenRepeatViewModel
import app.examelon.settings.SettingsStorage
import app.examelon.exercises.ExerciseApi
import app.examelon.exercises.ExerciseBackend
import app.examelon.exercises.ExerciseViewModel
import app.examelon.speaking.SpeakingApi
import app.examelon.speaking.SpeakingBackend
import app.examelon.speaking.SpeakingHistoryViewModel
import app.examelon.speaking.SpeakingViewModel
import app.examelon.settings.SettingsViewModel
import app.examelon.storage.KeyValueStore
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * Everything the app builds, in one place (composeApp/CLAUDE.md, "Dependency injection"). The platform's [store] is the
 * one thing the common code cannot create, so the caller hands it in.
 */
fun appModule(store: KeyValueStore) = module {
    single { store }
    single<SupabaseClient> { createSupabase() }

    // One HTTP client for the whole app; the token is added in ApiClient only.
    single { ApiClient(AppConfig.apiBaseUrl, accessToken = { get<SupabaseClient>().auth.currentAccessTokenOrNull() }) }

    single<AuthRepository> { SupabaseAuthRepository(get()) }
    single<SessionRepository> { SupabaseSessionRepository(get()) }
    single<ListeningBackend> { ListeningApi(get()) }
    single<ListenRepeatBackend> { ListenRepeatApi(get(), get()) }
    single<SpeakingBackend> { SpeakingApi(get()) }
    single<ExerciseBackend> { ExerciseApi(get()) }
    single { SettingsStorage(get()) }

    viewModel { AuthViewModel(get()) }
    viewModel { SessionViewModel(get()) }
    viewModel { SettingsViewModel(get(), get()) }
    viewModel { (exams: List<String>) -> ListeningViewModel(get(), exams) }
    viewModel { SpeakingViewModel(get()) }
    viewModel { params -> ExerciseViewModel(params.get(), get(), now = { kotlin.time.Clock.System.now().toEpochMilliseconds() }) }
    viewModel { SpeakingHistoryViewModel(get()) }
    viewModel { (defaultAccents: Set<String>) -> ListenRepeatViewModel(get(), defaultAccents) }
}
