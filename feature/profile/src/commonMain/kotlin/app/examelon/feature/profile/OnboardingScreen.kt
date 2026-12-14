package app.examelon.feature.profile

import app.examelon.domain.profile.OnboardingDraft
import app.examelon.domain.profile.OnboardingStep
import app.examelon.shared.api.ProfileChoice
import app.examelon.shared.api.ProfileOptions
import app.examelon.shared.api.ProfileRequest
import app.examelon.shared.api.ProfileResponse
import app.examelon.ui.components.ExIconView
import app.examelon.ui.components.ExIcons
import app.examelon.ui.components.ExTextField
import app.examelon.ui.components.FeatureScaffold
import app.examelon.ui.components.ListGroup
import app.examelon.ui.components.ListRow
import app.examelon.ui.components.PrimaryButton
import app.examelon.ui.components.QuietAction
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private class Question(val title: String, val hint: String?)

private fun question(step: OnboardingStep) = when (step) {
    OnboardingStep.About -> Question("About you", "Examelon is for learners aged ${ProfileOptions.MINIMUM_AGE} and over, so we ask for your year of birth. Your name is optional: it is only used to greet you.")
    OnboardingStep.Country -> Question("Where do you live?", "Optional. Search or scroll to find your country, or continue without one.")
    OnboardingStep.Language -> Question("What is your native language?", "We use it to focus on the mistakes learners like you make. The app stays in English.")
    OnboardingStep.Goals -> Question("Why are you learning English?", "Choose up to ${ProfileOptions.MAX_GOALS}.")
    OnboardingStep.Exam -> Question("Which exam are you preparing for?", "You can change it later.")
    OnboardingStep.Time -> Question("How long can you practise each day?", "Only a goal. Nothing is locked if you do less.")
}

/**
 * The questions after signing up, one at a time, and the same screen to change the answers later ([onBack] set). The
 * answers are fixed lists from the shared module, so the server accepts exactly what is shown here.
 */
@Composable
fun OnboardingScreen(
    initial: ProfileResponse?,
    saving: Boolean,
    error: String?,
    onSave: (ProfileRequest) -> Unit,
    onBack: (() -> Unit)? = null,
    /** Ask only this question (changing one answer from Profile); null asks all of them. */
    only: OnboardingStep? = null,
) {
    val year = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).year }
    var draft by remember { mutableStateOf(OnboardingDraft.from(initial)) }
    var stepIndex by remember { mutableStateOf(only?.ordinal ?: 0) }
    val step = OnboardingStep.entries[stepIndex]
    val last = only != null || stepIndex == OnboardingStep.entries.lastIndex
    val q = question(step)
    FeatureScaffold(
        title = q.title,
        subtitle = q.hint,
        // Back goes to the previous question; on the first one it leaves (when it can).
        onBack = if (only == null && stepIndex > 0) ({ stepIndex -= 1 }) else onBack,
        titleExtras = { if (only == null) Text("Question ${stepIndex + 1} of ${OnboardingStep.entries.size}", style = Examelon.type.caption, color = Examelon.colors.inkMuted) },
    ) {
        when (step) {
            OnboardingStep.About -> Column(verticalArrangement = Arrangement.spacedBy(Space.s4)) {
                ExTextField(draft.displayName, { draft = draft.typeName(it) }, "Your name (optional)", Modifier.fillMaxWidth())
                ExTextField(
                    draft.birthYear, { draft = draft.typeBirthYear(it) }, "Year of birth", Modifier.fillMaxWidth(),
                    error = draft.birthYearProblem(year), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            OnboardingStep.Country -> CountryChoices(draft.country) { draft = draft.chooseCountry(it) }
            OnboardingStep.Language -> Choices(ProfileOptions.languages, setOf(draft.nativeLanguage)) { draft = draft.chooseLanguage(it) }
            OnboardingStep.Goals -> Choices(ProfileOptions.goals, draft.goals.toSet()) { draft = draft.toggleGoal(it) }
            OnboardingStep.Exam -> Choices(ProfileOptions.exams, setOf(draft.targetExam)) { draft = draft.chooseExam(it) }
            OnboardingStep.Time -> Choices(ProfileOptions.dailyMinutes.map { ProfileChoice(it.toString(), "$it minutes") }, setOf(draft.dailyMinutes?.toString())) { draft = draft.chooseMinutes(it.toInt()) }
        }
        if (error != null) Text(error, style = Examelon.type.caption, color = Examelon.colors.danger)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s3)) {
            PrimaryButton(
                if (last) (if (onBack != null) "Save" else "Finish") else "Continue",
                onClick = { if (last) draft.toRequest(year)?.let(onSave) else stepIndex += 1 },
                Modifier.weight(1f),
                enabled = draft.answered(step, year) && !saving,
                loading = saving,
            )
        }
        if (onBack != null && (only != null || stepIndex == 0)) QuietAction("Cancel", onBack)
    }
}

/**
 * Every country, with a search on top. The list scrolls inside its own frame, so the button below stays within reach however long it is,
 * and the country already chosen comes first so the learner sees it.
 */
@Composable
private fun CountryChoices(selected: String?, onChoose: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val found = ProfileOptions.search(ProfileOptions.countries, query)
    val shown = if (query.isBlank() && selected != null) found.filter { it.code == selected } + found.filter { it.code != selected } else found
    Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
        ExTextField(query, { query = it }, "Search countries", Modifier.fillMaxWidth())
        if (shown.isEmpty()) {
            Text("No country matches \"${query.trim()}\". Try another spelling, or choose \"Another country\".", style = Examelon.type.caption, color = Examelon.colors.inkMuted)
            // "Another country" stays one tap away whatever was typed.
            Choices(ProfileOptions.countries.filter { it.code == ProfileOptions.OTHER_COUNTRY }, setOf(selected), onChoose)
        } else {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) { Choices(shown, setOf(selected), onChoose) }
        }
    }
}

@Composable
private fun Choices(options: List<ProfileChoice>, selected: Set<String?>, onChoose: (String) -> Unit) {
    ListGroup(options) { option ->
        val on = option.code in selected
        ListRow(
            option.label,
            onClick = { onChoose(option.code) },
            chevron = false,
            trailing = { if (on) ExIconView(ExIcons.Check, Examelon.colors.brand, size = 22.dp) },
        )
    }
}
