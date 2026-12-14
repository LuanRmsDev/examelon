package app.examelon.server.tools

import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcExerciseRepository
import app.examelon.server.domain.exercises.ExerciseBundle
import app.examelon.server.domain.exercises.StoredSet
import app.examelon.shared.api.ExerciseSkill
import java.io.File
import kotlin.system.exitProcess

/**
 * Development: loads every `*.json` exercise file of a folder into the database named by `DATABASE_URL`, as published, so a local
 * server has content to serve. Content that fails the quality gate is refused as a whole. In production use the dashboard's import.
 *
 * `./gradlew :server:loadExercises -Pdir=content/exercises`
 */
fun main(args: Array<String>) {
    val folder = args.indexOf("--dir").takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }?.let(::File)
    if (folder == null || !folder.isDirectory) {
        System.err.println("Usage: --dir FOLDER (a folder of exercise .json files)")
        exitProcess(1)
    }
    val bundles = folder.listFiles { f -> f.extension == "json" }.orEmpty().sortedBy { it.name }.map { it to ExerciseBundle.parse(it.readText()) }
    val problems = bundles.flatMap { (file, b) -> b.problems().map { "${file.name}: $it" } }
    if (problems.isNotEmpty()) {
        problems.take(20).forEach { System.err.println("- $it") }
        System.err.println("Not loaded: ${problems.size} problem(s).")
        exitProcess(1)
    }
    val db = Database.fromEnv() ?: run {
        System.err.println("Missing environment variables: DATABASE_URL (and DATABASE_USER, DATABASE_PASSWORD)")
        exitProcess(1)
    }
    Database.migrate(db)
    val repository = JdbcExerciseRepository(db)
    var count = 0
    for ((_, bundle) in bundles) for (f in bundle.sets) {
        repository.saveSet(StoredSet(f.id, requireNotNull(ExerciseSkill.fromWire(f.skill)), f.title.trim(), f.topic, f.level, f.exams.distinct(), f.instructions.trim(), f.passage?.trim()?.ifEmpty { null }, f.timeLimitSec, f.items, "published"))
        count++
    }
    db.close()
    println("Done: $count sets loaded from ${bundles.size} files.")
}
