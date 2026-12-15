
package app.examelon.screens

import app.examelon.data.auth.authMessage
import app.examelon.domain.auth.Account
import app.examelon.domain.profile.OnboardingStep
import app.examelon.domain.profile.countryLabel
import app.examelon.domain.profile.examLabelText
import app.examelon.domain.profile.goalsLabel
import app.examelon.domain.profile.languageLabel
import app.examelon.domain.profile.timeLabel
import app.examelon.domain.settings.ThemeMode
import app.examelon.feature.plan.PlanState
import app.examelon.feature.progress.ProgressState
import app.examelon.feature.settings.ThemeSelector
import app.examelon.shared.api.PlanLimits
import app.examelon.shared.api.PlanNames
import app.examelon.shared.api.PlanResponse
import app.examelon.shared.api.ProfileResponse
import app.examelon.ui.components.Avatar
import app.examelon.ui.components.ExButton
import app.examelon.ui.components.ExCard
import app.examelon.ui.components.ListGroup
import app.examelon.ui.components.ListRow
import app.examelon.ui.components.QuietAction
import app.examelon.ui.components.SectionHeader
import app.examelon.ui.components.initialsOf
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** What the learner said about themselves, as words for the "Your details" rows. A row stays "Not set" until it is answered. */
data class YourDetails(
    val name: String? = null, val birthYear: String? = null, val nativeLanguage: String? = null, val country: String? = null,
    val goals: String? = null, val targetExam: String? = null, val dailyTime: String? = null,
) {
    companion object {
        fun of(profile: ProfileResponse?) = profile?.takeIf { it.completed }
            ?.let { YourDetails(it.displayName, it.birthYear?.toString(), it.languageLabel(), it.countryLabel(), it.goalsLabel(), it.examLabelText(), it.timeLabel()) } ?: YourDetails()
    }
}

@Composable
fun ProfileScreen(
    account: Account,
    details: YourDetails,
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onOpenPracticeSettings: () -> Unit,
    onOpenLegal: (String) -> Unit,
    onLogOut: () -> Unit,
    onDeleteAccount: suspend () -> Unit = {},
    plan: PlanState = PlanState(),
    onRetryPlan: () -> Unit = {},
    /** Called each time the screen opens, so what is left of today's allowance is current. */
    onShown: () -> Unit = {},
    progress: ProgressState = ProgressState(),
    onOpenProgress: () -> Unit = {},
    onOpenPlacement: () -> Unit = {},
    /** A free learner chose something that is part of Premium. */
    onOpenPremium: () -> Unit = {},
    /** Change the answers behind "Your details". */
    onOpenDetails: (OnboardingStep) -> Unit = {},
) {
    LaunchedEffect(Unit) { onShown() }
    var confirmDelete by remember { mutableStateOf(false) }
    val accountCard = @Composable { AccountCard(account) }
    val rest = @Composable {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s6)) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
                SectionHeader("Your details")
                // Name and year of birth are given once, at sign-up, and are not editable here; each other row opens only its own question.
                ListGroup(
                    listOf(
                        Triple("Name", details.name, null), Triple("Year of birth", details.birthYear, null),
                        Triple("Native language", details.nativeLanguage, OnboardingStep.Language), Triple("Country", details.country, OnboardingStep.Country),
                        Triple("Goals", details.goals, OnboardingStep.Goals), Triple("Target exam", details.targetExam, OnboardingStep.Exam),
                        Triple("Daily practice", details.dailyTime, OnboardingStep.Time),
                    ),
                ) { (label, value, step) -> ListRow(label, value = value ?: "Not set", onClick = step?.let { { onOpenDetails(it) } }, chevron = step != null) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
                SectionHeader("Plan")
                PlanRow(plan, onRetryPlan)
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
                SectionHeader("Your level")
                LevelRows(plan, progress, onOpenProgress, onOpenPlacement, onOpenPremium)
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
                SectionHeader("Appearance")
                ThemeSelector(themeMode, onThemeChange)
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
                SectionHeader("Practice")
                ListGroup(listOf("Listen & repeat accents")) { ListRow(it, description = "Which accents a session starts with", onClick = onOpenPracticeSettings) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
                SectionHeader("Legal")
                ListGroup(listOf("Terms of Service", "Privacy Policy", "Exams and scores", "Open-source licenses")) { ListRow(it, onClick = { onOpenLegal(it) }) }
            }
            ExButton("Log out", onLogOut)
            QuietAction("Delete account", onClick = { confirmDelete = true }, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
    if (confirmDelete) DeleteAccountDialog(account, onDelete = onDeleteAccount, onDismiss = { confirmDelete = false })
    ScreenScaffold("Profile") {
        if (hasRoomForTwoColumns()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s6)) {
                Column(Modifier.weight(1f)) { accountCard() }
                Column(Modifier.weight(2f)) { rest() }
            }
        } else {
            accountCard()
            rest()
        }
    }
}

