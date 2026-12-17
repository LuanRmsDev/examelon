
package app.examelon

import app.examelon.ui.components.DialogText
import app.examelon.core.audio.rememberAudioCache
import app.examelon.domain.auth.SessionState
import app.examelon.domain.billing.Purchases
import app.examelon.domain.settings.ThemeMode
import app.examelon.feature.auth.AuthScreen
import app.examelon.feature.auth.SessionViewModel
import app.examelon.feature.plan.PlanIntent
import app.examelon.feature.plan.PlanViewModel
import app.examelon.feature.profile.OnboardingScreen
import app.examelon.feature.profile.ProfileIntent
import app.examelon.feature.profile.ProfileViewModel
import app.examelon.feature.progress.ProgressIntent
import app.examelon.feature.progress.ProgressViewModel
import app.examelon.feature.settings.SettingsViewModel
import app.examelon.navigation.SignedInActions
import app.examelon.navigation.SignedInNavHost
import app.examelon.navigation.resetBrowserAddress
import app.examelon.navigation.rememberAppUriHandler
import app.examelon.ui.components.ErrorScreen
import app.examelon.ui.components.ExamelonMark
import app.examelon.ui.components.LoadingScreen
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.ExamelonTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun App() {
    // One instance for the whole app, so Appearance applies to sign-in too and a change in Settings is there when practice starts.
    val settingsModel = koinViewModel<SettingsViewModel>()
    val session = koinViewModel<SessionViewModel>()
    val planModel = koinViewModel<PlanViewModel>()
    val progressModel = koinViewModel<ProgressViewModel>()
    val profileModel = koinViewModel<ProfileViewModel>()
    val purchases = koinInject<Purchases>()
    val settings by settingsModel.state.collectAsStateWithLifecycle()
    val sessionState by session.state.collectAsStateWithLifecycle()
    val plan by planModel.state.collectAsStateWithLifecycle()
    val progress by progressModel.state.collectAsStateWithLifecycle()
    val profile by profileModel.state.collectAsStateWithLifecycle()
    // The plan belongs to whoever is signed in: ask when someone signs in, forget it when they sign out.
    val signedIn = sessionState is SessionState.SignedIn
    LaunchedEffect(signedIn) {
        planModel.onIntent(if (signedIn) PlanIntent.Load else PlanIntent.Clear)
        progressModel.onIntent(if (signedIn) ProgressIntent.Load else ProgressIntent.Clear)
        profileModel.onIntent(if (signedIn) ProfileIntent.Load else ProfileIntent.Clear)
    }
    // A sign-in the server no longer accepts (the session ended, or the account was deleted elsewhere) cannot be retried: sign out.
    LaunchedEffect(profile.sessionEnded) { if (profile.sessionEnded) session.signOut() }
    // Signing out (or deleting the account) forgets the screen the address bar names, so the next sign-in starts at Home.
    var wasSignedIn by remember { mutableStateOf(false) }
    LaunchedEffect(signedIn) {
        if (wasSignedIn && !signedIn) resetBrowserAddress()
        wasSignedIn = signedIn
    }
    val dark = when (settings.themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    CompositionLocalProvider(LocalUriHandler provides rememberAppUriHandler()) {
        ExamelonTheme(darkTheme = dark) {
            Box(Modifier.fillMaxSize().background(Examelon.colors.canvas)) {
                when (val s = sessionState) {
                    SessionState.Initializing -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ExamelonMark(Modifier.height(48.dp))
                    }
                    is SessionState.SignedIn -> {
                        CacheSpaceDialog()
                        // Until the learner has answered the questions about themselves, nothing else is shown.
                        when {
                            profile.profile == null && profile.failed ->
                                ErrorScreen(
                                    "We could not load your account. ${profile.failure ?: "Check your connection and try again."}",
                                    onRetry = { profileModel.onIntent(ProfileIntent.Load) }, onBack = null,
                                    // Never a dead end: signing out leads back to the sign-in screen.
                                    secondaryLabel = "Sign out", onSecondary = session::signOut,
                                )
                            profile.profile == null -> LoadingScreen(onBack = null)
                            profile.needsOnboarding ->
                                OnboardingScreen(initial = null, saving = profile.saving, error = profile.saveError, onSave = { profileModel.onIntent(ProfileIntent.Save(it)) })
                            else -> SignedInNavHost(
                                signedInAccount = s.account,
                                settings = settings,
                                plan = plan,
                                progress = progress,
                                profile = profile,
                                actions = SignedInActions(
                                    onSettings = settingsModel::onIntent,
                                    onLogOut = session::signOut,
                                    onDeleteAccount = session::deleteAccount,
                                    purchases = purchases,
                                    onRetryPlan = { planModel.onIntent(PlanIntent.Load) },
                                    onSaveProfile = { profileModel.onIntent(ProfileIntent.Save(it)) },
                                    onRefreshAccount = {
                                        planModel.onIntent(PlanIntent.Load)
                                        progressModel.onIntent(ProgressIntent.Load)
                                    },
                                ),
                            )
                        }
                    }
                    SessionState.SignedOut -> AuthScreen()
                }
            }
        }
    }
}

/**
 * Downloaded clips are what keeps the app from asking the server again and again, so nothing is deleted without
 * the learner's say-so. This appears only when the storage set aside for them is full.
 */
@Composable
private fun CacheSpaceDialog() {
    val cache = rememberAudioCache()
    val scope = rememberCoroutineScope()
    var size by remember { mutableStateOf(0L) }
    if (!cache.needsSpace) return
    LaunchedEffect(Unit) { size = cache.sizeBytes() }
    AlertDialog(
        onDismissRequest = cache::notNow,
        title = { Text("Make room for more clips?") },
        text = {
            DialogText(
                "Examelon keeps the clips you listen to on this device${if (size > 0) " (${size / 1_000_000} MB so far)" else ""}, " +
                    "so they play instantly and use no mobile data. That space is now full. " +
                    "May we delete the saved clips to make room? They will download again when you need them. " +
                    "If you say not now, clips still play, but they use data each time.",
            )
        },
        confirmButton = { TextButton({ scope.launch { cache.freeSpace() } }) { Text("Delete and continue") } },
        dismissButton = { TextButton(cache::notNow) { Text("Not now") } },
    )
}
