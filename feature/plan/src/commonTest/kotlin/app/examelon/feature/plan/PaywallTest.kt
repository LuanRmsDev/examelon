package app.examelon.feature.plan

import app.examelon.domain.billing.NoPurchases
import app.examelon.shared.api.PlanLimits
import app.examelon.shared.api.PlanNames
import app.examelon.shared.api.PlanResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class PaywallTest {
    private val free = PlanResponse(PlanNames.FREE, limits = PlanLimits(1, null, 1))

    @Test
    fun theBenefitsQuoteTheLimitsTheServerSent() {
        val benefits = premiumBenefits(free)
        assertEquals("Unlimited tests (free plan: 1 a day)", benefits[0])
        // Free practice is unlimited, so Premium does not advertise it.
        assertEquals(listOf("Unlimited tests (free plan: 1 a day)", "Retake the placement test whenever you want", "No ads"), benefits)
        val capped = premiumBenefits(PlanResponse(PlanNames.FREE, limits = PlanLimits(1, 30, 1)))
        assertEquals("Unlimited practice (free plan: 30 exercises a day)", capped[1])
    }

    @Test
    fun withoutAnAnswerTheBenefitsDoNotInventNumbers() {
        assertEquals("Unlimited tests", premiumBenefits(null)[0])
    }

    @Test
    fun premiumIsToldTheirPlanAndFreeIsNot() {
        val premium = PlanResponse(PlanNames.PREMIUM, "store", "2027-01-01T00:00:00Z", PlanLimits())
        assertEquals("You are Premium until 2027-01-01.", planLine(premium))
        assertEquals("You are Premium.", planLine(premium.copy(renewsAt = null)))
        assertNull(planLine(free))
        assertNull(planLine(null))
    }

    @Test
    fun nothingCanBeBoughtUntilTheProviderIsSetUp() {
        assertFalse(NoPurchases.available)
    }
}
