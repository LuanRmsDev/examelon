
package app.examelon.screens

import app.examelon.domain.auth.Account
import app.examelon.ui.components.initialsOf
import kotlin.test.Test
import kotlin.test.assertEquals

class ScreensTest {
    @Test
    fun greetingFollowsTheHour() {
        assertEquals("Good morning, Maya", greetingFor(8, "Maya"))
        assertEquals("Good afternoon, Maya", greetingFor(12, "Maya"))
        assertEquals("Good evening, Maya", greetingFor(18, "Maya"))
        assertEquals("Good evening", greetingFor(2, null))
    }

    @Test
    fun initialsUseTheNameThenTheEmail() {
        assertEquals("MS", initialsOf("Maya Santos", "m@x.com"))
        assertEquals("MA", initialsOf("Maya", null))
        assertEquals("M", initialsOf(null, "maya@x.com"))
        assertEquals("", initialsOf(null, null))
    }

    @Test
    fun firstNameIsTheFirstWord() {
        assertEquals("Maya", Account("Maya Santos", null).firstName)
        assertEquals(null, Account(null, "m@x.com").firstName)
    }

    @Test
    fun lowestSkillIsTheOneWithTheLowestLevel() {
        val p = Placement("B2", "Upper intermediate", "x", listOf(app.examelon.ui.components.SkillKind.Listening to "B2", app.examelon.ui.components.SkillKind.Speaking to "B1"))
        assertEquals(app.examelon.ui.components.SkillKind.Speaking, p.lowest)
    }
}
