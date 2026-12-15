
package app.examelon.screens

import app.examelon.shared.api.PlanLimits
import app.examelon.shared.api.PlanNames
import app.examelon.shared.api.PlanResponse
import app.examelon.shared.api.PlanUsage
import kotlin.test.Test
import kotlin.test.assertEquals

class PlanDescriptionTest {
    private val free = PlanResponse(PlanNames.FREE, limits = PlanLimits(1, null, 1))
    /** A plan that still caps practice, in case the server ever does again. */
    private val capped = PlanResponse(PlanNames.FREE, limits = PlanLimits(1, 30, 1))

    @Test
    fun aFreePlanWithoutUsageStatesTheLimits() {
        assertEquals("1 test a day and unlimited practice", planDescription(free))
        assertEquals("1 test and 30 practice exercises a day", planDescription(capped))
    }

    @Test
    fun aFreePlanWithUsageStatesWhatIsLeftToday() {
        val plan = free.copy(usage = PlanUsage(practiceToday = 0, testsToday = 0, resetsAt = "2026-12-13T00:00:00Z"))
        assertEquals("1 test left today and unlimited practice", planDescription(plan))
        val spent = free.copy(usage = PlanUsage(practiceToday = 0, testsToday = 1, resetsAt = "2026-12-13T00:00:00Z"))
        assertEquals("0 tests left today and unlimited practice", planDescription(spent))
    }

    @Test
    fun aCappedPlanStillCountsPracticeLeft() {
        val plan = capped.copy(usage = PlanUsage(practiceToday = 12, testsToday = 0, resetsAt = "2026-12-13T00:00:00Z"))
        assertEquals("1 test and 18 practice exercises left today", planDescription(plan))
        val spent = capped.copy(usage = PlanUsage(practiceToday = 31, testsToday = 1, resetsAt = "2026-12-13T00:00:00Z"))
        assertEquals("0 tests and 0 practice exercises left today", planDescription(spent))
    }

    @Test
    fun premiumHasNoCounts() {
        val plan = PlanResponse(PlanNames.PREMIUM, "admin", null, PlanLimits())
        assertEquals("No limits, no ads", planDescription(plan))
        assertEquals("Active until 2027-01-01", planDescription(plan.copy(renewsAt = "2027-01-01T00:00:00Z")))
    }
}
