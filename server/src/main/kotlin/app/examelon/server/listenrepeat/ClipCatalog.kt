package app.examelon.server.listenrepeat

import app.examelon.shared.api.AccentOption
import app.examelon.shared.api.ClipLength
import app.examelon.shared.api.ClipSummary
import app.examelon.shared.api.FilterOptions
import app.examelon.shared.api.LengthOption
import kotlinx.serialization.Serializable
import app.examelon.server.storage.ListenRepeatKeys
import kotlinx.serialization.json.Json
import app.examelon.server.db.ClipRepository
import app.examelon.server.db.Database
import app.examelon.server.db.JdbcClipRepository

@Serializable
data class Clip(
    val id: String,
    val text: String,
    val accent: String,
    val durationMs: Int,
    val source: String,
    val sourceClip: String,
    /** Object key in the bucket, set in the manifest the migration uploads. */
    val audioKey: String? = null,
) {
    val wordCount: Int get() = text.split(' ').count { it.isNotBlank() }
    val length: ClipLength get() = ClipLength.ofWordCount(wordCount)
}

private val lenientJson = Json { ignoreUnknownKeys = true }

/**
 * The CC0 clips (see `resources/listen-repeat/README.md`).
 *
 * With [publicBaseUrl] set, the audio lives in the R2 bucket and the apps fetch it from there.
 * Without it (local development, tests), audio is served from the classpath.
 */
class ClipCatalog(
    val clips: List<Clip>,
    private val publicBaseUrl: String? = null,
    private val audioLoader: (String) -> ByteArray? = { null },
) {
    private val byId = clips.associateBy { it.id }

    operator fun get(id: String): Clip? = byId[id]

    fun audio(id: String): ByteArray? = if (id in byId) audioLoader(id) else null

    /** The public URL of a clip's audio, or null when audio is not on the CDN. */
    fun audioUrl(id: String): String? {
        val base = publicBaseUrl ?: return null
        val clip = byId[id] ?: return null
        return "$base/${clip.audioKey ?: ListenRepeatKeys.audio(id)}"
    }

    /** Clips matching the filters (an empty filter means "any"), in a fresh random order. */
    fun shuffledSummaries(accents: Set<String> = emptySet(), lengths: Set<ClipLength> = emptySet()): List<ClipSummary> =
        clips.filter { (accents.isEmpty() || it.accent in accents) && (lengths.isEmpty() || it.length in lengths) }
            .shuffled().map { ClipSummary(it.id, it.durationMs, audioUrl(it.id)) }

    val filterOptions: FilterOptions = FilterOptions(
        accents = clips.groupingBy { it.accent }.eachCount().map { AccentOption(it.key, it.value) }
            .sortedWith(compareByDescending<AccentOption> { it.count }.thenBy { it.name }),
        lengths = ClipLength.entries.map { l -> LengthOption(l, clips.count { it.length == l }) },
    )

    companion object {
        private const val ROOT = ListenRepeatKeys.PREFIX

        fun fromResources(): ClipCatalog {
            val loader = ClipCatalog::class.java.classLoader
            val json = requireNotNull(loader.getResourceAsStream("$ROOT/clips.json")) { "$ROOT/clips.json is missing" }
                .use { it.readBytes().decodeToString() }
            val clips = lenientJson.decodeFromString<List<Clip>>(json)
            return ClipCatalog(clips, publicBaseUrl = null) { id -> loader.getResourceAsStream("$ROOT/audio/$id.mp3")?.use { it.readBytes() } }
        }

        const val EXERCISE = "listen-repeat"

        /** The clips in the database, with their audio on the CDN at [publicBaseUrl]. */
        fun fromRepository(repository: ClipRepository, publicBaseUrl: String): ClipCatalog {
            val clips = repository.active(EXERCISE)
            require(clips.isNotEmpty()) { "The clips table has no active $EXERCISE clips. Run :server:migrateAudio first." }
            return ClipCatalog(clips, publicBaseUrl = publicBaseUrl.trimEnd('/'))
        }

        /**
         * Production (`DATABASE_URL` and `R2_PUBLIC_BASE_URL` set): clips from the database, audio from the bucket.
         * Local development without either: the bundled clips. Setting only one of them is a mistake and fails at startup.
         */
        fun fromEnv(): ClipCatalog {
            val cdn = System.getenv("R2_PUBLIC_BASE_URL")?.takeIf { it.isNotBlank() }
            val db = Database.fromEnv()
            if (db == null && cdn == null) return fromResources()
            requireNotNull(db) { "R2_PUBLIC_BASE_URL is set but DATABASE_URL is not" }
            requireNotNull(cdn) { "DATABASE_URL is set but R2_PUBLIC_BASE_URL is not" }
            Database.migrate(db)
            return fromRepository(JdbcClipRepository(db), cdn)
        }
    }
}
