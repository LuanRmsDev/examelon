
package app.examelon.navigation

import app.examelon.ui.components.PageWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import app.examelon.core.AppConfig
import app.examelon.domain.auth.Account
import app.examelon.domain.billing.NoPurchases
import app.examelon.domain.billing.Purchases
import app.examelon.domain.profile.OnboardingStep
import app.examelon.feature.exercises.ExerciseScreen
import app.examelon.feature.listening.ListeningScreen
import app.examelon.feature.listenrepeat.ListenRepeatScreen
import app.examelon.feature.mocktest.MockScreen
import app.examelon.feature.placement.PlacementScreen
import app.examelon.feature.plan.PaywallScreen
import app.examelon.feature.plan.PlanState
import app.examelon.feature.profile.OnboardingScreen
import app.examelon.feature.profile.ProfileState
import app.examelon.feature.progress.PastTestsScreen
import app.examelon.feature.progress.ProgressScreen
import app.examelon.feature.progress.ProgressState
import app.examelon.feature.review.ReviewScreen
import app.examelon.feature.settings.SettingsIntent
import app.examelon.feature.settings.SettingsScreen
import app.examelon.feature.settings.SettingsState
import app.examelon.feature.speaking.SpeakingHistoryScreen
import app.examelon.feature.speaking.SpeakingScreen
import app.examelon.screens.AppShell
import app.examelon.screens.Goal
import app.examelon.screens.HomeScreen
import app.examelon.screens.toExamLevels
import app.examelon.screens.LISTEN_AND_SPEAK
import app.examelon.screens.PracticeScreen
import app.examelon.screens.AccountScreen
import app.examelon.screens.ProfileScreen
import app.examelon.screens.TestsScreen
import app.examelon.screens.YourDetails
import app.examelon.screens.greetingFor
import app.examelon.screens.toPlacement
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.ProfileRequest
import app.examelon.ui.components.ExButton
import app.examelon.ui.components.SkillKind
import app.examelon.ui.components.Tab
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** What the signed-in app needs from the layers above it. */
class SignedInActions(
    val onSettings: (SettingsIntent) -> Unit,
    val onLogOut: () -> Unit,
    val onDeleteAccount: suspend () -> Unit,
    val onRetryPlan: () -> Unit = {},
    /** Saves the learner's answers about themselves (the questions after sign-up, and "Your details" in Profile). */
    val onSaveProfile: (ProfileRequest) -> Unit = {},
    /** Ask the server again for the plan and the level (a screen opened, or a test was finished). */
    val onRefreshAccount: () -> Unit = {},
    /** Buying Premium; nothing can be bought until the payment provider is set up. */
    val purchases: Purchases = NoPurchases,
)

/**
 * The signed-in app's navigation: one back stack for the four tabs and the full-screen flows that sit on top of them.
 * Screens never call the controller; they get lambdas from here, so a screen can be previewed and tested without one.
 */
