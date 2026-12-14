package app.examelon.server.domain.exercises

import app.examelon.server.domain.admin.AdminException
import app.examelon.server.domain.admin.AdminStatus
import app.examelon.server.domain.admin.AuditLog
import app.examelon.server.domain.admin.ContentDeleted
import app.examelon.server.domain.admin.ExerciseImportResult
import app.examelon.server.domain.admin.ExerciseSetRowDto
import app.examelon.server.domain.admin.FeatureCard
import app.examelon.server.domain.admin.SpeakingBulkResult
import app.examelon.server.domain.admin.StatusResponse
import app.examelon.shared.api.ExerciseSkill
import kotlinx.serialization.SerializationException

private fun bad(message: String): Nothing = throw AdminException(AdminStatus.BadRequest, message)
private fun conflict(message: String): Nothing = throw AdminException(AdminStatus.Conflict, message)
private fun notFound(): Nothing = throw AdminException(AdminStatus.NotFound, "That set does not exist")

/**
 * What the dashboard can do to exercise sets: list, create, edit, publish or retire, delete, and import a bundle
 * (the JSON files in `content/exercises`). Every way in goes through [ExerciseContent.problems] and every change is audited.
 * Nothing is visible to learners until a set is published.
 */
class ExerciseAdmin(
    private val repository: ExerciseRepository,
    private val audit: AuditLog,
    /** Whether a Listen & repeat clip exists, so a set cannot point at audio that is not there. */
    private val clipExists: (String) -> Boolean = { true },
) {
    private fun problemsOf(set: SetFields): List<String> = ExerciseContent.problems(set) +
        set.items.mapNotNull { q -> q.audioClipId?.takeIf { !clipExists(it) }?.let { "Set ${set.id.take(40)}, item ${q.id.take(16)}: the audio clip ${it.take(40)} does not exist" } }

    /** One card for each skill: each feature is managed on its own screen. */
    fun cards(): List<FeatureCard> {
        val rows = repository.allRows()
        return listOf(
            Triple(ExerciseSkill.GRAMMAR, "Grammar", "Short sets on one grammar topic: multiple choice, typed gaps and word order. Scored by the app and the server."),
            Triple(ExerciseSkill.VOCABULARY, "Vocabulary", "Words, phrases and collocations: multiple choice, typed answers and word formation."),
            Triple(ExerciseSkill.READING, "Reading", "Passages with questions: multiple choice, true/false/not given, matching headings, gap fill, cloze and sentence order."),
            Triple(ExerciseSkill.LISTEN_WRITE, "Listening & writing", "Listen, then write: dictation, missing words, word order, which sentence did you hear, correct the text. Uses the Listen & repeat clips."),
            Triple(ExerciseSkill.READ_WRITE, "Reading & writing", "Read a text, then write: summaries, replies to emails, letters to the editor, reports, two-view essays and graph emails."),
            Triple(ExerciseSkill.WRITING, "Writing", "Writing tasks for every exam: essays, letters, summaries, table descriptions. Rule-based feedback and a model answer."),
        ).map { (skill, name, description) ->
            val mine = rows.filter { it.skill == skill }
            FeatureCard(skill.wire, name, description, name.substringBefore(" "), mine.size, mine.count { it.status == "published" })
        }
    }

    fun sets(): List<ExerciseSetRowDto> {
        val counts = repository.attemptCounts()
        return repository.allRows().map {
            ExerciseSetRowDto(it.id, it.skill.wire, it.title, it.topic, it.level, it.exams, it.itemCount, it.status, counts[it.id] ?: 0)
        }
    }

    /** One set as the editor shows it: every field, the items with their keys, and the status. */
    fun set(id: String): StoredSet = repository.set(id) ?: notFound()

    /** Creates ([pathId] null, the id is in [body]) or changes a set. New sets start as a draft; editing keeps the status. */
    fun save(actor: String, ip: String?, pathId: String?, body: SetFields): StoredSet {
        val id = pathId ?: body.id
        if (pathId != null && body.id != pathId) bad("The id in the body does not match the address")
        val existing = repository.set(id)
        if (pathId == null && existing != null) conflict("A set with the id $id already exists")
        if (pathId != null && existing == null) notFound()
        checkFields(body)
        repository.saveSet(stored(body, existing?.status ?: "draft"))
        audit.record(actor, if (existing == null) "exercises.set.create" else "exercises.set.edit", id, null, ip)
        return set(id)
    }

    fun setStatus(actor: String, ip: String?, id: String, status: String): StatusResponse {
        if (status !in STATUSES) bad("status must be one of ${STATUSES.joinToString()}")
        val existing = repository.set(id) ?: notFound()
        // Publishing re-checks the gate: content saved before a rule was tightened must not slip through.
        if (status == "published") checkFields(fields(existing))
        repository.setStatus(id, status)
        audit.record(actor, "exercises.set.status", id, """{"from":"${existing.status}","to":"$status"}""", ip)
        return StatusResponse(id, status)
    }

    /** All or nothing: every id must exist and, for publishing, pass the gate, or nothing changes. One audit entry for the batch. */
    fun setStatusBulk(actor: String, ip: String?, ids: List<String>, status: String): SpeakingBulkResult {
        if (status !in STATUSES) bad("status must be one of ${STATUSES.joinToString()}")
        if (ids.isEmpty() || ids.size > MAX_BULK) bad("Choose between 1 and $MAX_BULK sets")
        val unique = ids.distinct()
        val found = unique.associateWith { repository.set(it) }
        unique.firstOrNull { found[it] == null }?.let { bad("The set ${it.take(40)} does not exist") }
        if (status == "published") unique.forEach { checkFields(fields(found.getValue(it)!!)) }
        unique.forEach { repository.setStatus(it, status) }
        audit.record(actor, "exercises.set.status_bulk", null, """{"count":${unique.size},"to":"$status"}""", ip)
        return SpeakingBulkResult(status, unique.size)
    }

    fun delete(actor: String, ip: String?, id: String): ContentDeleted {
        val existing = repository.set(id) ?: notFound()
        if (existing.status == "published") conflict("Retire the set before deleting it")
        if (repository.setHasAttempts(id)) conflict("Learners have answered this set. Retire it instead of deleting it")
        repository.deleteSet(id)
        audit.record(actor, "exercises.set.delete", id, null, ip)
        return ContentDeleted(id, audioDeleted = true)
    }

    /** Checks the whole bundle first and stores nothing unless all of it is fine. Importing again updates by id and keeps the status. */
    fun import(actor: String, ip: String?, bundleText: String, status: String): ExerciseImportResult {
        if (status !in STATUSES) bad("status must be one of ${STATUSES.joinToString()}")
        val bundle = try {
            ExerciseBundle.parse(bundleText)
        } catch (e: SerializationException) {
            bad("The bundle is not valid: ${e.message?.lineSequence()?.firstOrNull()?.take(200).orEmpty()}")
        } catch (e: IllegalArgumentException) {
            bad("The bundle is not valid")
        }
        val problems = bundle.problems() + bundle.sets.flatMap { s -> s.items.mapNotNull { q -> q.audioClipId?.takeIf { !clipExists(it) }?.let { "Set ${s.id.take(40)}, item ${q.id.take(16)}: the audio clip ${it.take(40)} does not exist" } } }
        if (problems.isNotEmpty()) bad("Nothing was imported. " + problems.take(6).joinToString("; ") + if (problems.size > 6) "; and ${problems.size - 6} more" else "")
        var created = 0
        var updated = 0
        for (s in bundle.sets) {
            val existing = repository.set(s.id)
            if (existing == null) created++ else updated++
            repository.saveSet(stored(s, existing?.status ?: status))
        }
        audit.record(actor, "exercises.import", null, """{"created":$created,"updated":$updated,"status":"$status"}""", ip)
        return ExerciseImportResult(status, created, updated)
    }

    private fun checkFields(body: SetFields) {
        val problems = problemsOf(body)
        if (problems.isNotEmpty()) bad("Not saved. " + problems.distinct().take(6).joinToString("; "))
    }

    private fun stored(f: SetFields, status: String) = StoredSet(
        f.id, requireNotNull(ExerciseSkill.fromWire(f.skill)), f.title.trim(), f.topic, f.level, f.exams.distinct(),
        f.instructions.trim(), f.passage?.trim()?.ifEmpty { null }, f.timeLimitSec, f.items, status,
    )

    private fun fields(s: StoredSet) = SetFields(s.id, s.skill.wire, s.title, s.topic, s.level, s.exams, s.instructions, s.passage, s.timeLimitSec, s.items)

    companion object {
        val STATUSES = listOf("draft", "in_review", "published", "retired")
        const val MAX_BULK = 500
    }
}
