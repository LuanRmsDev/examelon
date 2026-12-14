package app.examelon.feature.settings

import app.examelon.domain.settings.SettingsStorage
import app.examelon.ui.components.ErrorScreen
import app.examelon.ui.components.FeatureScaffold
import app.examelon.ui.components.FilterChip
import app.examelon.ui.components.LoadingScreen
import app.examelon.ui.components.QuietAction
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

@Composable
fun SettingsScreen(state: SettingsState, onIntent: (SettingsIntent) -> Unit, onBack: () -> Unit) {
    LaunchedEffect(Unit) { onIntent(SettingsIntent.Open) }
    SettingsContent(state, onIntent, onBack)
}

/** The screen itself: draws [state] and reports what the learner does as intents. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsContent(state: SettingsState, onIntent: (SettingsIntent) -> Unit, onBack: () -> Unit) {
    val c = Examelon.colors
    if (state.accentOptions == null) {
        if (state.optionsFailed) ErrorScreen("Check your connection and try again.", { onIntent(SettingsIntent.Open) }, onBack, title = "We couldn't load the settings")
        else LoadingScreen(onBack)
        return
    }
    FeatureScaffold(title = "Settings", onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
            Text("Default accents", style = Examelon.type.heading3, color = c.ink)
            Text(
                "Listen & repeat starts with these accents. We suggest American and British English, the most common in exams. You can still change the filters during practice.",
                style = Examelon.type.body, color = c.inkMuted,
            )
            val accents = state.accentOptions
            when {
                accents != null -> FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                    accents.forEach { a -> FilterChip("${a.name} (${a.count})", a.name in state.defaultAccents, true) { onIntent(SettingsIntent.ToggleAccent(a.name)) } }
                }
                else -> Unit // the whole screen shows the spinner
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s4)) {
                QuietAction("American & British", { onIntent(SettingsIntent.UseRecommended) }, enabled = state.defaultAccents != SettingsStorage.RECOMMENDED_ACCENTS)
                QuietAction("All accents", { onIntent(SettingsIntent.ClearAccents) }, enabled = state.defaultAccents.isNotEmpty())
            }
        }
    }
}