/** Asks twice in effect: says what goes away, then needs the button. A failure keeps the dialog open with the reason. */
@Composable
private fun DeleteAccountDialog(account: Account, onDelete: suspend () -> Unit, onDismiss: () -> Unit) {
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text("Delete your account?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                Text(
                    "This permanently deletes the account${account.email?.let { " for $it" } ?: ""}, along with your settings and progress. " +
                        "It can't be undone. You can sign up again later, but you'll start from the beginning.",
                )
                error?.let { Text(it, color = Examelon.colors.danger) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !working,
                onClick = {
                    working = true
                    error = null
                    scope.launch {
                        try {
                            onDelete() // On success the session ends and the app returns to Sign in.
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            error = e.authMessage().takeUnless { it == "Something went wrong. Try again." } ?: "Couldn't delete the account. Try again."
                            working = false
                        }
                    }
                },
            ) { Text(if (working) "Deleting…" else "Delete account", color = Examelon.colors.danger) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !working) { Text("Cancel") } },
    )
}

@Composable
private fun AccountCard(account: Account) {
    val c = Examelon.colors
    ExCard(padding = Space.s5) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s4), verticalAlignment = Alignment.CenterVertically) {
            Avatar(initialsOf(account.name, account.email))
            Column(Modifier.weight(1f)) {
                account.name?.let { Text(it, style = Examelon.type.heading2, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                account.email?.let { Text(it, style = Examelon.type.body, color = c.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

@Preview
@Composable
private fun ProfilePreview() = PhoneScreens {
    ProfileScreen(
        Account("Alex Doe", "alex@example.com"), YourDetails(), ThemeMode.System, {}, {}, {}, {},
        plan = PlanState(PlanResponse(PlanNames.FREE, limits = PlanLimits(testsPerDay = 1, practicePerDay = null, placementTests = 1))),
    )
}

@Preview
@Composable
private fun ProfileWidePreview() = WideScreen {
    ProfileScreen(
        Account(null, "alex@example.com"), YourDetails(nativeLanguage = "Portuguese"), ThemeMode.Dark, {}, {}, {}, {},
        plan = PlanState(PlanResponse(PlanNames.PREMIUM, "admin", "2027-01-11T12:00:00Z", PlanLimits())),
    )
}

/** The learner's plan, as the server last said it. A failed check can be tried again by tapping the row. */
@Composable
private fun PlanRow(plan: PlanState, onRetry: () -> Unit) {
    val current = plan.plan
    ListGroup(listOf("Your plan")) { label ->
        when {
            current != null -> ListRow(label, value = planName(current), description = planDescription(current))
            plan.failed -> ListRow(label, value = "Could not check", description = "Tap to try again", onClick = onRetry)
            else -> ListRow(label, value = "Checking\u2026")
        }
    }
}

/** Where the learner sees their level, and where they take (or retake) the placement test. A retake is part of Premium. */
@Composable
private fun LevelRows(plan: PlanState, progress: ProgressState, onOpenProgress: () -> Unit, onOpenPlacement: () -> Unit, onOpenPremium: () -> Unit) {
    val taken = (progress.progress?.placementsTaken ?: 0) > 0
    val premium = plan.plan?.plan == PlanNames.PREMIUM
    val overall = progress.progress?.current?.overall?.cefr
    ListGroup(listOf(0, 1)) { i ->
        if (i == 0) {
            ListRow(
                "Your progress",
                description = overall?.let { "Overall $it · see how it changes" } ?: "Take the placement test to see your level",
                onClick = onOpenProgress,
            )
        } else when {
            !taken -> ListRow("Placement test", description = "About 20 minutes", onClick = onOpenPlacement)
            premium -> ListRow("Retake the placement test", description = "As often as you like with Premium", onClick = onOpenPlacement)
            else -> ListRow("Retake the placement test", description = "Included in Premium", onClick = onOpenPremium)
        }
    }
}

private fun planName(plan: PlanResponse) = if (plan.plan == PlanNames.PREMIUM) "Premium" else "Free"

/** What the plan allows and, for a free learner, what is left of today (it comes back at 00:00 UTC). */
internal fun planDescription(plan: PlanResponse): String {
    if (plan.plan == PlanNames.PREMIUM) {
        // The date part of the ISO time: the server sends UTC, and a day is precise enough here.
        return plan.renewsAt?.take(10)?.let { "Active until $it" } ?: "No limits, no ads"
    }
    val usage = plan.usage
    val practiceLimit = plan.limits.practicePerDay
    val testLimit = plan.limits.testsPerDay
    if (usage != null && testLimit != null) {
        val testsLeft = (testLimit - usage.testsToday).coerceAtLeast(0)
        val tests = "$testsLeft ${if (testsLeft == 1) "test" else "tests"}"
        // Practice is unlimited while the server sends no practice limit: say so instead of counting it.
        if (practiceLimit == null) return "$tests left today and unlimited practice"
        val practiceLeft = (practiceLimit - usage.practiceToday).coerceAtLeast(0)
        return "$tests and $practiceLeft practice exercises left today"
    }
    val tests = testLimit?.let { "$it ${if (it == 1) "test" else "tests"}" }
    val practice = practiceLimit?.let { "$it practice exercises" }
    val limited = listOfNotNull(tests, practice).joinToString(" and ")
    return when {
        limited.isEmpty() -> "No limits"
        practiceLimit == null -> "$limited a day and unlimited practice"
        else -> "$limited a day"
    }
}
