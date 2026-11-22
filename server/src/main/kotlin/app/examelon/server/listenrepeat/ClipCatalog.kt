package app.examelon.server.listenrepeat

import app.examelon.shared.api.AccentOption
import app.examelon.shared.api.ClipLength
import app.examelon.shared.api.ClipSummary
import app.examelon.shared.api.FilterOptions
import app.examelon.shared.api.LengthOption
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Clip(
    val id: String,
    val text: String,
    val accent: String,
    val durationMs: Int,
    val source: String,
    val sourceClip: String,
) {
    val length: ClipLength get() = ClipLength.ofWordCount(text.split(' ').count { it.isNotBlank() })
}

private val lenientJson = Json { ignoreUnknownKeys = true }

/** The bundled CC0 clips (see `resources/listen-repeat/README.md`). Audio files are served straight from the classpath. */
class ClipCatalog(val clips: List<Clip>, private val audioLoader: (String) -> ByteArray?) {
    private val byId = clips.associateBy { it.id }

    operator fun get(id: String): Clip? = byId[id]

    fun audio(id: String): ByteArray? = if (id in byId) audioLoader(id) else null

    /** Clips matching the filters (an empty filter means "any"), in a fresh random order. */
    fun shuffledSummaries(accents: Set<String> = emptySet(), lengths: Set<ClipLength> = emptySet()): List<ClipSummary> =
        clips.filter { (accents.isEmpty() || it.accent in accents) && (lengths.isEmpty() || it.length in lengths) }
            .shuffled().map { ClipSummary(it.id, it.durationMs) }

    val filterOptions: FilterOptions = FilterOptions(
        accents = clips.groupingBy { it.accent }.eachCount().map { AccentOption(it.key, it.value) }
            .sortedWith(compareByDescending<AccentOption> { it.count }.thenBy { it.name }),
        lengths = ClipLength.entries.map { l -> LengthOption(l, clips.count { it.length == l }) },
    )

    companion object {
        private const val ROOT = "listen-repeat"

        fun fromResources(): ClipCatalog {
            val loader = ClipCatalog::class.java.classLoader
            val json = requireNotNull(loader.getResourceAsStream("$ROOT/clips.json")) { "$ROOT/clips.json is missing" }
                .use { it.readBytes().decodeToString() }
            val clips = lenientJson.decodeFromString<List<Clip>>(json)
            return ClipCatalog(clips) { id -> loader.getResourceAsStream("$ROOT/audio/$id.mp3")?.use { it.readBytes() } }
        }
    }
}
