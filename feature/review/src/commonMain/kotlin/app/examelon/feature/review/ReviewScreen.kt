package app.examelon.feature.review

import app.examelon.core.audio.rememberAudioPlayer
import app.examelon.shared.api.SpeakingReview
import app.examelon.shared.api.WordStatus
import app.examelon.ui.components.ErrorScreen
import app.examelon.ui.components.ExButton
import app.examelon.ui.components.ExCard
import app.examelon.ui.components.FeatureScaffold
import app.examelon.ui.components.PageWidth
import app.examelon.ui.components.SidePanelPage
import app.examelon.ui.components.LoadingScreen
import app.examelon.ui.components.QuietAction
import app.examelon.ui.components.SkillChip
import app.examelon.ui.components.dateOf
import app.examelon.ui.components.skillKindOf
import app.examelon.ui.exercise.Review
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** A finished test, question by question: what was asked, what was answered, and the right answer. */
@Composable
fun ReviewScreen(resultId: String, onBack: () -> Unit) {
    val viewModel = koinViewModel<ReviewViewModel>(key = resultId) { parametersOf(resultId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.onIntent(ReviewIntent.Load) }
    val player = rememberAudioPlayer()
    DisposableEffect(player) { onDispose { player.stop() } }
    ReviewContent(state, viewModel::onIntent, onBack, onPlay = { player.play(it) })
}

@Composable
fun ReviewContent(state: ReviewState, onIntent: (ReviewIntent) -> Unit, onBack: () -> Unit, onPlay: (String) -> Unit = {}) {
    val review = state.review
    when {
        state.error != null && review == null -> {
            ErrorScreen(state.error, onRetry = { onIntent(ReviewIntent.Load) }, onBack = onBack, title = "We couldn't open this test")
            return
        }
        review == null -> {
            LoadingScreen(onBack)
            return
        }
    }
    val c = Examelon.colors
    FeatureScaffold(title = "Your test", subtitle = "${if (review.kind == "placement") "Placement test" else "Mock test"} · ${dateOf(review.takenAt)}", onBack = onBack, maxWidth = PageWidth.Wide) {
        // The summary stays on the left of a wide window; the questions run down the right.
        SidePanelPage(side = {
            ExCard(spacing = Space.s2) {
                Text("${state.correctCount} of ${review.questions.size} right", style = Examelon.type.heading2, color = c.ink)
                state.bySkill.forEach { (skill, right, all) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(skillKindOf(skill)?.label ?: skill.replaceFirstChar { it.uppercase() }, style = Examelon.type.bodyStrong, color = c.ink)
                        Text("$right of $all", style = Examelon.type.body, color = c.inkMuted)
                    }
                }
                Text("An estimate from one test, not an official score.", style = Examelon.type.caption, color = c.inkMuted)
            }
            ExButton(if (state.onlyMistakes) "Show every question" else "Show only what was not right", { onIntent(ReviewIntent.ToggleMistakes) }, Modifier.fillMaxWidth())
        }) {
            if (state.shown.isEmpty()) Text("Everything was right. Well done!", style = Examelon.type.body, color = c.inkMuted)
            var lastPassage: String? = null
            state.shown.forEach { (number, q) ->
                q.skill.let { skillKindOf(it) }?.let { Row { SkillChip(it) } }
                // A reading text is shown once for the questions that follow it.
                q.passage?.takeIf { it != lastPassage }?.let { ExCard { Text(it, style = Examelon.type.body, color = c.ink) } }
                lastPassage = q.passage
                val speaking = q.speaking
                val item = q.item
                val review = q.review
                when {
                    speaking != null -> SpeakingCard(number, speaking, q.earned, onPlay)
                    item != null && review != null -> {
                        item.audioUrl?.let { url -> QuietAction("Listen to the recording", { onPlay(url) }) }
                        Review(number, item, review)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeakingCard(number: Int, s: SpeakingReview, earned: Double, onPlay: (String) -> Unit) {
    val c = Examelon.colors
    val label = when {
        !s.recorded -> "Not answered"
        earned >= 0.75 -> "Well said"
        earned >= 0.5 -> "Almost"
        else -> "Not quite"
    }
    if (s.kind != null && s.kind != "repeat") return SpokenAnswerCard(number, s, label, earned)
    ExCard(spacing = Space.s3) {
        Text(label, style = Examelon.type.label, color = if (s.recorded && earned >= 0.75) c.success else c.danger)
        Text("$number. ${s.title ?: "Say the sentence back"}", style = Examelon.type.heading3, color = c.ink)
        Text("The sentence", style = Examelon.type.label, color = c.inkMuted)
        Text(s.referenceText, style = Examelon.type.body, color = c.ink)
        s.audioUrl?.let { url -> QuietAction("Listen again", { onPlay(url) }) }
        if (s.recorded) {
            Text("What we heard", style = Examelon.type.label, color = c.inkMuted)
            Text(s.transcript?.ifBlank { null } ?: "Nothing we could make out", style = Examelon.type.body, color = c.ink)
            Text("Word by word", style = Examelon.type.label, color = c.inkMuted)
            Column(verticalArrangement = Arrangement.spacedBy(Space.s1)) {
                s.words.forEach { w ->
                    // The mark and the words carry the meaning; colour is only a hint.
                    val text = when (w.status) {
                        WordStatus.CORRECT -> "✓ ${w.word}"
                        WordStatus.CLOSE -> "~ ${w.word} (we heard “${w.heard.orEmpty()}”)"
                        WordStatus.WRONG -> "✗ ${w.word} (we heard “${w.heard.orEmpty()}”)"
                        WordStatus.MISSED -> "✗ ${w.word} (not said)"
                    }
                    Text(text, style = Examelon.type.body, color = if (w.status == WordStatus.CORRECT) c.success else if (w.status == WordStatus.CLOSE) c.inkMuted else c.danger)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Pronunciation", style = Examelon.type.bodyStrong, color = c.ink)
                Text("${s.pronunciation} of 100", style = Examelon.type.body, color = c.ink)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Fluency", style = Examelon.type.bodyStrong, color = c.ink)
                Text("${s.fluency} of 100", style = Examelon.type.body, color = c.ink)
            }
            s.notes.forEach { note ->
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
                    Text("\u2022", style = Examelon.type.body, color = c.inkMuted)
                    Text(note, Modifier.weight(1f), style = Examelon.type.body, color = c.ink)
                }
            }
            Text("Estimates from what the recording shows, not an official score.", style = Examelon.type.caption, color = c.inkMuted)
        } else {
            Text("There was no recording for this question.", style = Examelon.type.body, color = c.inkMuted)
        }
    }
}

/** A spoken answer that is not a sentence said back: a question, a text read aloud, a picture or a recording. One score, its notes. */
@Composable
private fun SpokenAnswerCard(number: Int, s: SpeakingReview, label: String, earned: Double) {
    val c = Examelon.colors
    ExCard(spacing = Space.s3) {
        Text(label, style = Examelon.type.label, color = if (s.recorded && earned >= 0.75) c.success else c.danger)
        Text("$number. ${s.title ?: "Spoken answer"}", style = Examelon.type.heading3, color = c.ink)
        if (s.referenceText.isNotBlank()) {
            val about = when (s.kind) {
                "listen" -> "What the recording said"
                "photo" -> "The picture"
                else -> "What you were given"
            }
            Text(about, style = Examelon.type.label, color = c.inkMuted)
            Text(s.referenceText, style = Examelon.type.body, color = c.ink)
        }
        if (s.recorded) {
            Text("What we heard", style = Examelon.type.label, color = c.inkMuted)
            Text(s.transcript?.ifBlank { null } ?: "Nothing we could make out", style = Examelon.type.body, color = c.ink)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Score", style = Examelon.type.bodyStrong, color = c.ink)
                Text("${s.score} of 100", style = Examelon.type.body, color = c.ink)
            }
            s.notes.forEach { note ->
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
                    Text("\u2022", style = Examelon.type.body, color = c.inkMuted)
                    Text(note, Modifier.weight(1f), style = Examelon.type.body, color = c.ink)
                }
            }
            Text("Estimates from what the recording shows, not an official score.", style = Examelon.type.caption, color = c.inkMuted)
        } else {
            Text("There was no recording for this question.", style = Examelon.type.body, color = c.inkMuted)
        }
    }
}
