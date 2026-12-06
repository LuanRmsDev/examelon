package app.examelon.server.listening

import app.examelon.server.admin.ListeningImportResult
import app.examelon.server.admin.ListeningTestDto
import app.examelon.server.admin.AdminException
import app.examelon.server.admin.ListeningPassageDto
import app.examelon.server.admin.StatusResponse
import app.examelon.server.db.AuditLog
import app.examelon.server.db.ListeningRepository
import app.examelon.server.listening.ListeningBundle
import app.examelon.server.storage.IMMUTABLE
import app.examelon.server.storage.Mp3
import app.examelon.server.storage.ObjectStore
import app.examelon.server.storage.ObjectUpload
import app.examelon.server.storage.asciiSafe
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.SerializationException
import org.slf4j.LoggerFactory
import java.security.MessageDigest

private fun bad(message: String): Nothing = throw AdminException(HttpStatusCode.BadRequest, message)

/**
 * What the dashboard can do to the listening tests: import a built content folder in one go (the same
 * `listening.json` and audio the `loadListening` task reads), list what is there, and publish or retire it.
 * Every change is audited. Nothing here is visible to learners until a test is published.
 */
class ListeningAdmin(
    private val repository: ListeningRepository,
    private val audit: AuditLog,
    private val store: ObjectStore,
    private val publicBaseUrl: String,
) {
    private val log = LoggerFactory.getLogger(ListeningAdmin::class.java)

    fun tests(): List<ListeningTestDto> {
        val questions = questionCounts()
        return repository.allTests().map { t ->
            ListeningTestDto(t.id, t.exam, t.title, t.kind, t.status, t.timeLimitSec, t.parts.size, t.parts.sumOf { questions[it.passageId] ?: 0 })
        }
    }

    fun passages(): List<ListeningPassageDto> {
        val questions = questionCounts()
        val base = publicBaseUrl.trimEnd('/')
        return repository.allPassages().map {
            ListeningPassageDto(it.id, it.title, it.taskType, it.accent, it.cefrLevel, it.status, it.durationMs, questions[it.id] ?: 0, "$base/${it.audioKey}")
        }
    }

    private fun questionCounts(): Map<String, Int> =
        repository.questionsOf(repository.allPassages().map { it.id }).groupingBy { it.passageId }.eachCount()

    /**
     * Checks the whole bundle first and stores nothing unless all of it is fine. [audio] holds the uploaded files by
     * file name; each recording names its file in `listening.json`. New content starts as a draft unless [status] says otherwise.
     */
    fun import(actor: String, ip: String?, bundleText: String, audio: Map<String, ByteArray>, status: String): ListeningImportResult {
        if (status !in STATUSES) bad("status must be one of ${STATUSES.joinToString()}")
        val bundle = try {
            ListeningBundle.parse(bundleText)
        } catch (e: SerializationException) {
            bad("listening.json is not valid: ${e.message.orEmpty().lineSequence().first().take(200)}")
        } catch (e: IllegalArgumentException) {
            bad("listening.json is not valid: ${e.message.orEmpty().lineSequence().first().take(200)}")
        }
        val problems = bundle.problems(built = true).toMutableList()
        val files = mutableMapOf<String, Checked>()
        for (p in bundle.passages) {
            val name = p.audio
            val bytes = name?.let { audio[it] }
            if (name == null || bytes == null) { if (name != null) problems += "Passage ${p.id}: the file $name was not uploaded"; continue }
            val checked = checkAudio(name, bytes, p.durationMs)
            if (checked.problem != null) problems += "Passage ${p.id}: ${checked.problem}" else files[p.id] = checked
        }
        if (problems.isNotEmpty()) {
            bad("Nothing was imported. " + problems.take(8).joinToString("; ") + if (problems.size > 8) "; and ${problems.size - 8} more" else "")
        }

        val oldKeys = bundle.passages.mapNotNull { p -> repository.passage(p.id)?.audioKey?.let { p.id to it } }.toMap()
        val newKeys = bundle.passages.associate { it.id to files.getValue(it.id).key(it.id) }
        val uploaded = mutableListOf<String>()
        try {
            for (p in bundle.passages) {
                val f = files.getValue(p.id)
                store.put(ObjectUpload(newKeys.getValue(p.id), f.bytes, f.contentType, IMMUTABLE, mapOf("passage-id" to p.id, "accent" to asciiSafe(p.accent))))
                uploaded += newKeys.getValue(p.id)
            }
            bundle.storedPassages(status) { newKeys.getValue(it.id) }.forEach(repository::savePassage)
            bundle.storedQuestions().forEach(repository::saveQuestion)
            bundle.storedTests(status).forEach(repository::saveTest)
        } catch (e: Exception) {
            uploaded.forEach { runCatching { store.delete(it) } }
            log.error("Could not import the listening bundle", e)
            throw AdminException(HttpStatusCode.InternalServerError, "The import failed and was rolled back as far as possible. Try again")
        }
        // The files are cached for a year, so a replaced recording lives under a new name; the old one is now unused.
        oldKeys.forEach { (id, old) -> if (old != newKeys[id] && old.startsWith("listening/audio/")) runCatching { store.delete(old) } }

        val questions = bundle.passages.sumOf { it.questions.size }
        val bytes = files.values.sumOf { it.bytes.size.toLong() }
        audit.record(actor, "listening.import", "${bundle.passages.size} recordings, ${bundle.tests.size} tests",
            """{"status":"$status","questions":$questions,"bytes":$bytes}""", ip)
        return ListeningImportResult(status, bundle.passages.size, questions, bundle.tests.size, bytes)
    }

    fun setTestStatus(actor: String, ip: String?, id: String, status: String): StatusResponse {
        if (status !in STATUSES) bad("status must be one of ${STATUSES.joinToString()}")
        val test = repository.allTests().firstOrNull { it.id == id } ?: throw AdminException(HttpStatusCode.NotFound, "That test does not exist")
        if (status == "published") {
            val passages = repository.passages(test.parts.map { it.passageId }).associateBy { it.id }
            test.parts.forEach {
                val p = passages[it.passageId] ?: throw AdminException(HttpStatusCode.Conflict, "The recording ${it.passageId} does not exist")
                if (p.status != "published") throw AdminException(HttpStatusCode.Conflict, "Publish the recording ${p.id} first (it is ${p.status})")
            }
        }
        repository.setTestStatus(id, status)
        audit.record(actor, "listening.test.status", id, """{"from":"${test.status}","to":"$status"}""", ip)
        return StatusResponse(id, status)
    }

    fun setPassageStatus(actor: String, ip: String?, id: String, status: String): StatusResponse {
        if (status !in STATUSES) bad("status must be one of ${STATUSES.joinToString()}")
        val passage = repository.passage(id) ?: throw AdminException(HttpStatusCode.NotFound, "That recording does not exist")
        if (status != "published") {
            val using = repository.allTests().filter { t -> t.status == "published" && t.parts.any { it.passageId == id } }
            if (using.isNotEmpty()) {
                throw AdminException(HttpStatusCode.Conflict, "Published tests use this recording: ${using.joinToString { it.id }}. Retire them first")
            }
        }
        repository.setPassageStatus(id, status)
        audit.record(actor, "listening.passage.status", id, """{"from":"${passage.status}","to":"$status"}""", ip)
        return StatusResponse(id, status)
    }

    private class Checked(val bytes: ByteArray, val contentType: String, val extension: String, val problem: String? = null) {
        fun key(passageId: String): String = "listening/audio/$passageId-${sha256(bytes).take(8)}.$extension"
    }

    private fun checkAudio(name: String, bytes: ByteArray, declaredMs: Int): Checked {
        val ext = name.substringAfterLast('.', "").lowercase()
        fun fail(why: String) = Checked(bytes, "", ext, why)
        if (!FILE_NAME.matches(name)) return fail("the file name $name must be letters, digits, dots, hyphens or underscores, ending in .mp3 or .m4a")
        if (bytes.size < 1_000) return fail("$name is too small to be a recording")
        if (bytes.size > MAX_AUDIO_BYTES) return fail("$name is larger than ${MAX_AUDIO_BYTES / 1_000_000} MB")
        return when (ext) {
            "mp3" -> {
                val real = Mp3.durationMs(bytes) ?: return fail("$name is not a valid MP3 (MPEG Layer III)")
                if (kotlin.math.abs(real - declaredMs) > 1_500) fail("$name plays for $real ms but listening.json says $declaredMs ms")
                else Checked(bytes, "audio/mpeg", "mp3")
            }
            // An MP4 audio file starts with an "ftyp" box. The length cannot be read cheaply, so listening.json's is used.
            "m4a" -> if (bytes.size > 12 && String(bytes, 4, 4, Charsets.ISO_8859_1) == "ftyp") Checked(bytes, "audio/mp4", "m4a") else fail("$name is not a valid M4A")
            else -> fail("$name must be an .mp3 or .m4a file")
        }
    }

    companion object {
        val STATUSES = setOf("draft", "in_review", "published", "retired")
        const val MAX_AUDIO_BYTES = 8_000_000
        const val MAX_FILES = 40

        /** All the audio of one import. Caddy allows 60 MB for this endpoint, which leaves room for the form's own overhead. */
        const val MAX_TOTAL_AUDIO_BYTES = 50_000_000L
        const val MAX_BUNDLE_BYTES = 1_000_000
        private val FILE_NAME = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,80}\\.(mp3|m4a)$", RegexOption.IGNORE_CASE)

        private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
