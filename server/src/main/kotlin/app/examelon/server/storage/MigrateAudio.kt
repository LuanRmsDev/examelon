package app.examelon.server.storage

import app.examelon.server.listenrepeat.Clip
import app.examelon.server.listenrepeat.ClipCatalog
import app.examelon.server.db.Database
import app.examelon.server.db.JdbcClipRepository
import kotlin.system.exitProcess

/** Bucket layout shared by the loader and the dashboard. */
object ListenRepeatKeys {
    const val PREFIX = "listen-repeat"
    fun audio(id: String) = "$PREFIX/audio/$id.mp3"
}

/** Copy of the clip's metadata stored on the object (`x-amz-meta-*`). The database is the source of truth; this only makes the file self-describing. */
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
 * Needs the `R2_*` write settings and `DATABASE_*`. `--dry-run` only lists what would be uploaded. `--dir FOLDER` loads another set of clips.
 * How to run it on a server: docs/engineering/environment-setup.md, "Load the catalog".
 */
fun main(args: Array<String>) {
    val dryRun = "--dry-run" in args
    // `--dir FOLDER` loads clips from a folder (clips.json and audio/<id>.mp3) instead of the 200 bundled in the jar.
    val folder = args.indexOf("--dir").takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }
    val catalog = if (folder != null) ClipCatalog.fromDirectory(java.io.File(folder)) else ClipCatalog.fromResources()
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
