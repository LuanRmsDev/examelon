package app.examelon

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import app.examelon.audio.rememberAudioCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.examelon.auth.AuthScreen
import app.examelon.auth.supabase
import app.examelon.ui.components.ExamelonMark
import app.examelon.listenrepeat.ListenRepeatScreen
import app.examelon.listening.ListeningScreen
import app.examelon.listening.listeningExamCodes
import app.examelon.ui.components.SkillKind
import app.examelon.settings.SettingsScreen
import app.examelon.settings.ThemeMode
import app.examelon.settings.SettingsIntent
import app.examelon.settings.SettingsState
import app.examelon.settings.SettingsStorage
import app.examelon.settings.SettingsViewModel
import app.examelon.storage.rememberKeyValueStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.examelon.auth.currentAccount
import app.examelon.auth.deleteOwnAccount
import app.examelon.screens.AppShell
import app.examelon.screens.Goal
import app.examelon.screens.HomeScreen
import app.examelon.screens.LISTEN_AND_SPEAK
import app.examelon.screens.PracticeScreen
import app.examelon.screens.ProfileScreen
import app.examelon.screens.TestsScreen
import app.examelon.screens.YourDetails
import app.examelon.screens.greetingFor
import app.examelon.ui.components.Tab
import androidx.compose.foundation.isSystemInDarkTheme
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.ExamelonTheme
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.launch

@Composable
fun App() {
    // One instance for the whole app, so Appearance applies to sign-in too and a change in Settings is there when practice starts.
    val store = rememberKeyValueStore()
    val settingsModel = viewModel { SettingsViewModel(SettingsStorage(store), AppContainer.listenRepeatBackend(store)) }
    val settings by settingsModel.state.collectAsStateWithLifecycle()
    val dark = when (settings.themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    ExamelonTheme(darkTheme = dark) {
        Box(Modifier.fillMaxSize().background(Examelon.colors.canvas)) {
            val status by supabase.auth.sessionStatus.collectAsState()
            when (val s = status) {
                SessionStatus.Initializing -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ExamelonMark(Modifier.height(48.dp))
                }
                is SessionStatus.Authenticated -> SignedIn(settings, settingsModel::onIntent)
                // A failed token refresh (e.g. offline) keeps the stored session; Auth retries on its own.
                is SessionStatus.RefreshFailure -> SignedIn(settings, settingsModel::onIntent)
                is SessionStatus.NotAuthenticated -> AuthScreen()
            }
        }
    }
}

/** Full-screen flows that sit on top of the tabs and return to them. */
private enum class Flow { LISTEN_REPEAT, PRACTICE_SETTINGS }

@Composable
private fun SignedIn(settings: SettingsState, onSettings: (SettingsIntent) -> Unit) {
    var tab by remember { mutableStateOf(Tab.Home) }
    var flow by remember { mutableStateOf<Flow?>(null) }
    // Listening tests: which exams to list (empty: all) and the screen's title. Null when closed.
    var listening by remember { mutableStateOf<Pair<List<String>, String>?>(null) }
    // Things the design doesn't give a next screen yet (see design-spec "Open items"): say so instead of doing nothing.
    var unavailable by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val account = remember { currentAccount() }
    CacheSpaceDialog()
    unavailable?.let { name ->
        AlertDialog(
            onDismissRequest = { unavailable = null },
            title = { Text("Coming soon") },
            text = { Text("$name isn’t ready yet.") },
            confirmButton = { TextButton({ unavailable = null }) { Text("OK") } },
        )
    }

    listening?.let { (exams, title) ->
        ListeningScreen(exams, title, onBack = { listening = null })
        return
    }
    when (flow) {
        Flow.LISTEN_REPEAT -> ListenRepeatScreen(settings.defaultAccents, onBack = { flow = null })
        Flow.PRACTICE_SETTINGS -> SettingsScreen(settings, onSettings, onBack = { flow = null })
        null -> AppShell(selected = tab, onSelect = { tab = it }) {
            when (tab) {
                Tab.Home -> {
                    val hour = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).hour }
                    HomeScreen(
                        greeting = greetingFor(hour, account.firstName),
                        placement = null, // No placement test yet, so Home shows the new-user state.
                        goal = Goal(),
                        onStartPlacement = { unavailable = "The placement test" },
                        onOpenTests = { tab = Tab.Tests },
                        onOpenPractice = { tab = Tab.Practice },
                        onPracticeSkill = {
                            if (it == SkillKind.Listening) listening = emptyList<String>() to "Listening"
                            else unavailable = "Practice for ${it.label.lowercase()}"
                        },
                    )
                }
                Tab.Tests -> TestsScreen(targetExam = null, onOpenExam = { name ->
                    val codes = listeningExamCodes(name)
                    if (codes != null) listening = codes to "$name · Listening" else unavailable = "The $name mock test"
                })
                Tab.Practice -> PracticeScreen(onOpen = {
                    when (it.id) {
                        LISTEN_AND_SPEAK -> flow = Flow.LISTEN_REPEAT
                        SkillKind.Listening.name -> listening = emptyList<String>() to "Listening"
                        else -> unavailable = "${it.name} practice"
                    }
                })
                Tab.Profile -> ProfileScreen(
                    account = account,
                    details = YourDetails(),
                    themeMode = settings.themeMode,
                    onThemeChange = { onSettings(SettingsIntent.ChooseTheme(it)) },
                    onOpenPracticeSettings = { flow = Flow.PRACTICE_SETTINGS },
                    onOpenLegal = { unavailable = it },
                    onLogOut = { scope.launch { runCatching { supabase.auth.signOut() } } },
                    onDeleteAccount = ::deleteOwnAccount,
                )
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
            Text(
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
