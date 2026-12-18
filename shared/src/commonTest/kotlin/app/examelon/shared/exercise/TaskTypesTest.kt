package app.examelon.shared.exercise

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TaskTypesTest {
    @Test
    fun aCodeWithTheSameNameInTwoSkillsGetsEachSkillsDescription() {
        assertTrue(TaskTypes.of("listen_write", "word_order").description.startsWith("Listen"))
        assertTrue(TaskTypes.of("grammar", "word_order").description.startsWith("Put words"))
    }

    @Test
    fun anExamsOwnNameForAListeningTaskJoinsTheSharedType() {
        assertEquals("photo_description", TaskTypes.canonical(TaskTypes.LISTENING, "toeic_photographs"))
        assertEquals("Choose the response", TaskTypes.of(TaskTypes.LISTENING, "toefl_choose_response").title)
        assertEquals("toeic_photographs", TaskTypes.canonical("reading", "toeic_photographs"), "only listening has aliases")
    }

    @Test
    fun anUnknownCodeStillGetsAReadableNameAndNoDescription() {
        assertEquals(TaskType("Brand new type", ""), TaskTypes.of("reading", "brand_new_type"))
    }

    @Test
    fun everyListedTypeHasADescription() {
        val missing = TaskTypes.all().flatMap { (area, types) -> types.filterValues { it.description.isBlank() }.keys.map { "$area/$it" } }
        assertEquals(emptyList(), missing)
    }
}
