package app.examelon.server.tools

import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcClipRepository
import app.examelon.server.data.jdbc.JdbcExerciseRepository
import app.examelon.server.data.jdbc.JdbcSpeakingRepository
import app.examelon.server.domain.exercises.ExerciseBundle
import app.examelon.server.domain.exercises.StoredSet
import app.examelon.server.domain.listenrepeat.ClipCatalog
import app.examelon.server.domain.speaking.SpeakingBundle
import app.examelon.server.domain.speaking.StoredPrompt
import app.examelon.server.domain.storage.ListenRepeatKeys
import app.examelon.server.domain.storage.withAudioKey
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.SpeakingTask
import java.io.File
import kotlin.system.exitProcess

/**
 * Development: fills the database named by `DATABASE_URL` from the files in git, as published, so a local server has something to
 * serve. Everything is checked by the same quality gate as the dashboard's import first, and refused as a whole on a problem.
 * In production use the dashboard's import (or the import token); this never touches R2.
 *
 * - `--exercises DIR`  every `*.json` exercise file of DIR
 * - `--speaking DIR`   every `*.json` speaking prompt file of DIR
 * - `--clips`          the 200 bundled listen & repeat clips; with `--audio-to DIR` their audio is copied to DIR/listen-repeat/audio/ for a local file server
 *
 * `./gradlew :server:loadContent -Pexercises=$PWD/content/exercises -Pspeaking=$PWD/content/speaking -Pclips -PaudioTo=/some/dir`
 */
fun main(args: Array<String>) {
    fun option(name: String) = args.indexOf(name).takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }?.let(::File)
    fun jsonFiles(dir: File) = dir.listFiles { f -> f.extension == "json" }.orEmpty().sortedBy { it.name }
    val exercises = option("--exercises")?.also { require(it.isDirectory) { "--exercises needs a folder" } }?.let { dir -> jsonFiles(dir).map { it to ExerciseBundle.parse(it.readText()) } }
    val speaking = option("--speaking")?.also { require(it.isDirectory) { "--speaking needs a folder" } }?.let { dir -> jsonFiles(dir).map { it to SpeakingBundle.parse(it.readText()) } }
    val withClips = "--clips" in args
    if (exercises == null && speaking == null && !withClips) {
        System.err.println("Usage: [--exercises DIR] [--speaking DIR] [--clips [--audio-to DIR]]")
        exitProcess(1)
    }
    val problems = exercises.orEmpty().flatMap { (file, b) -> b.problems().map { "${file.name}: $it" } } +
        speaking.orEmpty().flatMap { (file, b) -> b.problems().map { "${file.name}: $it" } }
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
    exercises?.let { files ->
        val repository = JdbcExerciseRepository(db)
        val sets = files.flatMap { it.second.sets }
        sets.forEach { f ->
            repository.saveSet(StoredSet(f.id, requireNotNull(ExerciseSkill.fromWire(f.skill)), f.title.trim(), f.topic, f.level, f.exams.distinct(), f.instructions.trim(), f.passage?.trim()?.ifEmpty { null }, f.timeLimitSec, f.items, "published"))
        }
        println("${sets.size} exercise sets loaded from ${files.size} files.")
    }
    speaking?.let { files ->
        val repository = JdbcSpeakingRepository(db)
        val prompts = files.flatMap { it.second.prompts }
        prompts.forEach { p ->
            repository.savePrompt(StoredPrompt(p.id, requireNotNull(SpeakingTask.fromWire(p.task)), p.title.trim(), p.text.trim(), p.level, p.exams.distinct(), p.prepSeconds, p.responseSeconds, "published", p.answers.map { it.trim() }))
        }
        println("${prompts.size} speaking prompts loaded from ${files.size} files.")
    }
    if (withClips) {
        val catalog = ClipCatalog.fromResources()
        val repository = JdbcClipRepository(db)
        val copyTo = option("--audio-to")
        catalog.clips.forEach { clip ->
            if (copyTo != null) File(copyTo, ListenRepeatKeys.audio(clip.id)).also { it.parentFile.mkdirs() }.writeBytes(requireNotNull(catalog.audio(clip.id)) { "Missing audio for ${clip.id}" })
            repository.save(clip.withAudioKey(), ClipCatalog.EXERCISE, skill = "speaking", language = "en", license = "CC0-1.0")
        }
        println("${catalog.clips.size} clips recorded" + (copyTo?.let { ", audio copied to $it" } ?: ", no audio copied") + ".")
    }
    db.close()
}
