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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.examelon.auth.AuthScreen
import app.examelon.auth.supabase
import app.examelon.shared.Skill
import app.examelon.ui.components.ExamelonLogo
import app.examelon.ui.components.ExamelonMark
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
                is SessionStatus.Authenticated -> HomeScreen(email = s.session.user?.email)
                // A failed token refresh (e.g. offline) keeps the stored session; Auth retries on its own.
                is SessionStatus.RefreshFailure -> HomeScreen(email = supabase.auth.currentUserOrNull()?.email)
                is SessionStatus.NotAuthenticated -> AuthScreen()
            }
        }
    }
}

@Composable
private fun HomeScreen(email: String?) {
    val scope = rememberCoroutineScope()
    Column(
        modifier = Modifier.safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // TODO: move strings to resources (i18n-ready, decision 3).
        val c = Examelon.colors
        ExamelonLogo(height = 32.dp)
        email?.let { Text("Signed in as $it", style = Examelon.type.body, color = c.inkMuted) }
        Skill.entries.forEach { Text(it.name, style = Examelon.type.body, color = c.ink) }
        Box(Modifier.padding(top = 8.dp)) {
            QuietAction("Sign out", { scope.launch { runCatching { supabase.auth.signOut() } } })
        }
    }
}
