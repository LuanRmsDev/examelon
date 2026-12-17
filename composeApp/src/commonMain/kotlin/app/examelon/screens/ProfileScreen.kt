
package app.examelon.screens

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
import app.examelon.ui.components.ListGroup
import app.examelon.ui.components.ListRow
import app.examelon.ui.components.QuietAction
import app.examelon.ui.components.SectionHeader
import app.examelon.ui.components.initialsOf
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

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
    onOpenAccount: () -> Unit = {},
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
    /** The line at the top of the page, such as "Good morning, Maya". */
    greeting: String = account.firstName?.let { "Hello, $it" } ?: "Hello",
) {
    LaunchedEffect(Unit) { onShown() }
    // What belongs to the learner: who they are, their level and their plan.
    val you = @Composable {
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
                SectionHeader("Your level")
                LevelRows(plan, progress, onOpenProgress, onOpenPlacement, onOpenPremium)
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
                SectionHeader("Plan")
                PlanRow(plan, onRetryPlan)
            }
        }
    }
    // How the app behaves, its legal pages, and leaving it.
    val app = @Composable {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s6)) {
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
            // Deleting the account is not on this screen: it is one tap further, on the Account screen.
            QuietAction("Account options", onClick = onOpenAccount, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
    ScreenScaffold("Profile") {
        GreetingBanner(greeting, account, plan.plan?.let(::planName))
        if (hasRoomForTwoColumns()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s6)) {
                Column(Modifier.weight(1f)) { you() }
                Column(Modifier.weight(1f)) { app() }
            }
        } else {
            you()
            app()
        }
    }
}

/** The top of the page: the greeting on a `brand` band, with the avatar, the email and the plan's name under it. */
@Composable
private fun GreetingBanner(greeting: String, account: Account, planName: String?) {
    val c = Examelon.colors
    Row(
        Modifier.fillMaxWidth().background(c.brand, RoundedCornerShape(Radius.xl)).padding(horizontal = Space.s5, vertical = Space.s6),
        horizontalArrangement = Arrangement.spacedBy(Space.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(initialsOf(account.name, account.email), size = if (LocalWideLayout.current) 72.dp else 56.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s1)) {
            Text(greeting, style = Examelon.type.heading1, color = c.onBrand, maxLines = 2, overflow = TextOverflow.Ellipsis)
            account.email?.let { Text(it, style = Examelon.type.body, color = c.onBrand.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            planName?.let {
                Text(
                    "$it plan",
                    style = Examelon.type.label,
                    color = c.onBrand,
                    modifier = Modifier.padding(top = Space.s1).background(c.onBrand.copy(alpha = 0.18f), CircleShape).padding(horizontal = Space.s3, vertical = Space.s1),
                )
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
