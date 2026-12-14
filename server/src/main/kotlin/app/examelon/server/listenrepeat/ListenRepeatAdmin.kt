package app.examelon.server.listenrepeat

import app.examelon.server.admin.AdminException
import app.examelon.server.admin.DeleteResponse
import app.examelon.server.admin.ClipDto
import app.examelon.server.admin.CountDto
import app.examelon.server.admin.FeatureCard
import app.examelon.server.admin.FeatureSummary
import app.examelon.server.admin.EditRequest
import app.examelon.server.db.AuditLog
import app.examelon.server.db.ClipAdminRepository
import app.examelon.server.db.ClipQuery
import app.examelon.server.db.ClipRow
import app.examelon.server.db.Page
import app.examelon.server.listenrepeat.Clip
import app.examelon.server.listenrepeat.ClipCatalog
import app.examelon.server.storage.IMMUTABLE
import app.examelon.server.storage.ListenRepeatKeys
import app.examelon.server.storage.Mp3
import app.examelon.server.storage.ObjectStore
import app.examelon.server.storage.ObjectUpload
import app.examelon.server.storage.StorageUsage
import app.examelon.server.storage.objectMetadata
import app.examelon.shared.api.ClipLength
import io.ktor.http.HttpStatusCode
import org.slf4j.LoggerFactory
import java.security.MessageDigest
import java.time.Clock
import java.time.Instant
import java.util.concurrent.atomic.AtomicReference


private fun bad(message: String): Nothing = throw AdminException(HttpStatusCode.BadRequest, message)
private fun conflict(message: String): Nothing = throw AdminException(HttpStatusCode.Conflict, message)
private fun missing(): Nothing = throw AdminException(HttpStatusCode.NotFound, "That clip does not exist")

class NewClip(
    val audio: ByteArray,
    val fileName: String?,
    val text: String,
    val accent: String,
    val license: String?,
    val source: String?,
    val allowDuplicateText: Boolean,
    val voice: String? = null,
)

