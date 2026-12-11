package app.examelon.speaking

import app.examelon.ui.components.ErrorScreen
import app.examelon.ui.components.BackAction
import app.examelon.ui.components.LoadingScreen
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.examelon.listenrepeat.Message
import app.examelon.shared.api.SpeakingAttemptSummary
import app.examelon.ui.components.ExCard
import app.examelon.ui.components.ExamTag
import app.examelon.ui.components.QuietAction
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SpeakingHistoryScreen(onBack: () -> Unit) {
    val viewModel = koinViewModel<SpeakingHistoryViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.load() }
    SpeakingHistoryContent(state, onDelete = viewModel::delete, onRetry = viewModel::load, onBack = onBack)
}

@Composable
fun SpeakingHistoryContent(state: SpeakingHistoryState, onDelete: (String) -> Unit, onRetry: () -> Unit, onBack: () -> Unit) {
    val c = Examelon.colors
    if (state.loading) {
        LoadingScreen(onBack)
        return
    }
    if (state.message != null && state.attempts.isEmpty()) {
        ErrorScreen(state.message, onRetry, onBack, title = "We couldn't load your answers")
        return
    }
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.s4, vertical = Space.s4),
            verticalArrangement = Arrangement.spacedBy(Space.s4),
        ) {
            BackAction(onBack)
            Text("My answers", style = Examelon.type.heading1, color = c.ink)
            Text("What you said and how it was scored. Your recordings are never kept. Delete an answer to erase its text.", style = Examelon.type.body, color = c.inkMuted)
            state.message?.let {
                Message(it)
                QuietAction("Try again", onRetry)
            }
            when {
                state.attempts.isEmpty() && state.message == null ->
                    Text("No answers yet. Record one from the Speaking screen and it will appear here.", style = Examelon.type.body, color = c.inkMuted)
                else -> state.attempts.forEach { Attempt(it, onDelete) }
            }
        }
    }
}

@Composable
private fun Attempt(a: SpeakingAttemptSummary, onDelete: (String) -> Unit) {
    val c = Examelon.colors
    ExCard(spacing = Space.s2) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalAlignment = Alignment.CenterVertically) {
            Text(a.title, style = Examelon.type.bodyStrong, color = c.ink, modifier = Modifier.weight(1f))
            ExamTag(a.task.info().title)
        }
        Text((if (a.task.isDrill) "${a.overall} / 100" else "${a.overall} / 100 · estimated ${a.level}") + " · ${a.createdAt.take(10)}", style = Examelon.type.label, color = c.inkMuted)
        if (a.transcript.isNotBlank()) Text("“${a.transcript}”", style = Examelon.type.body, color = c.inkMuted, maxLines = 4)
        QuietAction("Delete", { onDelete(a.id) })
    }
}
