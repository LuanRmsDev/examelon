
package app.examelon.navigation

import app.examelon.ui.components.Tab
import kotlinx.serialization.Serializable

/** Every destination of the signed-in app, declared once. Arguments are plain data so a recreated activity or a browser refresh can rebuild the screen. */
@Serializable data object HomeRoute
@Serializable data object TestsRoute
@Serializable data object PracticeRoute
@Serializable data object ProfileRoute

/** Listening tests: which exam codes to list (empty: all) and the screen's title. */
@Serializable data class ListeningRoute(val exams: List<String> = emptyList(), val title: String = "Listening")
@Serializable data object ListenRepeatRoute
@Serializable data object SpeakingRoute
@Serializable data object GrammarRoute
@Serializable data object VocabularyRoute
@Serializable data object ReadingRoute
@Serializable data object WritingRoute
@Serializable data object ListenWriteRoute
@Serializable data object ReadWriteRoute
@Serializable data object SpeakingHistoryRoute
@Serializable data object PracticeSettingsRoute
@Serializable data object AccountRoute
@Serializable data object PlacementRoute
/** A full mock test of one exam, by its exam code (`toefl_ibt`). */
@Serializable data class MockRoute(val exam: String)
@Serializable data object ProgressRoute
/** The review of a finished test: [resultId] is the test result's id. */
@Serializable data class ReviewRoute(val resultId: String)

/** The past tests of one kind: [exam] is `placement` or an exam code, [name] the title shown. */
@Serializable data class PastTestsRoute(val exam: String, val name: String)
@Serializable data object PaywallRoute
/** One question of "Your details", by [app.examelon.domain.profile.OnboardingStep] name. */
@Serializable data class DetailsRoute(val step: String)

/** Something the design gives no next screen yet (design-spec "Open items"): say so instead of doing nothing. */
@Serializable data class ComingSoonRoute(val name: String)

val Tab.route: Any
    get() = when (this) {
        Tab.Home -> HomeRoute
        Tab.Tests -> TestsRoute
        Tab.Practice -> PracticeRoute
        Tab.Profile -> ProfileRoute
    }
