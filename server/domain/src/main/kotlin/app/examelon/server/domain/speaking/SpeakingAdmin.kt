package app.examelon.server.domain.speaking

import app.examelon.server.domain.admin.AdminException
import app.examelon.server.domain.admin.AdminStatus
import app.examelon.server.domain.admin.AuditLog
import app.examelon.server.domain.admin.ContentDeleted
import app.examelon.server.domain.admin.FeatureCard
import app.examelon.server.domain.admin.SpeakingBulkResult
import app.examelon.server.domain.admin.SpeakingImportResult
import app.examelon.server.domain.admin.SpeakingPromptAdminDto
import app.examelon.server.domain.admin.StatusResponse
import app.examelon.shared.api.SpeakingTask
import kotlinx.serialization.SerializationException

private fun bad(message: String): Nothing = throw AdminException(AdminStatus.BadRequest, message)
private fun conflict(message: String): Nothing = throw AdminException(AdminStatus.Conflict, message)
private fun notFound(): Nothing = throw AdminException(AdminStatus.NotFound, "That prompt does not exist")

/**
 * What the dashboard can do to the speaking prompts: list, create, edit, publish or retire, delete, and import a
 * bundle (`content/speaking/speaking.json`) in one go. Every way in goes through [SpeakingContent.problems], and
 * every change is audited. Nothing is visible to learners until a prompt is published.
 */
class SpeakingAdmin(
    private val repository: SpeakingRepository,
    private val audit: AuditLog,
) {
    fun card(): FeatureCard {
        val prompts = repository.allPrompts()
        return FeatureCard(
            "speaking", "Speaking",
            "Prompts for nine task types (read aloud, topics, interviews, cue cards, situations, short answers, opposites, sentence build, re-tell). Learners record an answer and get measured feedback.",
            "Speaking", prompts.size, prompts.count { it.status == "published" },
        )
    }

    fun prompts(): List<SpeakingPromptAdminDto> {
        val counts = repository.attemptCounts()
        return repository.allPrompts().map { dto(it, counts[it.id] ?: 0) }
    }

    fun prompt(id: String): SpeakingPromptAdminDto =
        repository.prompt(id)?.let { dto(it, repository.attemptCounts()[id] ?: 0) } ?: notFound()

    /** Creates ([pathId] null, the id is in [body]) or changes a prompt. New prompts start as a draft; editing keeps the status. */
    fun save(actor: String, ip: String?, pathId: String?, body: PromptFields): SpeakingPromptAdminDto {
        val id = pathId ?: body.id
        if (pathId != null && body.id != pathId) bad("The id in the body does not match the address")
        val existing = repository.prompt(id)
        if (pathId == null && existing != null) conflict("A prompt with the id $id already exists")
        if (pathId != null && existing == null) notFound()
        checkFields(body)
        repository.savePrompt(stored(body, existing?.status ?: "draft"))
        audit.record(actor, if (existing == null) "speaking.prompt.create" else "speaking.prompt.edit", id, null, ip)
        return prompt(id)
    }

    fun setStatus(actor: String, ip: String?, id: String, status: String): StatusResponse {
        if (status !in STATUSES) bad("status must be one of ${STATUSES.joinToString()}")
        val existing = repository.prompt(id) ?: notFound()
        // Publishing re-checks the gate: content saved before a rule was tightened must not slip through.
        if (status == "published") checkFields(fields(existing))
        repository.setStatus(id, status)
        audit.record(actor, "speaking.prompt.status", id, """{"from":"${existing.status}","to":"$status"}""", ip)
        return StatusResponse(id, status)
    }

    /**
     * Changes the status of many prompts at once (the dashboard's "publish what is shown"). All or nothing: every id must
     * exist and, for publishing, pass the quality gate, or nothing changes. One audit entry records the batch.
     */
    fun setStatusBulk(actor: String, ip: String?, ids: List<String>, status: String): SpeakingBulkResult {
        if (status !in STATUSES) bad("status must be one of ${STATUSES.joinToString()}")
        if (ids.isEmpty() || ids.size > MAX_BULK) bad("Choose between 1 and $MAX_BULK prompts")
        val unique = ids.distinct()
        val found = repository.allPrompts().filter { it.id in unique }.associateBy { it.id }
        unique.firstOrNull { it !in found }?.let { bad("The prompt ${it.take(40)} does not exist") }
        if (status == "published") unique.forEach { checkFields(fields(found.getValue(it))) }
        unique.forEach { repository.setStatus(it, status) }
        audit.record(actor, "speaking.prompt.status_bulk", null, """{"count":${unique.size},"to":"$status"}""", ip)
        return SpeakingBulkResult(status, unique.size)
    }

    fun delete(actor: String, ip: String?, id: String): ContentDeleted {
        val existing = repository.prompt(id) ?: notFound()
        if (existing.status == "published") conflict("Retire the prompt before deleting it")
        if (repository.promptHasAttempts(id)) conflict("Learners have answered this prompt. Retire it instead of deleting it")
        repository.deletePrompt(id)
        audit.record(actor, "speaking.prompt.delete", id, null, ip)
        return ContentDeleted(id, audioDeleted = true)
    }

    /**
     * Checks the whole bundle first and stores nothing unless all of it is fine. Importing again updates by id and keeps
     * a prompt's status; a prompt the bundle adds starts as [status] (a draft unless the caller says otherwise).
     */
    fun import(actor: String, ip: String?, bundleText: String, status: String): SpeakingImportResult {
        if (status !in STATUSES) bad("status must be one of ${STATUSES.joinToString()}")
        val bundle = try {
            SpeakingBundle.parse(bundleText)
        } catch (e: SerializationException) {
            bad("speaking.json is not valid: ${e.message?.lineSequence()?.firstOrNull()?.take(200).orEmpty()}")
        } catch (e: IllegalArgumentException) {
            bad("speaking.json is not valid")
        }
        val problems = bundle.problems()
        if (problems.isNotEmpty()) bad("Nothing was imported. " + problems.take(6).joinToString("; ") + if (problems.size > 6) "; and ${problems.size - 6} more" else "")
        var created = 0
        var updated = 0
        for (p in bundle.prompts) {
            val existing = repository.prompt(p.id)
            if (existing == null) created++ else updated++
            repository.savePrompt(stored(p, existing?.status ?: status))
        }
        audit.record(actor, "speaking.import", null, """{"created":$created,"updated":$updated,"status":"$status"}""", ip)
        return SpeakingImportResult(status, created, updated)
    }

    private fun checkFields(body: PromptFields) {
        val problems = SpeakingContent.problems(body)
        if (problems.isNotEmpty()) bad("Not saved. " + problems.distinct().take(6).joinToString("; "))
    }

    private fun stored(f: PromptFields, status: String) = StoredPrompt(
        f.id, requireNotNull(SpeakingTask.fromWire(f.task)), f.title.trim(), f.text.trim(), f.level,
        f.exams.distinct(), f.prepSeconds, f.responseSeconds, status, f.answers.map { it.trim() },
    )

    private fun fields(p: StoredPrompt) = PromptFields(p.id, p.task.wire, p.title, p.text, p.level, p.exams, p.prepSeconds, p.responseSeconds, p.answers)

    private fun dto(p: StoredPrompt, attempts: Int) =
        SpeakingPromptAdminDto(p.id, p.task.wire, p.title, p.text, p.level, p.exams, p.prepSeconds, p.responseSeconds, p.status, attempts, p.answers)

    companion object {
        val STATUSES = listOf("draft", "in_review", "published", "retired")
        const val MAX_BULK = 500
    }
}