@Composable
fun SignedInNavHost(signedInAccount: Account, settings: SettingsState, actions: SignedInActions, plan: PlanState = PlanState(), progress: ProgressState = ProgressState(), profile: ProfileState = ProfileState()) {
    // The name the learner gave in the questions wins over the one from sign-up.
    val account = profile.profile?.displayName?.let { signedInAccount.copy(name = it) } ?: signedInAccount
    // Practice lists the task types of the learner's target exam first.
    val targetExam = profile.profile?.targetExam
    val nav = rememberNavController()
    BindBrowserHistory(nav)
    NavHost(
        nav, startDestination = HomeRoute,
        // The only animation: a screen slides in from the right and slides out to the right when you go back. No fades.
        enterTransition = { slideInHorizontally(tween(SlideMillis)) { it } },
        exitTransition = { slideOutHorizontally(tween(SlideMillis)) { -it / 4 } },
        popEnterTransition = { slideInHorizontally(tween(SlideMillis)) { -it / 4 } },
        popExitTransition = { slideOutHorizontally(tween(SlideMillis)) { it } },
    ) {
        tab<HomeRoute>(nav, Tab.Home) {
            val hour = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).hour }
            HomeScreen(
                greeting = greetingFor(hour, account.firstName),
                placement = progress.progress?.current?.toPlacement(),
                loadingLevel = progress.waiting,
                onOpenExamLevel = { nav.navigate(PastTestsRoute(it.key, it.name)) },
                examLevels = progress.progress?.results.orEmpty().toExamLevels(MOCK_EXAMS.entries.associate { (name, code) -> code to name }),
                goal = Goal(),
                onStartPlacement = { nav.navigate(PlacementRoute) },
                onOpenTests = { nav.openTab(Tab.Tests) },
                onOpenPractice = { nav.openTab(Tab.Practice) },
                onPracticeSkill = {
                    if (it == SkillKind.Listening) nav.navigate(ListeningRoute())
                    else if (it == SkillKind.Speaking) nav.navigate(SpeakingRoute)
                    else if (it == SkillKind.Grammar) nav.navigate(GrammarRoute)
                    else if (it == SkillKind.Vocabulary) nav.navigate(VocabularyRoute)
                    else if (it == SkillKind.Reading) nav.navigate(ReadingRoute)
                    else if (it == SkillKind.Writing) nav.navigate(WritingRoute)
                    else nav.comingSoon("Practice for ${it.label.lowercase()}")
                },
            )
        }
        tab<TestsRoute>(nav, Tab.Tests) {
            // Only the exams whose mock test is built open it; the others say so.
            TestsScreen(targetExam = null, onOpenExam = { name ->
                val code = MOCK_EXAMS[name]
                if (code != null) nav.navigate(MockRoute(code)) else nav.comingSoon("The $name mock test")
            })
        }
        tab<PracticeRoute>(nav, Tab.Practice) {
            PracticeScreen(onOpen = {
                when (it.id) {
                    LISTEN_AND_SPEAK -> nav.navigate(ListenRepeatRoute)
                    SkillKind.Listening.name -> nav.navigate(ListeningRoute())
                    SkillKind.Speaking.name -> nav.navigate(SpeakingRoute)
                    SkillKind.Grammar.name -> nav.navigate(GrammarRoute)
                    SkillKind.Vocabulary.name -> nav.navigate(VocabularyRoute)
                    SkillKind.Reading.name -> nav.navigate(ReadingRoute)
                    SkillKind.Writing.name -> nav.navigate(WritingRoute)
                    "ListeningWriting" -> nav.navigate(ListenWriteRoute)
                    "ReadingWriting" -> nav.navigate(ReadWriteRoute)
                    else -> nav.comingSoon("${it.name} practice")
                }
            })
        }
        tab<ProfileRoute>(nav, Tab.Profile) {
            val uriHandler = LocalUriHandler.current
            val hour = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).hour }
            ProfileScreen(
                account = account,
                greeting = greetingFor(hour, account.firstName),
                details = YourDetails.of(profile.profile),
                onOpenDetails = { step -> nav.navigate(DetailsRoute(step.name)) },
                themeMode = settings.themeMode,
                onThemeChange = { actions.onSettings(SettingsIntent.ChooseTheme(it)) },
                onOpenPracticeSettings = { nav.navigate(PracticeSettingsRoute) },
                onOpenLegal = { label -> legalUrl(label)?.let(uriHandler::openUri) ?: nav.comingSoon(label) },
                plan = plan,
                onRetryPlan = actions.onRetryPlan,
                onShown = actions.onRefreshAccount,
                progress = progress,
                onOpenProgress = { nav.navigate(ProgressRoute) },
                onOpenPlacement = { nav.navigate(PlacementRoute) },
                // Buying Premium is closed for now: the paywall screen exists but nothing links to it.
                onOpenPremium = { nav.comingSoon("Premium") },
                onLogOut = actions.onLogOut,
                onOpenAccount = { nav.navigate(AccountRoute) },
            )
        }

        flow<ListeningRoute> { entry ->
            val route = entry.toRoute<ListeningRoute>()
            ListeningScreen(route.exams, route.title, onBack = { nav.popBackStack() }, targetExam = targetExam)
        }
        flow<ListenRepeatRoute> { ListenRepeatScreen(settings.defaultAccents, onBack = { nav.popBackStack() }) }
        flow<SpeakingRoute> { SpeakingScreen(onBack = { nav.popBackStack() }, onOpenHistory = { nav.navigate(SpeakingHistoryRoute) }, targetExam = targetExam) }
        flow<GrammarRoute> { ExerciseScreen(ExerciseSkill.GRAMMAR, onBack = { nav.popBackStack() }, targetExam = targetExam) }
        flow<ListenWriteRoute> { ExerciseScreen(ExerciseSkill.LISTEN_WRITE, onBack = { nav.popBackStack() }, targetExam = targetExam) }
        flow<ReadWriteRoute> { ExerciseScreen(ExerciseSkill.READ_WRITE, onBack = { nav.popBackStack() }, targetExam = targetExam) }
        flow<WritingRoute> { ExerciseScreen(ExerciseSkill.WRITING, onBack = { nav.popBackStack() }, targetExam = targetExam) }
        flow<ReadingRoute> { ExerciseScreen(ExerciseSkill.READING, onBack = { nav.popBackStack() }, targetExam = targetExam) }
        flow<VocabularyRoute> { ExerciseScreen(ExerciseSkill.VOCABULARY, onBack = { nav.popBackStack() }, targetExam = targetExam) }
        flow<SpeakingHistoryRoute> { SpeakingHistoryScreen(onBack = { nav.popBackStack() }) }
        flow<PlacementRoute> {
            PlacementScreen(
                onBack = { nav.popBackStack() }, onFinished = { actions.onRefreshAccount(); nav.popBackStack() },
                // The test is over: the review replaces it, so Back from the review returns to where the test was started.
                onOpenReview = { id -> actions.onRefreshAccount(); nav.navigate(ReviewRoute(id)) { popUpTo<PlacementRoute> { inclusive = true } } },
            )
        }
        flow<MockRoute> { entry ->
            var browserBack by remember { mutableIntStateOf(0) }
            BrowserBackGuard(enabled = true) { browserBack++ }
            MockScreen(
                entry.toRoute<MockRoute>().exam, onBack = { nav.popBackStack() }, onFinished = { actions.onRefreshAccount(); nav.popBackStack() },
                onOpenReview = { id -> actions.onRefreshAccount(); nav.navigate(ReviewRoute(id)) { popUpTo<MockRoute> { inclusive = true } } },
                // Pop the flow off: switching tab would save its state, and the Exams tab would bring the abandoned test back.
                onHome = { nav.popBackStack(HomeRoute, inclusive = false) },
                browserBack = browserBack,
            )
        }
        flow<PastTestsRoute> { entry ->
            val route = entry.toRoute<PastTestsRoute>()
            PastTestsScreen(route.exam, route.name, onBack = { nav.popBackStack() }, onOpenReview = { nav.navigate(ReviewRoute(it)) })
        }
        flow<ReviewRoute> { entry -> ReviewScreen(entry.toRoute<ReviewRoute>().resultId, onBack = { nav.popBackStack() }) }
        flow<DetailsRoute> { entry ->
            // Only the question the learner tapped. Name and year of birth are never asked again.
            val only = OnboardingStep.entries.firstOrNull { it.name == entry.toRoute<DetailsRoute>().step }?.takeIf { it != OnboardingStep.About }
            // Leaves once a save that was asked for here has gone through.
            var asked by remember { mutableStateOf(false) }
            LaunchedEffect(asked, profile.saving, profile.saveError) { if (asked && !profile.saving && profile.saveError == null) nav.popBackStack() }
            OnboardingScreen(
                initial = profile.profile, only = only, saving = profile.saving, error = profile.saveError,
                onSave = { asked = true; actions.onSaveProfile(it) }, onBack = { nav.popBackStack() },
            )
        }
        flow<PaywallRoute> { PaywallScreen(plan, actions.purchases, onBack = { nav.popBackStack() }) }
        flow<ProgressRoute> { ProgressScreen(onBack = { nav.popBackStack() }, onStartPlacement = { nav.navigate(PlacementRoute) }, onOpenReview = { nav.navigate(ReviewRoute(it)) }) }
        flow<AccountRoute> { AccountScreen(account, actions.onDeleteAccount, onBack = { nav.popBackStack() }) }
        flow<PracticeSettingsRoute> { SettingsScreen(settings, actions.onSettings, onBack = { nav.popBackStack() }) }

        dialog<ComingSoonRoute>(dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) { entry ->
            ComingSoonDialog(entry.toRoute<ComingSoonRoute>().name, onDismiss = { nav.popBackStack() })
        }
    }
}

