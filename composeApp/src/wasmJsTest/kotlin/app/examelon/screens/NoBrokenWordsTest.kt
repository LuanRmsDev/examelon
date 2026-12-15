@file:OptIn(ExperimentalTestApi::class)

package app.examelon.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import app.examelon.domain.auth.Account
import app.examelon.domain.settings.ThemeMode
import app.examelon.shared.api.PlanLimits
import app.examelon.shared.api.PlanNames
import app.examelon.shared.api.PlanResponse
import app.examelon.feature.plan.PlanState
import app.examelon.ui.components.ListGroup
import app.examelon.ui.components.ListRow
import app.examelon.ui.components.SkillKind
import app.examelon.ui.theme.ExamelonTheme
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The layout guard. A screen must never break a word across lines ("Goals" stacked letter by letter because a long value took its room):
 * that is what happens when one part of a row squeezes another. Every screen is drawn in a real browser at the widths of a small phone,
 * a phone, a folded and an unfolded foldable, a tablet and a desktop, with the longest text we expect, and no line may end inside a word.
 * A new screen with long text should be added here.
 */
class NoBrokenWordsTest {
    private val widths = listOf(320, 360, 390, 600, 884, 1440)
    private val longGoals = "Pass an English exam, Improve my English in general, Study abroad, Get ahead at work"
    private val longEmail = "a.very.long.email.address.of.a.learner@a-long-company-domain.example.com"

    private fun everyScreen(): List<Pair<String, @Composable () -> Unit>> = listOf(
        "home, placed" to {
            HomeScreen(
                "Good afternoon, Maximilian", Placement("B2", "Upper intermediate", "Placement test", SkillKind.entries.take(6).map { it to "B1" }),
                Goal("Cambridge C2 Proficiency", "Cambridge English Scale 200", "December 14, 2027"), {}, {}, {}, {},
            )
        },
        "home, new" to { HomeScreen("Good morning", null, Goal(), {}, {}, {}, {}) },
        "tests" to { TestsScreen("TOEIC Listening & Reading") {} },
        "practice" to { PracticeScreen {} },
        "profile" to {
            ProfileScreen(
                Account("Maximilian Alexander", longEmail),
                YourDetails("Maximilian Alexander", "1993", "Portuguese", "Saint Vincent and the Grenadines", longGoals, "Cambridge C2 Proficiency", "30 minutes a day"),
                ThemeMode.System, {}, {}, {}, {},
                plan = PlanState(PlanResponse(PlanNames.FREE, limits = PlanLimits(testsPerDay = 1, practicePerDay = null, placementTests = 1))),
            )
        },
        "list row, long value" to {
            ListGroup(listOf(0, 1, 2)) { i ->
                when (i) {
                    0 -> ListRow("Goals", value = longGoals, onClick = {})
                    1 -> ListRow("Native language", description = "We use it to focus on your mistakes", value = "Portuguese (Brazil)", onClick = {})
                    else -> ListRow("Retake the placement test", description = "Included in Premium", value = longGoals)
                }
            }
        },
    )

    @Test
    fun noScreenBreaksAWordAtAnyWidth() = runComposeUiTest {
        val broken = mutableListOf<String>()
        for ((name, screen) in everyScreen()) for (width in widths) {
            setContent {
                ExamelonTheme(darkTheme = true) {
                    Box(Modifier.size(width.dp, 2400.dp)) { AppShell(app.examelon.ui.components.Tab.Home, {}) { screen() } }
                }
            }
            waitForIdle()
            brokenWords().forEach { broken += "$name at ${width}dp: $it" }
        }
        assertTrue(broken.isEmpty(), "Words broken across lines:\n" + broken.joinToString("\n"))
    }

    /** Every text on screen whose line ends in the middle of a word. */
    private fun ComposeUiTest.brokenWords(): List<String> {
        val out = mutableListOf<String>()
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)).fetchSemanticsNodes().forEach { node ->
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            for (layout in results) {
                val text = layout.layoutInput.text.text
                for (line in 0 until layout.lineCount - 1) {
                    val end = layout.getLineEnd(line, visibleEnd = false)
                    if (end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()) {
                        out += "\"${text.take(40)}\" breaks inside a word after \"${text.substring(maxOf(0, end - 6), end)}\""
                        break
                    }
                }
            }
        }
        return out
    }
}
