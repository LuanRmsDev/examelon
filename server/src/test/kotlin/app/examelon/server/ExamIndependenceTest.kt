package app.examelon.server

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** `exams/README.md`: an exam's code never refers to another exam's. Each exam is a package under `shared/.../exam/` and `server/domain/.../mock/`. */
class ExamIndependenceTest {
    private val roots = listOf(
        "../shared/src/commonMain/kotlin/app/examelon/shared/exam" to "app.examelon.shared.exam",
        "../server/domain/src/main/kotlin/app/examelon/server/domain/mock" to "app.examelon.server.domain.mock",
    )

    @Test
    fun noExamImportsAnotherExam() {
        var checked = 0
        for ((path, pkg) in roots) {
            val dirs = File(path).listFiles { f -> f.isDirectory }.orEmpty()
            for (dir in dirs) for (file in dir.walkTopDown().filter { it.extension == "kt" }) {
                checked++
                val others = dirs.filter { it != dir }.map { "$pkg.${it.name}" }
                val bad = file.readLines().filter { it.startsWith("import ") }.filter { line -> others.any { line.removePrefix("import ").startsWith("$it.") || line.removePrefix("import ") == it } }
                assertEquals(emptyList(), bad, "${file.name} in ${dir.name} imports another exam")
            }
        }
        assertTrue(checked > 0, "found no exam packages: the paths in this test are out of date")
    }
}
