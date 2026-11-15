package com.examelon.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class SkillTest {
    @Test
    fun hasFiveSkills() {
        assertEquals(5, Skill.entries.size)
    }
}
