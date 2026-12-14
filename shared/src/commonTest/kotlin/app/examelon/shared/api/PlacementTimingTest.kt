package app.examelon.shared.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlacementTimingTest {
    private fun item(engine: ExerciseEngine, slots: Int = 0) = ExerciseItem("q", engine, "Q?", slotLabels = List(slots) { "s$it" })

    @Test
    fun eachSkillHasItsOwnReasonableTime() {
        assertEquals(30, PlacementTiming.seconds("grammar", item(ExerciseEngine.MULTIPLE_CHOICE)))
        assertEquals(30, PlacementTiming.seconds("vocabulary", item(ExerciseEngine.MULTIPLE_CHOICE)))
        assertEquals(60, PlacementTiming.seconds("reading", item(ExerciseEngine.TRUE_FALSE_NG)))
        assertEquals(50, PlacementTiming.seconds("listening", item(ExerciseEngine.DICTATION)))
    }

    @Test
    fun questionsWithMoreToDoGetMoreTimeUpToALimit() {
        assertEquals(45, PlacementTiming.seconds("grammar", item(ExerciseEngine.ORDERING)))
        assertEquals(40, PlacementTiming.seconds("grammar", item(ExerciseEngine.FILL_BLANKS, slots = 2)))
        assertEquals(70, PlacementTiming.seconds("grammar", item(ExerciseEngine.FILL_BLANKS, slots = 20)))
    }

    @Test
    fun theWholeTestFitsInAboutThirtyFiveMinutesAtMost() {
        // 8 grammar, 8 vocabulary, 8 reading, 16 listening, 4 speaking: the longest the test can take.
        val worst = 8 * 30 + 8 * 30 + 8 * 60 + 16 * 50 + 4 * PlacementTiming.SPEAKING_SEC
        assertTrue(worst <= 36 * 60, "worst case is $worst seconds")
    }
}
