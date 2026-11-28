package app.examelon

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import app.examelon.shared.Skill
import app.examelon.ui.components.ExamelonLogo
import app.examelon.ui.components.ExamelonMark
import app.examelon.listenrepeat.ListenRepeatScreen
import app.examelon.settings.SettingsScreen
import app.examelon.settings.rememberUserSettings
import app.examelon.ui.components.PrimaryButton
import app.examelon.ui.components.QuietAction
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.ExamelonTheme
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.launch

@Composable
fun App() {
    ExamelonTheme {
        Box(Modifier.fillMaxSize().background(Examelon.colors.canvas)) {
            val status by supabase.auth.sessionStatus.collectAsState()
            when (val s = status) {
                SessionStatus.Initializing -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ExamelonMark(Modifier.height(48.dp))
                }
                is SessionStatus.Authenticated -> SignedIn()
                // A failed token refresh (e.g. offline) keeps the stored session; Auth retries on its own.
                is SessionStatus.RefreshFailure -> SignedIn()
                is SessionStatus.NotAuthenticated -> AuthScreen()
            }
        }
    }
}

private enum class Screen { HOME, PRACTICE, SETTINGS }

@Composable
private fun SignedIn() {
    var screen by remember { mutableStateOf(Screen.HOME) }
    // One instance for the whole signed-in session, so a change in Settings is there when practice starts.
    val settings = rememberUserSettings()
    CacheSpaceDialog()
    when (screen) {
        Screen.PRACTICE -> ListenRepeatScreen(settings, onBack = { screen = Screen.HOME })
        Screen.SETTINGS -> SettingsScreen(settings, onBack = { screen = Screen.HOME })
        Screen.HOME -> HomeScreen(onListenRepeat = { screen = Screen.PRACTICE }, onSettings = { screen = Screen.SETTINGS })
    }
}

@Composable
private fun HomeScreen(onListenRepeat: () -> Unit, onSettings: () -> Unit) {
    val scope = rememberCoroutineScope()
    Column(
        modifier = Modifier.safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // TODO: move strings to resources (i18n-ready, decision 3).
        ExamelonLogo(height = 32.dp)
        PrimaryButton("Listen & repeat", onListenRepeat)
        QuietAction("Settings", onSettings)
        QuietAction("Sign out", { scope.launch { runCatching { supabase.auth.signOut() } } })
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