private const val SlideMillis = 300

private fun NavBackStackEntry.isTab() = destination.hasRoute<HomeRoute>() || destination.hasRoute<TestsRoute>() ||
    destination.hasRoute<PracticeRoute>() || destination.hasRoute<ProfileRoute>()

/**
 * A full-screen flow on top of the tabs. It paints the canvas itself: without an opaque background the screen underneath shows
 * through while this one slides, and the two texts overlap.
 */
private inline fun <reified T : Any> NavGraphBuilder.flow(crossinline content: @Composable (NavBackStackEntry) -> Unit) {
    composable<T> { entry -> Box(Modifier.fillMaxSize().background(Examelon.colors.canvas)) { content(entry) } }
}

/** A tab: the shell around the screen, no animation between tabs. */
private inline fun <reified T : Any> NavGraphBuilder.tab(nav: NavHostController, tab: Tab, crossinline content: @Composable (NavBackStackEntry) -> Unit) {
    composable<T>(
        // Between tabs nothing moves; to and from a full-screen flow the slide applies.
        enterTransition = { if (initialState.isTab()) EnterTransition.None else slideInHorizontally(tween(SlideMillis)) { it } },
        exitTransition = { if (targetState.isTab()) ExitTransition.None else slideOutHorizontally(tween(SlideMillis)) { -it / 4 } },
        popEnterTransition = { if (initialState.isTab()) EnterTransition.None else slideInHorizontally(tween(SlideMillis)) { -it / 4 } },
        popExitTransition = { if (targetState.isTab()) ExitTransition.None else slideOutHorizontally(tween(SlideMillis)) { it } },
    ) { entry ->
        AppShell(selected = tab, onSelect = nav::openTab) { content(entry) }
    }
}

