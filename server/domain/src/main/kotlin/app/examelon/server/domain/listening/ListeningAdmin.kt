package app.examelon.server.domain.listening

import app.examelon.server.domain.admin.AdminException
import app.examelon.server.domain.admin.AdminStatus
import app.examelon.server.domain.admin.AuditLog
import app.examelon.server.domain.admin.ContentDeleted
import app.examelon.server.domain.admin.FeatureCard
import app.examelon.server.domain.admin.ListeningImportResult
import app.examelon.server.domain.admin.ListeningPassageDetail
import app.examelon.server.domain.admin.ListeningPassageDto
import app.examelon.server.domain.admin.ListeningTestDetail
import app.examelon.server.domain.admin.ListeningTestDto
import app.examelon.server.domain.admin.ListeningTestWrite
import app.examelon.server.domain.admin.StatusResponse
import app.examelon.server.domain.admin.UnusedFile
import app.examelon.server.domain.admin.UnusedFiles
import app.examelon.server.domain.admin.UnusedFilesDeleted
import app.examelon.server.domain.storage.IMMUTABLE
import app.examelon.server.domain.storage.Mp3
import app.examelon.server.domain.storage.ObjectStore
import app.examelon.server.domain.storage.ObjectUpload
import app.examelon.server.domain.storage.StoredObject
import app.examelon.server.domain.storage.asciiSafe
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import kotlinx.serialization.SerializationException
import org.slf4j.LoggerFactory

