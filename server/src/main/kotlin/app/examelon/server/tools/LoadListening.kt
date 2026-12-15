package app.examelon.server.tools

import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcListeningRepository
import app.examelon.server.data.storage.R2Storage
import app.examelon.server.domain.listening.ListeningBundle
import app.examelon.server.domain.storage.IMMUTABLE
import app.examelon.server.domain.storage.ListeningKeys
import app.examelon.server.domain.storage.ObjectUpload
import app.examelon.server.domain.storage.asciiSafe
import java.io.File
import kotlin.system.exitProcess

private fun contentType(name: String) = when (name.substringAfterLast('.').lowercase()) {
    "mp3" -> "audio/mpeg"
    "m4a", "mp4" -> "audio/mp4"
    "ogg", "opus" -> "audio/ogg"
    "wav" -> "audio/wav"
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    "webp" -> "image/webp"
    else -> "application/octet-stream"
}

/**
 * Loads a folder of listening content (`listening.json` and `audio/`) into R2 and the database. Safe to run again:
 * objects are overwritten with the same content and rows are updated. Content that fails the quality gate is refused.
 * `--dry-run` checks the folder and lists what would be uploaded. Needs the `R2_*` and `DATABASE_*` settings otherwise.
 *
 * `./gradlew :server:loadListening -Pdir=/path/to/folder [-PdryRun]`
 */
fun main(args: Array<String>) {
    val dryRun = "--dry-run" in args
    // Development: record the rows only; the audio is served from wherever CDN_BASE_URL points (for example a local folder).
    val noUpload = "--no-upload" in args
    val folder = args.indexOf("--dir").takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }?.let(::File)
    if (folder == null || !File(folder, "listening.json").isFile) {
        System.err.println("Usage: --dir FOLDER [--dry-run]; the folder needs listening.json and audio/")
        exitProcess(1)
    }
    val bundle = ListeningBundle.parse(File(folder, "listening.json").readText())
    val problems = bundle.problems(built = true) +
        bundle.passages.mapNotNull { p -> p.audio?.takeIf { !File(folder, "audio/$it").isFile }?.let { "Passage ${p.id}: audio/$it is missing" } } +
        bundle.passages.mapNotNull { p -> p.image?.takeIf { !File(folder, "images/$it").isFile }?.let { "Passage ${p.id}: images/$it is missing" } }
    if (problems.isNotEmpty()) {
        problems.forEach { System.err.println("- $it") }
        System.err.println("Not loaded: ${problems.size} problem(s).")
        exitProcess(1)
    }
    if (dryRun) {
        bundle.passages.forEach { println("${ListeningKeys.audio(it.audio!!)} (${File(folder, "audio/${it.audio}").length() / 1024} KB, ${it.questions.size} questions)") }
        println("Dry run: ${bundle.passages.size} recordings and ${bundle.tests.size} tests are fine, nothing uploaded.")
        return
    }
    val db = Database.fromEnv() ?: run {
        System.err.println("Missing environment variables: DATABASE_URL (and DATABASE_USER, DATABASE_PASSWORD)")
        exitProcess(1)
    }
    val storage = if (noUpload) null else try {
        R2Storage.fromEnv()
    } catch (e: IllegalArgumentException) {
        System.err.println(e.message)
        exitProcess(1)
    }
    Database.migrate(db)
    val repository = JdbcListeningRepository(db)
    storage?.use {
        bundle.passages.forEach { p ->
            val bytes = File(folder, "audio/${p.audio}").readBytes()
            val audio = p.audio!!
            val key = ListeningKeys.audio(audio)
            println("$key (${bytes.size / 1024} KB)")
            storage.put(ObjectUpload(key, bytes, contentType(audio), IMMUTABLE, mapOf("passage-id" to p.id, "accent" to asciiSafe(p.accent))))
            p.image?.let { img ->
                val imageKey = ListeningKeys.image(img)
                println(imageKey)
                storage.put(ObjectUpload(imageKey, File(folder, "images/$img").readBytes(), contentType(img), IMMUTABLE, mapOf("passage-id" to p.id)))
            }
        }
    }
    bundle.storedPassages(imageKey = { p -> p.image?.let(ListeningKeys::image) }) { ListeningKeys.audio(it.audio!!) }.forEach(repository::savePassage)
    bundle.storedQuestions().forEach(repository::saveQuestion)
    bundle.storedTests().forEach(repository::saveTest)
    db.close()
    println("Done: ${bundle.passages.size} recordings and ${bundle.tests.size} tests loaded.")
}