/** Switching tabs keeps one entry per tab and Back returns to Home, as on every tabbed app. */
private fun NavHostController.openTab(tab: Tab) = openTabRoute(tab.route)

/**
 * Opens a tab's route the one way tabs are opened. A page refresh on a tab's address must use this too: opening it with a
 * plain `navigate` leaves a back stack that the tab bar can no longer leave (Home did nothing after a refresh on Profile).
 */
internal fun NavHostController.openTabRoute(route: Any) {
    navigate(route) {
        popUpTo(HomeRoute) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** The web page behind a row of Profile > Legal, or null while that document has no page yet. */
private fun legalUrl(label: String): String? = when (label) {
    "Terms of Service" -> AppConfig.TERMS_URL
    "Privacy Policy" -> AppConfig.PRIVACY_URL
    "Exams and scores" -> "${AppConfig.LEGAL_URL}/disclaimer"
    else -> null
}

private fun NavHostController.comingSoon(name: String) = navigate(ComingSoonRoute(name))

@Composable
private fun ComingSoonDialog(name: String, onDismiss: () -> Unit) {
    val c = Examelon.colors
    Surface(
        modifier = Modifier.widthIn(max = PageWidth.Narrow).padding(Space.s4),
        shape = RoundedCornerShape(16.dp),
        color = c.surface,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(Space.s6).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s4), horizontalAlignment = Alignment.Start) {
            Text("Coming soon", style = Examelon.type.heading2, color = c.ink)
            Text("$name isn’t ready yet.", style = Examelon.type.body, color = c.inkMuted)
            ExButton("OK", onDismiss)
        }
    }
}

/** The mock tests that are built: the exam name on the Tests screen, and its exam code on the server. */
private val MOCK_EXAMS = mapOf("TOEFL iBT" to "toefl_ibt", "TOEIC Listening & Reading" to "toeic_lr", "IELTS Academic" to "ielts_academic", "Cambridge C1 Advanced" to "cambridge_c1_advanced", "PTE Academic" to "pte_academic")
