package app.examelon.feature.plan

import app.examelon.domain.billing.Purchases
import app.examelon.shared.api.PlanNames
import app.examelon.shared.api.PlanResponse
import app.examelon.ui.components.ExCard
import app.examelon.ui.components.FeatureScaffold
import app.examelon.ui.components.PrimaryButton
import app.examelon.ui.components.QuietAction
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** What Premium gives, in the order the screen lists it. The free limits come from the server's answer, never from a copy here. */
fun premiumBenefits(free: PlanResponse?): List<String> {
    val tests = free?.limits?.testsPerDay?.let { "Unlimited tests (free plan: $it a day)" } ?: "Unlimited tests"
    // Only listed while the free plan caps practice; with unlimited free practice it is not something Premium adds.
    val practice = free?.limits?.practicePerDay?.let { "Unlimited practice (free plan: $it exercises a day)" }
    return listOfNotNull(tests, practice, "Retake the placement test whenever you want", "No ads")
}

/** What the learner is told about their own plan on this screen. */
fun planLine(plan: PlanResponse?): String? = when {
    plan == null -> null
    plan.plan == PlanNames.PREMIUM -> plan.renewsAt?.take(10)?.let { "You are Premium until $it." } ?: "You are Premium."
    else -> null
}

@Composable
fun PaywallScreen(plan: PlanState, purchases: Purchases, onBack: () -> Unit) {
    val c = Examelon.colors
    val current = plan.plan
    FeatureScaffold(title = "Examelon Premium", subtitle = "Take tests without limits", onBack = onBack) {
        ExCard(padding = Space.s5) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                premiumBenefits(current).forEach { Text("•  $it", style = Examelon.type.body, color = c.ink) }
            }
        }
        val status = planLine(current)
        if (status != null) {
            Text(status, style = Examelon.type.bodyStrong, color = c.ink)
            Text("Manage or cancel your subscription in the store you bought it from.", style = Examelon.type.caption, color = c.inkMuted)
        } else {
            PrimaryButton("Subscribe", onClick = {}, Modifier.fillMaxWidth(), enabled = purchases.available)
            QuietAction("Restore purchases", onClick = {}, enabled = purchases.available)
            if (!purchases.available) {
                Text(
                    "Subscriptions are not open yet. When they are, you will subscribe here, and you can restore a purchase made on another device.",
                    style = Examelon.type.caption, color = c.inkMuted,
                )
            }
        }
    }
}
