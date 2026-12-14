package app.examelon.server.listenrepeat

import app.examelon.shared.api.AccentOption
import app.examelon.shared.api.ClipLength
import app.examelon.shared.api.ClipListResponse
import app.examelon.shared.api.ClipSummary
import app.examelon.shared.api.FilterOptions
import app.examelon.shared.api.LengthOption
import kotlinx.serialization.Serializable
import app.examelon.server.storage.ListenRepeatKeys
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.time.Instant
import app.examelon.server.db.ClipRepository

@Serializable
data class Clip(
    val id: String,
    val text: String,
    val accent: String,
    val durationMs: Int,
    val source: String,
    val sourceClip: String,
    /** Object key in the bucket. Null for the bundled clips, whose key follows from the id. */
    val audioKey: String? = null,
    /** [VOICE_HUMAN] (a recording of a real person) or [VOICE_SYNTHETIC] (text-to-speech). */
    val voice: String = VOICE_HUMAN,
) {
    val synthetic: Boolean get() = voice == VOICE_SYNTHETIC
    val wordCount: Int get() = text.split(' ').count { it.isNotBlank() }
    val length: ClipLength get() = ClipLength.ofWordCount(wordCount)
}

const val VOICE_HUMAN = "human"
const val VOICE_SYNTHETIC = "synthetic"
val VOICES = setOf(VOICE_HUMAN, VOICE_SYNTHETIC)

private val lenientJson = Json { ignoreUnknownKeys = true }

/**
 * The clips the apps can play. [refresh] swaps in a fresh list atomically, so readers never see a half-loaded one.
 *
 * With [publicBaseUrl] the audio is on the CDN and the apps fetch it from there; without it (local development,
 * tests) it is read from the classpath.
 */
class ClipCatalog(
    initial: List<Clip>,
    private val publicBaseUrl: String? = null,
    private val reload: (() -> List<Clip>)? = null,
    private val audioLoader: (String) -> ByteArray? = { null },
) {
    private class Snapshot(val clips: List<Clip>, val loadedAt: Instant) {
        val byId = clips.associateBy { it.id }
        val filterOptions = FilterOptions(
            accents = clips.groupingBy { it.accent }.eachCount().map { AccentOption(it.key, it.value) }
                .sortedWith(compareByDescending<AccentOption> { it.count }.thenBy { it.name }),
            lengths = ClipLength.entries.map { l -> LengthOption(l, clips.count { it.length == l }) },
        )
    }

    @Volatile
    private var snapshot = Snapshot(initial, Instant.now())

    val clips: List<Clip> get() = snapshot.clips
    val filterOptions: FilterOptions get() = snapshot.filterOptions
    val loadedAt: Instant get() = snapshot.loadedAt
    val canRefresh: Boolean get() = reload != null

    operator fun get(id: String): Clip? = snapshot.byId[id]

    fun audio(id: String): ByteArray? = if (id in snapshot.byId) audioLoader(id) else null

    /** Re-reads the clips. Returns false when the catalog has no source to reload from. */
    fun refresh(): Boolean {
        val load = reload ?: return false
        snapshot = Snapshot(load(), Instant.now())
        return true
    }

    /** The public URL of a clip's audio, or null when audio is not on the CDN. */
    fun audioUrl(id: String): String? {
        val base = publicBaseUrl ?: return null
        val clip = snapshot.byId[id] ?: return null
        return "$base/${clip.audioKey ?: ListenRepeatKeys.audio(id)}"
    }

    /**
     * One batch of a practice session. The order depends only on [seed] and the filtered clips, so asking again
     * with the same seed and the next offset continues where the last batch ended, without the server keeping state.
     * (A catalog change in between can shift the order slightly; the app tolerates a repeat or a skip.)
     */
    fun page(accents: Set<String>, lengths: Set<ClipLength>, seed: Long, offset: Int, limit: Int): ClipListResponse {
        val matching = snapshot.clips.filter { (accents.isEmpty() || it.accent in accents) && (lengths.isEmpty() || it.length in lengths) }
            .sortedBy { it.id }.shuffled(java.util.Random(seed))
        val from = offset.coerceIn(0, matching.size)
        val to = (from + limit).coerceAtMost(matching.size)
        return ClipListResponse(
            clips = matching.subList(from, to).map { ClipSummary(it.id, it.durationMs, audioUrl(it.id)) },
            seed = seed, total = matching.size, nextOffset = to.takeIf { it < matching.size },
        )
    }

    companion object {
        const val DEFAULT_PAGE = 10
        const val MAX_PAGE = 50
        private const val ROOT = ListenRepeatKeys.PREFIX

        fun fromResources(): ClipCatalog {
            val loader = ClipCatalog::class.java.classLoader
            val json = requireNotNull(loader.getResourceAsStream("$ROOT/clips.json")) { "$ROOT/clips.json is missing" }
                .use { it.readBytes().decodeToString() }
            val clips = lenientJson.decodeFromString<List<Clip>>(json)
            return ClipCatalog(clips, publicBaseUrl = null, audioLoader = { id -> loader.getResourceAsStream("$ROOT/audio/$id.mp3")?.use { it.readBytes() } })
        }

        /** Clips kept in a folder outside the jar: `clips.json` and `audio/<id>.mp3`. Used to load big batches into the database. */
        fun fromDirectory(dir: java.io.File): ClipCatalog {
            val clips = lenientJson.decodeFromString<List<Clip>>(java.io.File(dir, "clips.json").readText())
            return ClipCatalog(clips, publicBaseUrl = null, audioLoader = { id -> java.io.File(dir, "audio/$id.mp3").takeIf { it.isFile }?.readBytes() })
        }

        const val EXERCISE = "listen-repeat"

        fun fromRepository(repository: ClipRepository, publicBaseUrl: String): ClipCatalog {
            val clips = repository.active(EXERCISE)
            // A new install starts empty and is loaded from inside the running server (docs/engineering/environment-setup.md, "Load the catalog"),
            // so an empty table must not stop it from starting.
            if (clips.isEmpty()) LoggerFactory.getLogger(ClipCatalog::class.java).warn("The clips table has no active {} clips", EXERCISE)
            return ClipCatalog(clips, publicBaseUrl = publicBaseUrl.trimEnd('/'), reload = { repository.active(EXERCISE) })
        }
    }
}