/** Everything the dashboard can do to the listen & repeat content. Each change is audited and reaches the apps at once. */
class ListenRepeatAdmin(
    private val clips: ClipAdminRepository,
    private val audit: AuditLog,
    private val store: ObjectStore,
    private val catalog: ClipCatalog,
    private val publicBaseUrl: String,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val log = LoggerFactory.getLogger(ListenRepeatAdmin::class.java)
    private val exercise = ClipCatalog.EXERCISE
    private val usageCache = AtomicReference<Pair<Instant, StorageUsage?>?>(null)

    fun card(): FeatureCard {
        val stats = clips.stats(exercise)
        return FeatureCard(exercise, NAME, DESCRIPTION, "Speaking", stats.total, stats.active)
    }

    fun summary(): FeatureSummary {
        val stats = clips.stats(exercise)
        val usage = storageUsage()
        return FeatureSummary(
            id = exercise, name = NAME, description = DESCRIPTION, skill = "Speaking",
            total = stats.total, active = stats.active, inactive = stats.total - stats.active,
            byAccent = stats.byAccent.map { CountDto(it.name, it.count) },
            byLength = stats.byLength.map { CountDto(it.name, it.count) },
            byLicense = stats.byLicense.map { CountDto(it.name, it.count) },
            avgDurationMs = stats.avgDurationMs, lastUpdated = stats.lastUpdated?.toString(),
            storageObjects = usage?.objects, storageBytes = usage?.bytes,
            catalogClips = catalog.clips.size, catalogLoadedAt = catalog.loadedAt.toString(),
            publicBaseUrl = publicBaseUrl,
            rules = listOf(
                "MP3 (MPEG Layer III) only, up to 2 MB and between 0.5 and 15 seconds.",
                "Every clip needs its exact transcript, an accent and a license.",
                "Length is worked out from the word count: up to 5 words is short, 6 to 8 medium, 9 or more long.",
                "Audio files are cached for a year, so changing the audio creates a new file instead of overwriting.",
                "Deleting a clip removes its row and its audio file for good.",
                "Changes reach the apps right away; the catalog also re-reads the database every 5 minutes.",
            ),
        )
    }

    fun list(query: ClipQuery): Page<ClipDto> {
        val page = clips.list(exercise, query)
        return Page(page.items.map(::dto), page.total, page.page, page.pageSize)
    }

    fun accents(): List<String> = clips.stats(exercise).byAccent.map { it.name }.sorted()

    fun create(actor: String, ip: String?, input: NewClip): ClipDto {
        val text = cleanText(input.text)
        val accent = cleanAccent(input.accent)
        val license = cleanLicense(input.license ?: DEFAULT_LICENSE)
        val source = cleanSource(input.source ?: DEFAULT_SOURCE)
        val voice = cleanVoice(input.voice ?: VOICE_HUMAN)
        val file = checkAudio(input.audio)
        val existing = clips.all(exercise)
        existing.firstOrNull { it.checksum == file.checksum }?.let { conflict("This exact audio is already in the catalog as ${it.id}") }
        if (!input.allowDuplicateText) existing.firstOrNull { normalize(it.text) == normalize(text) }
            ?.let { conflict("The same sentence already exists as ${it.id}. Tick \"allow duplicate sentence\" if that is intended") }

        var id = nextId(existing)
        val key = ListenRepeatKeys.audio(id)
        val words = wordCount(text)
        val row = ClipRow(
            id = id, exercise = exercise, text = text, accent = accent, length = ClipLength.ofWordCount(words).name.lowercase(),
            wordCount = words, durationMs = file.durationMs, audioKey = key, source = source, sourceClip = safeFileName(input.fileName),
            license = license, active = true, checksum = file.checksum, createdAt = clock.instant(), updatedAt = clock.instant(), updatedBy = actor, voice = voice,
        )
        putAudio(key, input.audio, row)
        try {
            clips.insert(row)
        } catch (e: Exception) {
            runCatching { store.delete(key) }
            log.error("Could not save clip $id", e)
            throw AdminException(HttpStatusCode.InternalServerError, "The clip could not be saved. Try again")
        }
        catalog.refresh()
        audit.record(actor, "clip.create", id, """{"accent":${js(accent)},"voice":${js(voice)},"license":${js(license)},"durationMs":${file.durationMs},"bytes":${input.audio.size}}""", ip)
        return dto(clips.get(row.id) ?: row)
    }

    fun edit(actor: String, ip: String?, id: String, edit: EditRequest): ClipDto {
        val current = clips.get(id) ?: missing()
        val text = edit.text?.let(::cleanText) ?: current.text
        val accent = edit.accent?.let(::cleanAccent) ?: current.accent
        val license = edit.license?.let(::cleanLicense) ?: current.license
        val source = edit.source?.let(::cleanSource) ?: current.source
        val voice = edit.voice?.let(::cleanVoice) ?: current.voice
        if (text != current.text) clips.all(exercise).firstOrNull { it.id != id && normalize(it.text) == normalize(text) }
            ?.let { conflict("The same sentence already exists as ${it.id}") }
        val words = wordCount(text)
        val length = ClipLength.ofWordCount(words).name.lowercase()
        clips.updateDetails(id, text, accent, length, words, license, source, voice, actor)
        catalog.refresh()
        val changed = listOfNotNull(
            "text".takeIf { text != current.text }, "accent".takeIf { accent != current.accent },
            "license".takeIf { license != current.license }, "source".takeIf { source != current.source }, "voice".takeIf { voice != current.voice },
        )
        audit.record(actor, "clip.edit", id, """{"changed":[${changed.joinToString(",") { js(it) }}],"before":${js(current.text)},"after":${js(text)}}""", ip)
        return dto(clips.get(id) ?: missing())
    }

    fun replaceAudio(actor: String, ip: String?, id: String, audio: ByteArray): ClipDto {
        val current = clips.get(id) ?: missing()
        val file = checkAudio(audio)
        clips.all(exercise).firstOrNull { it.id != id && it.checksum == file.checksum }?.let { conflict("This exact audio belongs to ${it.id}") }
        if (current.checksum == file.checksum) conflict("That is the same audio the clip already has")
        // A new name every time: the old file is cached for a year, so overwriting it would never reach listeners.
        val key = "${ListenRepeatKeys.PREFIX}/audio/$id-${file.checksum.take(8)}.mp3"
        putAudio(key, audio, current.copy(durationMs = file.durationMs))
        clips.replaceAudio(id, key, file.durationMs, file.checksum, actor)
        catalog.refresh()
        val oldDeleted = current.audioKey != key && runCatching { store.delete(current.audioKey) }.onFailure { log.warn("Could not delete ${current.audioKey}", it) }.isSuccess
        audit.record(actor, "clip.replace_audio", id, """{"from":${js(current.audioKey)},"to":${js(key)},"oldFileDeleted":$oldDeleted}""", ip)
        return dto(clips.get(id) ?: missing())
    }

    fun setActive(actor: String, ip: String?, ids: List<String>, active: Boolean): Int {
        val unique = ids.distinct()
        if (unique.isEmpty()) bad("Pick at least one clip")
        if (unique.size > 200) bad("Pick at most 200 clips at a time")
        val changed = clips.setActive(unique, active, actor)
        catalog.refresh()
        audit.record(actor, if (active) "clip.activate" else "clip.deactivate", unique.singleOrNull() ?: "${unique.size} clips", """{"ids":[${unique.take(50).joinToString(",") { js(it) }}],"changed":$changed}""", ip)
        return changed
    }

    /** Removes the clip for good: the database row first, so no app can be handed a link, then the audio file. */
    fun delete(actor: String, ip: String?, id: String): DeleteResponse {
        val row = clips.get(id) ?: missing()
        clips.delete(id)
        catalog.refresh()
        val fileDeleted = runCatching { store.delete(row.audioKey) }.onFailure { log.error("Clip $id was removed but ${row.audioKey} could not be", it) }.isSuccess
        audit.record(actor, "clip.delete", id, """{"text":${js(row.text)},"accent":${js(row.accent)},"audioKey":${js(row.audioKey)},"fileDeleted":$fileDeleted}""", ip)
        return DeleteResponse(id, fileDeleted)
    }

    fun refreshCatalog(actor: String, ip: String?): Int {
        if (!catalog.refresh()) throw AdminException(HttpStatusCode.Conflict, "This server is not reading the catalog from the database")
        audit.record(actor, "catalog.refresh", null, """{"clips":${catalog.clips.size}}""", ip)
        return catalog.clips.size
    }

    private class AudioFile(val durationMs: Int, val checksum: String)

    private fun checkAudio(audio: ByteArray): AudioFile {
        if (audio.isEmpty()) bad("Choose an MP3 file")
        if (audio.size > MAX_AUDIO_BYTES) bad("The file is larger than 2 MB")
        val duration = Mp3.durationMs(audio) ?: bad("That is not a valid MP3 file (MPEG Layer III)")
        if (duration !in MIN_MS..MAX_MS) bad("The audio must be between 0.5 and 15 seconds, this one is ${duration / 1000.0} s")
        return AudioFile(duration, sha256(audio))
    }

    private fun putAudio(key: String, audio: ByteArray, row: ClipRow) {
        val asClip = Clip(row.id, row.text, row.accent, row.durationMs, row.source, row.sourceClip, key, row.voice)
        try {
            store.put(ObjectUpload(key, audio, "audio/mpeg", IMMUTABLE, asClip.objectMetadata(row.license)))
        } catch (e: Exception) {
            log.error("Upload of $key failed", e)
            throw AdminException(HttpStatusCode.BadGateway, "The storage did not accept the file. Try again")
        }
    }

    private fun nextId(existing: List<ClipRow>): String {
        val max = existing.mapNotNull { Regex("^lr-(\\d+)$").matchEntire(it.id)?.groupValues?.get(1)?.toIntOrNull() }.maxOrNull() ?: 0
        return "lr-%03d".format(max + 1)
    }

    private fun storageUsage(): StorageUsage? {
        val now = clock.instant()
        usageCache.get()?.let { (at, value) -> if (now.isBefore(at.plusSeconds(60))) return value }
        val value = runCatching { store.usage("${ListenRepeatKeys.PREFIX}/") }.onFailure { log.warn("Could not read storage usage", it) }.getOrNull()
        usageCache.set(now to value)
        return value
    }

    private fun dto(r: ClipRow) = ClipDto(
        r.id, r.text, r.accent, r.length, r.wordCount, r.durationMs, "${publicBaseUrl.trimEnd('/')}/${r.audioKey}", r.source, r.sourceClip,
        r.license, r.active, r.createdAt.toString(), r.updatedAt.toString(), r.updatedBy, r.voice,
    )

    companion object {
        const val NAME = "Listen & repeat"
        const val DESCRIPTION = "Learners hear a short English sentence, repeat it, and get a score and word-by-word feedback. " +
            "Each clip is one recording, its transcript and the accent of the speaker."
        const val DEFAULT_LICENSE = "CC0-1.0"
        const val DEFAULT_SOURCE = "manual"
        const val MAX_AUDIO_BYTES = 2 * 1024 * 1024
        private const val MIN_MS = 500
        private const val MAX_MS = 15_000

        fun wordCount(text: String) = text.split(' ').count { it.isNotBlank() }

        /** For spotting the same sentence typed twice: case, punctuation and spacing do not count. */
        fun normalize(text: String) = text.lowercase().replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()

        fun cleanText(raw: String): String {
            val text = raw.trim().replace(Regex("\\s+"), " ")
            if (text.length !in 3..300) bad("The sentence must have between 3 and 300 characters")
            if (text.any { it.isISOControl() }) bad("The sentence cannot contain control characters")
            if (text.none { it.isLetter() }) bad("The sentence needs at least one letter")
            return text
        }

        fun cleanAccent(raw: String): String {
            val accent = raw.trim().replace(Regex("\\s+"), " ")
            if (!Regex("^\\p{L}[\\p{L} /,.&'()-]{1,63}$").matches(accent)) bad("The accent must be 2 to 64 letters (spaces, / , . & ' ( ) - allowed)")
            return accent
        }

        fun cleanLicense(raw: String): String {
            val license = raw.trim()
            if (!Regex("^[A-Za-z0-9][A-Za-z0-9.+ -]{1,31}$").matches(license)) bad("The license must be 2 to 32 letters, digits, spaces, . + or -")
            return license
        }

        fun cleanVoice(raw: String): String {
            val voice = raw.trim().lowercase()
            if (voice !in VOICES) bad("The voice must be human (a real recording) or synthetic (text-to-speech)")
            return voice
        }

        fun cleanSource(raw: String): String {
            val source = raw.trim()
            if (!Regex("^[A-Za-z0-9][A-Za-z0-9._ -]{0,63}$").matches(source)) bad("The source must be up to 64 letters, digits, spaces, . _ or -")
            return source
        }

        fun safeFileName(raw: String?): String =
            raw?.substringAfterLast('/')?.substringAfterLast('\\')?.replace(Regex("[^A-Za-z0-9._-]"), "_")?.take(128)?.takeIf { it.isNotBlank() } ?: "upload.mp3"

        fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        /** A JSON string literal, for the small hand-built audit details. */
        fun js(value: String): String = kotlinx.serialization.json.JsonPrimitive(value).toString()
    }
}