private fun bad(message: String): Nothing = throw AdminException(AdminStatus.BadRequest, message)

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
    private val clock: Clock = Clock.systemUTC(),
) {
    private val log = LoggerFactory.getLogger(ListeningAdmin::class.java)

    /**
     * Files under `listening/` that no recording points to: left behind by content removed in a migration, or by an
     * upload whose save failed. Files younger than [FRESH] are left alone, because an import uploads its files a moment
     * before it saves the recordings that use them.
     */
    fun unusedFiles(): UnusedFiles {
        val files = findUnused()
        return UnusedFiles(files.map { UnusedFile(it.key, it.bytes, it.lastModified.toString()) }, files.sumOf { it.bytes })
    }

    /** Deletes what [unusedFiles] lists, worked out again at this moment. */
    fun deleteUnusedFiles(actor: String, ip: String?): UnusedFilesDeleted {
        val files = findUnused()
        val failed = files.filter { f -> runCatching { store.delete(f.key) }.onFailure { log.warn("Could not delete {}", f.key, it) }.isFailure }
        val bytes = files.sumOf { it.bytes } - failed.sumOf { it.bytes }
        audit.record(actor, "listening.files.delete_unused", null, """{"deleted":${files.size - failed.size},"failed":${failed.size},"bytes":$bytes}""", ip)
        return UnusedFilesDeleted(files.size - failed.size, failed.size, bytes)
    }

    private fun findUnused(): List<StoredObject> {
        val listed = FILE_PREFIXES.flatMap(store::list)
        // Read after listing, so a recording saved in between still counts as using its file.
        val used = repository.allPassages().flatMap { listOfNotNull(it.audioKey, it.imageKey) }.toSet()
        val cutoff = clock.instant().minus(FRESH)
        return listed.filter { it.key !in used && it.lastModified.isBefore(cutoff) }.sortedBy { it.key }
    }

    fun card(): FeatureCard {
        val tests = repository.allTests()
        return FeatureCard("listening", "Listening", "Practice tests with audio: conversations, short talks and dictation, laid out like each exam's Listening section.",
            "Listening", tests.size, tests.count { it.status == "published" })
    }

    fun tests(): List<ListeningTestDto> {
        val questions = questionCounts()
        return repository.allTests().map { t ->
            ListeningTestDto(t.id, t.exam, t.title, t.kind, t.status, t.timeLimitSec, t.parts.size, t.parts.sumOf { questions[it.passageId] ?: 0 })
        }
    }

    fun passages(): List<ListeningPassageDto> {
        val questions = questionCounts()
        val base = publicBaseUrl.trimEnd('/')
        val usedBy = repository.allTests().flatMap { t -> t.parts.map { it.passageId to t.id } }.groupBy({ it.first }, { it.second })
        return repository.allPassages().map {
            ListeningPassageDto(it.id, it.title, it.taskType, it.accent, it.cefrLevel, it.status, it.durationMs, questions[it.id] ?: 0, "$base/${it.audioKey}",
                usedBy[it.id].orEmpty().distinct())
        }
    }

    private fun questionCounts(): Map<String, Int> =
        repository.questionsOf(repository.allPassages().map { it.id }).groupingBy { it.passageId }.eachCount()

    /**
     * Checks the whole bundle first and stores nothing unless all of it is fine. [audio] holds the uploaded files by
     * file name; each recording names its file in `listening.json`. New content starts as a draft unless [status] says otherwise.
     */
    fun import(actor: String, ip: String?, bundleText: String, audio: Map<String, ByteArray>, status: String, images: Map<String, ByteArray> = emptyMap()): ListeningImportResult {
        if (status !in STATUSES) bad("status must be one of ${STATUSES.joinToString()}")
        val bundle = parseBundle(bundleText)
        // A test may use recordings already on the server (a bundle of tests only needs no audio again).
        val elsewhere = bundle.tests.flatMap { t -> t.parts.map { it.passageId } }.toSet() - bundle.passages.map { it.id }.toSet()
        val found = if (elsewhere.isEmpty()) emptyList() else repository.passages(elsewhere).map { it.id }
        val engines = repository.questionsOf(found).groupBy({ it.passageId }, { it.engine })
        val onServer = found.associateWith { engines[it].orEmpty().toSet() }
        val problems = bundle.problems(built = true, onServer = onServer).toMutableList()
        val files = mutableMapOf<String, Checked>()
        for (p in bundle.passages) {
            val name = p.audio
            val bytes = name?.let { audio[it] }
            if (name == null || bytes == null) { if (name != null) problems += "Passage ${p.id}: the file $name was not uploaded"; continue }
            val checked = checkAudio(name, bytes, p.durationMs)
            if (checked.problem != null) problems += "Passage ${p.id}: ${checked.problem}" else files[p.id] = checked
        }
        val pictures = mutableMapOf<String, Checked>()
        for (p in bundle.passages) {
            val name = p.image ?: continue
            val bytes = images[name]
            if (bytes == null) { problems += "Passage ${p.id}: the image $name was not uploaded"; continue }
            val checked = checkImage(name, bytes)
            if (checked.problem != null) problems += "Passage ${p.id}: ${checked.problem}" else pictures[p.id] = checked
        }
        if (problems.isNotEmpty()) {
            bad("Nothing was imported. " + problems.take(8).joinToString("; ") + if (problems.size > 8) "; and ${problems.size - 8} more" else "")
        }

        val oldKeys = bundle.passages.mapNotNull { p -> repository.passage(p.id)?.audioKey?.let { p.id to it } }.toMap()
        val newKeys = bundle.passages.associate { it.id to files.getValue(it.id).key(it.id) }
        val oldImages = bundle.passages.mapNotNull { p -> repository.passage(p.id)?.imageKey?.let { p.id to it } }.toMap()
        val newImages = pictures.mapValues { (id, f) -> f.imageKey(id) }
        val uploaded = mutableListOf<String>()
        try {
            for (p in bundle.passages) {
                val f = files.getValue(p.id)
                store.put(ObjectUpload(newKeys.getValue(p.id), f.bytes, f.contentType, IMMUTABLE, mapOf("passage-id" to p.id, "accent" to asciiSafe(p.accent))))
                uploaded += newKeys.getValue(p.id)
                val picture = pictures[p.id] ?: continue
                store.put(ObjectUpload(newImages.getValue(p.id), picture.bytes, picture.contentType, IMMUTABLE, mapOf("passage-id" to p.id)))
                uploaded += newImages.getValue(p.id)
            }
            bundle.storedPassages(status, imageKey = { newImages[it.id] }) { newKeys.getValue(it.id) }.forEach(repository::savePassage)
            bundle.storedQuestions().forEach(repository::saveQuestion)
            // A test already on the server keeps its status (publishing is its own step), like recordings in the other imports.
            bundle.storedTests(status).map { t -> repository.test(t.id)?.let { old -> StoredTest(t.id, t.exam, t.title, t.kind, t.timeLimitSec, t.formatVersion, t.parts, old.status) } ?: t }
                .forEach(repository::saveTest)
        } catch (e: Exception) {
            uploaded.forEach { runCatching { store.delete(it) } }
            log.error("Could not import the listening bundle", e)
            throw AdminException(AdminStatus.InternalServerError, "The import failed and was rolled back as far as possible. Try again")
        }
        // The files are cached for a year, so a replaced recording lives under a new name; the old one is now unused.
        oldKeys.forEach { (id, old) -> if (old != newKeys[id] && old.startsWith("listening/audio/")) runCatching { store.delete(old) } }
        oldImages.forEach { (id, old) -> if (old != newImages[id] && old.startsWith("listening/images/")) runCatching { store.delete(old) } }

        val questions = bundle.passages.sumOf { it.questions.size }
        val bytes = files.values.sumOf { it.bytes.size.toLong() } + pictures.values.sumOf { it.bytes.size.toLong() }
        audit.record(actor, "listening.import", "${bundle.passages.size} recordings, ${bundle.tests.size} tests",
            """{"status":"$status","questions":$questions,"bytes":$bytes}""", ip)
        return ListeningImportResult(status, bundle.passages.size, questions, bundle.tests.size, bytes)
    }

    private fun parseBundle(text: String): ListeningBundle = try {
        ListeningBundle.parse(text)
    } catch (e: SerializationException) {
        bad("The content is not valid: ${e.message.orEmpty().lineSequence().first().take(200)}")
    } catch (e: IllegalArgumentException) {
        bad("The content is not valid: ${e.message.orEmpty().lineSequence().first().take(200)}")
    }

    private fun conflict(message: String): Nothing = throw AdminException(AdminStatus.Conflict, message)
    private fun notFound(what: String): Nothing = throw AdminException(AdminStatus.NotFound, "That $what does not exist")

    fun passageDetail(id: String): ListeningPassageDetail {
        val p = repository.passage(id) ?: notFound("recording")
        val lines = p.transcript.map { BundleLine(it.text, it.speaker, it.startMs, it.endMs) }
        val questions = repository.questionsOf(listOf(id)).sortedBy { it.order }.map { q ->
            val ev = q.evidence
            val from = ev?.let { e -> lines.indexOfFirst { it.startMs == e.startMs } } ?: -1
            val to = ev?.let { e -> lines.indexOfLast { it.endMs == e.endMs } } ?: -1
            BundleQuestion(q.id, q.engine, q.prompt, q.options, q.slotLabels, q.selectCount, q.key, q.explanation, ev,
                if (from >= 0 && to >= from) listOf(from, to) else null, q.maxScore)
        }
        val usedBy = repository.allTests().filter { t -> t.parts.any { it.passageId == id } }.map { it.id }
        return ListeningPassageDetail(p.id, p.taskType, p.title, p.accent, p.cefrLevel, p.topics, p.status, p.durationMs,
            "${publicBaseUrl.trimEnd('/')}/${p.audioKey}", lines, questions, usedBy)
    }

    /**
     * Creates ([pathId] null) or changes one recording from a one-recording bundle, with the same checks as an import.
     * When changing, the audio is optional: without it the stored file and length stay. Status is kept (new ones start as a draft).
     */
    fun savePassage(actor: String, ip: String?, pathId: String?, bundleText: String, audio: Map<String, ByteArray>): ListeningPassageDetail {
        val bundle = parseBundle(bundleText)
        val sent = bundle.passages.singleOrNull()
        if (sent == null || bundle.tests.isNotEmpty()) bad("Send exactly one recording and no tests")
        if (pathId != null && sent.id != pathId) bad("The id in the content does not match the address")
        val existing = repository.passage(sent.id)
        if (pathId == null && existing != null) conflict("A recording with the id ${sent.id} already exists")
        if (pathId != null && existing == null) notFound("recording")

        val name = sent.audio
        val bytes = name?.let { audio[it] }
        val checked = if (bytes != null) checkAudio(name, bytes, sent.durationMs) else null
        if (checked?.problem != null) bad("${checked.problem}")
        if (checked == null && existing == null) bad("Choose the audio file for this recording")
        // Without a new file the stored one stays, and its length is the one the timings are checked against.
        val effective = if (checked != null) sent else BundlePassage(sent.id, sent.taskType, sent.title, sent.accent, sent.cefrLevel, sent.topics,
            sent.transcript, "kept.m4a", existing!!.durationMs, sent.questions, sent.image, sent.imageAlt)
        val check = ListeningBundle(listOf(effective), emptyList())
        val problems = check.problems(built = true)
        if (problems.isNotEmpty()) bad("Not saved. " + problems.take(8).joinToString("; ") + if (problems.size > 8) "; and ${problems.size - 8} more" else "")

        for (q in sent.questions) {
            val owner = repository.question(q.id)?.passageId
            if (owner != null && owner != sent.id) conflict("The question id ${q.id} already belongs to the recording $owner")
        }
        val dropped = repository.questionsOf(listOf(sent.id)).map { it.id } - sent.questions.map { it.id }.toSet()
        val answered = repository.answeredQuestions(dropped)
        if (answered.isNotEmpty()) conflict("Learners have answered ${answered.joinToString()}; keep ${if (answered.size == 1) "it" else "them"} or retire the recording instead")

        val key = checked?.key(sent.id) ?: existing!!.audioKey
        val status = existing?.status ?: "draft"
        var uploaded = false
        try {
            if (checked != null) {
                store.put(ObjectUpload(key, checked.bytes, checked.contentType, IMMUTABLE, mapOf("passage-id" to sent.id, "accent" to asciiSafe(sent.accent))))
                uploaded = true
            }
            // The picture is not edited here (the dashboard has no upload for it): a recording keeps the one it has.
            check.storedPassages(status) { key }.map { StoredPassage(it.id, it.taskType, it.title, it.accent, it.cefrLevel, it.topics, it.transcript, it.audioKey, it.durationMs, it.status, existing?.imageKey, existing?.imageAlt) }.forEach(repository::savePassage)
            check.storedQuestions().forEach(repository::saveQuestion)
            dropped.forEach(repository::deleteQuestion)
        } catch (e: Exception) {
            if (uploaded) runCatching { store.delete(key) }
            log.error("Could not save the recording ${sent.id}", e)
            throw AdminException(AdminStatus.InternalServerError, "The recording could not be saved. Try again")
        }
        val old = existing?.audioKey
        if (old != null && old != key && old.startsWith("listening/audio/")) runCatching { store.delete(old) }
        audit.record(actor, if (existing == null) "listening.passage.create" else "listening.passage.edit", sent.id,
            """{"questions":${sent.questions.size},"newAudio":${checked != null}}""", ip)
        return passageDetail(sent.id)
    }

    fun deletePassage(actor: String, ip: String?, id: String): ContentDeleted {
        val p = repository.passage(id) ?: notFound("recording")
        // Mock tests pick published recordings by type, so a live one is retired first and leaves them at once.
        if (p.status == "published") conflict("Retire the recording before deleting it")
        val using = repository.allTests().filter { t -> t.parts.any { it.passageId == id } }
        if (using.isNotEmpty()) conflict("These tests use this recording: ${using.joinToString { it.id }}. Delete them or remove it from them first")
        val questions = repository.questionsOf(listOf(id)).map { it.id }
        // Answers stored before attempts were switched off; nothing shows them any more.
        repository.deleteAnswersTo(questions)
        questions.forEach(repository::deleteQuestion)
        repository.deletePassage(id)
        val audioDeleted = runCatching { store.delete(p.audioKey) }.isSuccess
        audit.record(actor, "listening.passage.delete", id, """{"audioDeleted":$audioDeleted}""", ip)
        return ContentDeleted(id, audioDeleted)
    }

    fun testDetail(id: String): ListeningTestDetail {
        val t = repository.test(id) ?: notFound("test")
        return ListeningTestDetail(t.id, t.exam, t.title, t.kind, t.status, t.timeLimitSec, t.formatVersion, t.parts)
    }

    /** Creates ([pathId] null, the id is in [body]) or changes a test. Status is kept; new tests start as a draft. */
    fun saveTest(actor: String, ip: String?, pathId: String?, body: ListeningTestWrite): ListeningTestDetail {
        val id = pathId ?: body.id
        val existing = repository.test(id)
        if (pathId == null && existing != null) conflict("A test with the id $id already exists")
        if (pathId != null && existing == null) notFound("test")
        val problems = buildList {
            if (!ListeningBundle.ID.matches(id)) add("The id must be lowercase letters, digits and hyphens, up to 64 characters")
            if (!EXAM_CODE.matches(body.exam)) add("The exam code must be lowercase letters, digits and underscores, like ielts_academic")
            if (body.title.isBlank() || body.title.length > 120) add("The title is needed, up to 120 characters")
            if (body.kind != "full" && body.kind != "mini") add("The kind must be full or mini")
            if (body.timeLimitSec != null && body.timeLimitSec !in 30..14_400) add("The time limit must be between 30 seconds and 4 hours")
            if (body.formatVersion != null && body.formatVersion.length > 20) add("The format version is too long")
            if (body.parts.isEmpty() || body.parts.size > 12) add("A test needs between 1 and 12 parts")
            body.parts.forEach {
                if (it.title.isBlank() || it.title.length > 80) add("Every part needs a title of up to 80 characters")
                if (it.instructions.length > 300) add("Instructions are limited to 300 characters")
                if (it.replayLimit != null && it.replayLimit !in 1..9) add("The replay limit must be between 1 and 9, or empty for unlimited")
            }
        }
        if (problems.isNotEmpty()) bad("Not saved. " + problems.distinct().take(6).joinToString("; "))
        val passages = repository.passages(body.parts.map { it.passageId }).associateBy { it.id }
        body.parts.forEach { if (it.passageId !in passages) bad("The recording ${it.passageId} does not exist") }
        val status = existing?.status ?: "draft"
        if (status == "published") passages.values.firstOrNull { it.status != "published" }?.let { conflict("This test is published, so every recording in it must be published too (${it.id} is ${it.status})") }
        repository.saveTest(StoredTest(id, body.exam, body.title.trim(), body.kind, body.timeLimitSec, body.formatVersion, body.parts, status))
        audit.record(actor, if (existing == null) "listening.test.create" else "listening.test.edit", id, """{"parts":${body.parts.size}}""", ip)
        return testDetail(id)
    }

    fun deleteTest(actor: String, ip: String?, id: String): ContentDeleted {
        val t = repository.test(id) ?: notFound("test")
        if (t.status == "published") conflict("Retire the test before deleting it")
        // Attempts stored before attempts were switched off; nothing shows them any more.
        repository.deleteAttemptsOfTest(id)
        repository.deleteTest(id)
        audit.record(actor, "listening.test.delete", id, null, ip)
        return ContentDeleted(id)
    }

    fun setTestStatus(actor: String, ip: String?, id: String, status: String): StatusResponse {
        if (status !in STATUSES) bad("status must be one of ${STATUSES.joinToString()}")
        val test = repository.allTests().firstOrNull { it.id == id } ?: throw AdminException(AdminStatus.NotFound, "That test does not exist")
        if (status == "published") {
            val passages = repository.passages(test.parts.map { it.passageId }).associateBy { it.id }
            test.parts.forEach {
                val p = passages[it.passageId] ?: throw AdminException(AdminStatus.Conflict, "The recording ${it.passageId} does not exist")
                if (p.status != "published") throw AdminException(AdminStatus.Conflict, "Publish the recording ${p.id} first (it is ${p.status})")
            }
        }
        repository.setTestStatus(id, status)
        audit.record(actor, "listening.test.status", id, """{"from":"${test.status}","to":"$status"}""", ip)
        return StatusResponse(id, status)
    }

    fun setPassageStatus(actor: String, ip: String?, id: String, status: String): StatusResponse {
        if (status !in STATUSES) bad("status must be one of ${STATUSES.joinToString()}")
        val passage = repository.passage(id) ?: throw AdminException(AdminStatus.NotFound, "That recording does not exist")
        if (status != "published") {
            val using = repository.allTests().filter { t -> t.status == "published" && t.parts.any { it.passageId == id } }
            if (using.isNotEmpty()) {
                throw AdminException(AdminStatus.Conflict, "Published tests use this recording: ${using.joinToString { it.id }}. Retire them first")
            }
        }
        repository.setPassageStatus(id, status)
        audit.record(actor, "listening.passage.status", id, """{"from":"${passage.status}","to":"$status"}""", ip)
        return StatusResponse(id, status)
    }

    private class Checked(val bytes: ByteArray, val contentType: String, val extension: String, val problem: String? = null) {
        fun key(passageId: String): String = "listening/audio/$passageId-${sha256(bytes).take(8)}.$extension"
        fun imageKey(passageId: String): String = "listening/images/$passageId-${sha256(bytes).take(8)}.$extension"
    }

    /** A picture is checked by its first bytes, never by its name or the type the client declared. */
    private fun checkImage(name: String, bytes: ByteArray): Checked {
        val ext = name.substringAfterLast('.', "").lowercase()
        fun fail(why: String) = Checked(bytes, "", ext, why)
        if (!ListeningBundle.IMAGE_FILE.matches(name)) return fail("the image name $name must be lowercase letters, digits and hyphens, ending in .jpg, .png or .webp")
        if (bytes.size < 1_000) return fail("$name is too small to be a picture")
        if (bytes.size > MAX_IMAGE_BYTES) return fail("$name is larger than ${MAX_IMAGE_BYTES / 1_000} KB")
        fun starts(vararg b: Int) = bytes.size > b.size && b.indices.all { (bytes[it].toInt() and 0xFF) == b[it] }
        return when (ext) {
            "jpg" -> if (starts(0xFF, 0xD8, 0xFF)) Checked(bytes, "image/jpeg", "jpg") else fail("$name is not a valid JPEG")
            "png" -> if (starts(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) Checked(bytes, "image/png", "png") else fail("$name is not a valid PNG")
            else -> if (bytes.size > 12 && String(bytes, 0, 4, Charsets.ISO_8859_1) == "RIFF" && String(bytes, 8, 4, Charsets.ISO_8859_1) == "WEBP") Checked(bytes, "image/webp", "webp") else fail("$name is not a valid WebP")
        }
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
        /** Where listening files live in the bucket; only these are checked for unused files. */
        val FILE_PREFIXES = listOf("listening/audio/", "listening/images/")
        /** How old an unused file must be before it is listed and deleted. */
        val FRESH: Duration = Duration.ofHours(1)
        const val MAX_AUDIO_BYTES = 8_000_000
        const val MAX_IMAGE_BYTES = 600_000
        const val MAX_FILES = 60

        /** All the audio of one import. Caddy allows 60 MB for this endpoint, which leaves room for the form's own overhead. */
        const val MAX_TOTAL_AUDIO_BYTES = 50_000_000L
        const val MAX_BUNDLE_BYTES = 1_000_000
        private val EXAM_CODE = Regex("^[a-z][a-z0-9_]{1,39}$")
        private val FILE_NAME = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,80}\\.(mp3|m4a)$", RegexOption.IGNORE_CASE)

        private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
