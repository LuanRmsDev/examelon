package app.examelon.domain.practice

import kotlin.test.Test
import kotlin.test.assertEquals

class TaskTypeOrderTest {
    private val types = listOf("a" to listOf("toefl_ibt"), "b" to listOf("ielts_academic"), "c" to listOf("ielts_academic", "pte_academic"), "d" to emptyList())

    @Test
    fun theTargetExamsTypesComeFirstAndTheRestKeepTheirOrder() {
        assertEquals(listOf("b", "c", "a", "d"), types.targetExamFirst("ielts_academic") { it.second }.map { it.first })
    }

    @Test
    fun noTargetOrNoExamKeepsTheOrder() {
        for (target in listOf(null, "", "none")) assertEquals(listOf("a", "b", "c", "d"), types.targetExamFirst(target) { it.second }.map { it.first })
    }
}
