package app.examelon.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class ExamLabelsTest {
    @Test fun knownCodesGetTheirNames() {
        assertEquals("TOEFL iBT", examLabel("toefl_ibt"))
        assertEquals("PTE Academic", examLabel("pte_academic"))
    }

    @Test fun anUnknownCodeIsShownNotDropped() {
        assertEquals("NEW EXAM", examLabel("new_exam"))
    }

    @Test fun ieltsVariantsCollapseAndOrderIsKept() {
        assertEquals(listOf("IELTS", "TOEFL iBT", "PTE Academic"), examLabels(listOf("ielts_academic", "ielts_general", "toefl_ibt", "pte_academic")))
        assertEquals(emptyList(), examLabels(emptyList()))
    }
}
