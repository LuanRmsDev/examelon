package app.examelon.server

import app.examelon.server.speaking.SpeakingBundle
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The prompts kept in git must pass the same gate the dashboard applies on import. */
class SpeakingContentFileTest {
    private val file = File("../content/speaking/speaking.json")

    @Test
    fun theShippedPromptsPassTheQualityGate() {
        assertTrue(file.exists(), "content/speaking/speaking.json is missing (tests run from server/)")
        val bundle = SpeakingBundle.parse(file.readText())
        assertEquals(emptyList(), bundle.problems())
        assertTrue(bundle.prompts.count { it.task == "read_aloud" } >= 15)
        assertTrue(bundle.prompts.count { it.task == "speak_topic" } >= 15)
    }
}
