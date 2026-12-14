
package app.examelon.di

import app.examelon.core.ApiClient
import app.examelon.core.AppConfig
import app.examelon.core.ads.AdHistory
import app.examelon.core.ads.AdManager
import app.examelon.core.ads.AdNetwork
import app.examelon.core.ads.AdPolicy
import app.examelon.core.ads.AppAds
import app.examelon.core.ads.Entitlements
import app.examelon.core.ads.createAdNetwork
import app.examelon.core.ads.currentAdPlatform
import app.examelon.core.storage.KeyValueStore
import app.examelon.data.auth.SupabaseAuthRepository
import app.examelon.data.auth.SupabaseSessionRepository
import app.examelon.data.auth.createSupabase
import app.examelon.data.exercises.ExerciseApi
import app.examelon.data.listening.ListeningApi
import app.examelon.data.listenrepeat.ListenRepeatApi
import app.examelon.data.mock.MockApi
import app.examelon.data.placement.PlacementApi
import app.examelon.data.plan.PlanApi
import app.examelon.data.profile.ProfileApi
import app.examelon.data.progress.ProgressApi
import app.examelon.data.review.ReviewApi
import app.examelon.data.speaking.SpeakingApi
import app.examelon.domain.auth.AuthRepository
import app.examelon.domain.auth.SessionRepository
import app.examelon.domain.billing.NoPurchases
import app.examelon.domain.billing.Purchases
import app.examelon.domain.exercises.ExerciseBackend
import app.examelon.domain.listening.ListeningBackend
import app.examelon.domain.listenrepeat.ListenRepeatBackend
import app.examelon.domain.mock.MockBackend
import app.examelon.domain.placement.PlacementBackend
import app.examelon.domain.plan.PlanBackend
import app.examelon.domain.plan.PlanRepository
import app.examelon.domain.profile.ProfileBackend
import app.examelon.domain.progress.ProgressBackend
import app.examelon.domain.progress.ProgressRepository
import app.examelon.domain.review.ReviewBackend
import app.examelon.domain.settings.SettingsStorage
import app.examelon.domain.speaking.SpeakingBackend
import app.examelon.feature.auth.AuthViewModel
import app.examelon.feature.auth.SessionViewModel
import app.examelon.feature.exercises.ExerciseViewModel
import app.examelon.feature.listening.ListeningViewModel
import app.examelon.feature.listenrepeat.ListenRepeatViewModel
import app.examelon.feature.mocktest.MockViewModel
import app.examelon.feature.placement.PlacementViewModel
import app.examelon.feature.plan.PlanViewModel
import app.examelon.feature.profile.ProfileViewModel
import app.examelon.feature.progress.ProgressViewModel
import app.examelon.feature.review.ReviewViewModel
import app.examelon.feature.settings.SettingsViewModel
import app.examelon.feature.speaking.SpeakingHistoryViewModel
import app.examelon.feature.speaking.SpeakingViewModel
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

    // Ads: the rules are in AppAds (all platforms off), the network is the platform's SDK, a premium plan from the server turns them off.
    val now = { kotlin.time.Clock.System.now().toEpochMilliseconds() }
    single { AdHistory(get(), now) }
    single<PlanBackend> { PlanApi(get()) }
    single<ProfileBackend> { ProfileApi(get()) }
    single<ProgressBackend> { ProgressApi(get()) }
    single { ProgressRepository(get()) }
    single<PlacementBackend> { PlacementApi(get()) }
    single<MockBackend> { MockApi(get()) }
    single<ReviewBackend> { ReviewApi(get()) }
    // Buying Premium: nothing yet, until the payment provider is set up (docs/engineering/payments.md).
    single<Purchases> { NoPurchases }
    single { PlanRepository(get()) }
    single<Entitlements> { ServerEntitlements(get()) }
    single<AdNetwork> { createAdNetwork() }
    single { AdManager(AdPolicy(AppAds, currentAdPlatform, get(), now), get(), get(), get()) }

    viewModel { AuthViewModel(get()) }
    viewModel { SessionViewModel(get()) }
    viewModel { PlanViewModel(get()) }
    viewModel { ProfileViewModel(get()) }
    viewModel { ProgressViewModel(get()) }
    viewModel { PlacementViewModel(get(), now = now) }
    viewModel { params -> MockViewModel(params.get(), get(), now = now) }
    viewModel { (resultId: String) -> ReviewViewModel(resultId, get()) }
    viewModel { SettingsViewModel(get(), get()) }
    viewModel { (exams: List<String>) -> ListeningViewModel(get(), exams) }
    viewModel { SpeakingViewModel(get()) }
    viewModel { params -> ExerciseViewModel(params.get(), get(), now = { kotlin.time.Clock.System.now().toEpochMilliseconds() }) }
    viewModel { SpeakingHistoryViewModel(get()) }
    viewModel { (defaultAccents: Set<String>) -> ListenRepeatViewModel(get(), defaultAccents) }
}
