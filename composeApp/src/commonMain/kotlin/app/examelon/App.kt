package app.examelon

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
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

@Composable
private fun SignedIn() {
    var practicing by remember { mutableStateOf(false) }
    if (practicing) ListenRepeatScreen(onBack = { practicing = false })
    else HomeScreen(onListenRepeat = { practicing = true })
}

@Composable
private fun HomeScreen(onListenRepeat: () -> Unit) {
    val scope = rememberCoroutineScope()
    Column(
        modifier = Modifier.safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // TODO: move strings to resources (i18n-ready, decision 3).
        ExamelonLogo(height = 32.dp)
        PrimaryButton("Listen & repeat", onListenRepeat)
        QuietAction("Sign out", { scope.launch { runCatching { supabase.auth.signOut() } } })
    }
}
