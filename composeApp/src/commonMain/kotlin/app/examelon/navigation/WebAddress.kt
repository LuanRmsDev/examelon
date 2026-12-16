
package app.examelon.navigation

import androidx.navigation.NavDestination
import kotlinx.serialization.serializer

/**
 * What the browser's address bar shows for each screen (`https://examelon.app/#/listen-repeat`), instead of the route's
 * class name. The part after `#` never reaches the server, so no server setup is needed. Arguments are not in the
 * address: a refresh reopens the screen with its defaults (all exams for Listening).
 */
fun webAddress(destination: NavDestination): String = when {
    destination.isRoute<HomeRoute>() -> "#/home"
    destination.isRoute<TestsRoute>() -> "#/tests"
    destination.isRoute<PracticeRoute>() -> "#/practice"
    destination.isRoute<ProfileRoute>() -> "#/profile"
    destination.isRoute<ListeningRoute>() -> "#/listening"
    destination.isRoute<ListenRepeatRoute>() -> "#/listen-repeat"
    destination.isRoute<SpeakingRoute>() -> "#/speaking"
    destination.isRoute<GrammarRoute>() -> "#/grammar"
    destination.isRoute<VocabularyRoute>() -> "#/vocabulary"
    destination.isRoute<ReadingRoute>() -> "#/reading"
    destination.isRoute<WritingRoute>() -> "#/writing"
    destination.isRoute<ListenWriteRoute>() -> "#/listening-writing"
    destination.isRoute<ReadWriteRoute>() -> "#/reading-writing"
    destination.isRoute<SpeakingHistoryRoute>() -> "#/speaking-history"
    destination.isRoute<PracticeSettingsRoute>() -> "#/practice-settings"
    destination.isRoute<AccountRoute>() -> "#/account"
    destination.isRoute<PlacementRoute>() -> "#/placement-test"
    destination.isRoute<MockRoute>() -> "#/mock-test"
    destination.isRoute<ProgressRoute>() -> "#/progress"
    destination.isRoute<PaywallRoute>() -> "#/premium"
    destination.isRoute<DetailsRoute>() -> "#/details"
    destination.isRoute<ReviewRoute>() -> "#/review"
    destination.isRoute<PastTestsRoute>() -> "#/past-tests"
    destination.isRoute<ComingSoonRoute>() -> "#/coming-soon"
    else -> "#/"
}

/** A type-safe route's string starts with the serial name of its class, followed by its arguments if it has any. */
private inline fun <reified T : Any> NavDestination.isRoute(): Boolean {
    val name = serializer<T>().descriptor.serialName
    val route = route ?: return false
    return route == name || route.startsWith("$name/") || route.startsWith("$name?")
}

/**
 * The screen an address stands for, or null when it is empty, unknown (an old or mistyped link) or not something to open
 * directly (the "coming soon" dialog).
 */
fun routeForAddress(hash: String): Any? = when (hash.removePrefix("#").trim('/').substringBefore('?').lowercase()) {
    "home" -> HomeRoute
    "tests" -> TestsRoute
    "practice" -> PracticeRoute
    "profile" -> ProfileRoute
    "listening" -> ListeningRoute()
    "listen-repeat" -> ListenRepeatRoute
    "speaking" -> SpeakingRoute
    "grammar" -> GrammarRoute
    "vocabulary" -> VocabularyRoute
    "reading" -> ReadingRoute
    "writing" -> WritingRoute
    "listening-writing" -> ListenWriteRoute
    "reading-writing" -> ReadWriteRoute
    "speaking-history" -> SpeakingHistoryRoute
    "practice-settings" -> PracticeSettingsRoute
    "account" -> AccountRoute
    "placement-test" -> PlacementRoute
    "progress" -> ProgressRoute
    "premium" -> PaywallRoute
    else -> null
}
