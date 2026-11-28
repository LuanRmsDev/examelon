package app.examelon.server.storage

import app.examelon.server.listenrepeat.Clip
import app.examelon.server.listenrepeat.ClipCatalog
import app.examelon.server.db.Database
import app.examelon.server.db.JdbcClipRepository
import kotlin.system.exitProcess

/** Bucket layout shared by the uploader and the server. */
object ListenRepeatKeys {
    const val PREFIX = "listen-repeat"
    fun audio(id: String) = "$PREFIX/audio/$id.mp3"
}

/** The metadata stored on each audio object, so a file is self-describing even outside the manifest. */
fun Clip.objectMetadata(license: String = "CC0-1.0"): Map<String, String> = mapOf(
    "clip-id" to id,
    "skill" to "speaking",
    "exercise" to "listen-repeat",
    "language" to "en",
    "accent" to accent,
    "length" to length.name.lowercase(),
    "word-count" to wordCount.toString(),
    "duration-ms" to durationMs.toString(),
    "text" to text,
    "source" to source,
    "source-clip" to sourceClip,
    "license" to license,
).mapValues { asciiSafe(it.value) }

/** The clip as stored in the database: the same data plus where its audio lives. */
fun Clip.withAudioKey(): Clip = copy(audioKey = ListenRepeatKeys.audio(id))

const val IMMUTABLE = "public, max-age=31536000, immutable"

/**
 * One-off migration: uploads the bundled clips (`resources/listen-repeat`) to R2 and records each one in the
 * `clips` table. Safe to run again: objects are overwritten with the same content and rows are updated.
 *
 * `./gradlew :server:migrateAudio` (add `-PdryRun` to only list what would be uploaded).
 * Needs R2_ACCOUNT_ID, R2_ACCESS_KEY_ID, R2_SECRET_ACCESS_KEY, R2_BUCKET, DATABASE_URL, DATABASE_USER, DATABASE_PASSWORD.
 */
fun main(args: Array<String>) {
    val dryRun = "--dry-run" in args
    val catalog = ClipCatalog.fromResources()
    val db = if (dryRun) null else Database.fromEnv()
    if (!dryRun && db == null) {
        System.err.println("Missing environment variables: DATABASE_URL (and DATABASE_USER, DATABASE_PASSWORD)")
        exitProcess(1)
    }
    val storage = if (dryRun) null else try {
        R2Storage.fromEnv()
    } catch (e: IllegalArgumentException) {
        System.err.println(e.message)
        exitProcess(1)
    }
    val repository = db?.let { Database.migrate(it); JdbcClipRepository(it) }
    storage.use {
        catalog.clips.forEachIndexed { index, clip ->
            val bytes = requireNotNull(catalog.audio(clip.id)) { "Missing audio for ${clip.id}" }
            val upload = ObjectUpload(ListenRepeatKeys.audio(clip.id), bytes, "audio/mpeg", IMMUTABLE, clip.objectMetadata())
            println("[${index + 1}/${catalog.clips.size}] ${upload.key} (${bytes.size / 1024} KB, ${clip.accent}, ${clip.length.name.lowercase()})")
            storage?.put(upload)
            repository?.save(clip.withAudioKey(), ClipCatalog.EXERCISE, skill = "speaking", language = "en", license = "CC0-1.0")
        }
    }
    db?.close()
    println(if (dryRun) "Dry run: nothing uploaded." else "Done: ${catalog.clips.size} clips uploaded and recorded.")
}
