package app.examelon.server.domain.admin

import kotlinx.serialization.Serializable

@Serializable data class LoginRequest(val email: String, val password: String)
@Serializable data class LoginResponse(val next: String, val factorId: String? = null)
@Serializable data class EnrollResponse(val factorId: String, val qrCode: String, val secret: String)
@Serializable data class VerifyRequest(val factorId: String, val code: String)
@Serializable data class SessionResponse(val email: String, val expiresAt: Long)

@Serializable
data class ClipDto(
    val id: String,
    val text: String,
    val accent: String,
    val length: String,
    val wordCount: Int,
    val durationMs: Int,
    val audioUrl: String,
    val source: String,
    val sourceClip: String,
    val license: String,
    val active: Boolean,
    val createdAt: String,
    val updatedAt: String,
    val updatedBy: String?,
    /** "human" (a real recording) or "synthetic" (text-to-speech). */
    val voice: String = "human",
)

@Serializable data class ClipPageDto(val items: List<ClipDto>, val total: Int, val page: Int, val pageSize: Int)
@Serializable data class EditRequest(val text: String? = null, val accent: String? = null, val license: String? = null, val source: String? = null, val voice: String? = null)
@Serializable data class BulkActiveRequest(val ids: List<String>, val active: Boolean)
@Serializable data class BulkActiveResponse(val changed: Int)
@Serializable data class DeleteResponse(val id: String, val objectDeleted: Boolean)
@Serializable data class CountDto(val name: String, val count: Int)

@Serializable
data class FeatureCard(
    val id: String,
    val name: String,
    val description: String,
    val skill: String,
    val total: Int,
    val active: Int,
)

@Serializable
data class FeatureSummary(
    val id: String,
    val name: String,
    val description: String,
    val skill: String,
    val total: Int,
    val active: Int,
    val inactive: Int,
    val byAccent: List<CountDto>,
    val byLength: List<CountDto>,
    val byLicense: List<CountDto>,
    val avgDurationMs: Int?,
    val lastUpdated: String?,
    val storageObjects: Long?,
    val storageBytes: Long?,
    val catalogClips: Int,
    val catalogLoadedAt: String,
    val publicBaseUrl: String,
    val rules: List<String>,
)

@Serializable data class AuditEntryDto(val id: Long, val at: String, val actor: String, val action: String, val target: String?, val detail: String?, val ip: String?)
@Serializable data class AuditPageDto(val items: List<AuditEntryDto>, val total: Int, val page: Int, val pageSize: Int)

@Serializable data class CheckDto(val ok: Boolean, val detail: String? = null)

@Serializable
data class SystemDto(
    val version: String,
    val startedAt: String,
    val uptimeSeconds: Long,
    val heapUsedMb: Long,
    val heapMaxMb: Long,
    val database: CheckDto,
    val storage: CheckDto,
    val whisper: CheckDto,
    val catalog: CheckDto,
    val admins: Int,
    val activeSessions: Int,
    val mfaRequired: Boolean,
)

@Serializable
data class ListeningTestDto(
    val id: String,
    val exam: String,
    val title: String,
    val kind: String,
    val status: String,
    val timeLimitSec: Int?,
    val parts: Int,
    val questions: Int,
)

@Serializable
data class ListeningPassageDto(
    val id: String,
    val title: String,
    val taskType: String,
    val accent: String,
    val cefrLevel: String,
    val status: String,
    val durationMs: Int,
    val questions: Int,
    val audioUrl: String,
    /** The tests that use the recording; it can be deleted only when this is empty. */
    val usedBy: List<String> = emptyList(),
)

@Serializable data class ListeningImportResult(val status: String, val passages: Int, val questions: Int, val tests: Int, val audioBytes: Long)
@Serializable data class StatusRequest(val status: String)
@Serializable data class StatusResponse(val id: String, val status: String)

/** One recording as the editor shows it: everything in `listening.json` for it, plus its status and where its audio is. */
@Serializable
class ListeningPassageDetail(
    val id: String,
    val taskType: String,
    val title: String,
    val accent: String,
    val cefrLevel: String,
    val topics: List<String>,
    val status: String,
    val durationMs: Int,
    val audioUrl: String,
    val transcript: List<app.examelon.server.domain.listening.BundleLine>,
    val questions: List<app.examelon.server.domain.listening.BundleQuestion>,
    /** The tests that use this recording, so the editor can warn before a change. */
    val usedBy: List<String>,
)

@Serializable
class ListeningTestDetail(
    val id: String,
    val exam: String,
    val title: String,
    val kind: String,
    val status: String,
    val timeLimitSec: Int?,
    val formatVersion: String?,
    val parts: List<app.examelon.server.domain.listening.StoredPart>,
)

/** What the editor sends to create or change a test. The id comes from the path (or, on creation, from [id]). */
@Serializable
class ListeningTestWrite(
    val id: String = "",
    val exam: String,
    val title: String,
    val kind: String,
    val timeLimitSec: Int? = null,
    val formatVersion: String? = null,
    val parts: List<app.examelon.server.domain.listening.StoredPart>,
)

@Serializable data class ContentDeleted(val id: String, val audioDeleted: Boolean = true)

/** A file in the bucket that no listening recording points to. */
@Serializable data class UnusedFile(val key: String, val bytes: Long, val lastModified: String)
@Serializable data class UnusedFiles(val files: List<UnusedFile>, val bytes: Long)
@Serializable data class UnusedFilesDeleted(val deleted: Int, val failed: Int, val bytes: Long)

/** One speaking prompt as the dashboard lists and edits it: the learner's fields plus status and how often it was tried. */
@Serializable
data class SpeakingPromptAdminDto(
    val id: String,
    val task: String,
    val title: String,
    val text: String,
    val level: String,
    val exams: List<String>,
    val prepSeconds: Int,
    val responseSeconds: Int,
    val status: String,
    val attempts: Int,
    val answers: List<String> = emptyList(),
)

@Serializable data class SpeakingImportResult(val status: String, val created: Int, val updated: Int)

@Serializable data class SpeakingBulkStatus(val ids: List<String>, val status: String)
@Serializable data class SpeakingBulkResult(val status: String, val changed: Int)

@Serializable data class ExerciseImportResult(val status: String, val created: Int, val updated: Int)

@Serializable data class ExerciseBulkStatus(val ids: List<String>, val status: String)

/** A row of the exercise list in the dashboard: no items. */
@Serializable
data class ExerciseSetRowDto(
    val id: String, val skill: String, val title: String, val topic: String, val level: String,
    val exams: List<String>, val itemCount: Int, val status: String, val attempts: Int,
)

/** One set for the editor: every field, the items with their keys, and the status. */
@Serializable
data class ExerciseSetEditDto(
    val id: String, val skill: String, val title: String, val topic: String, val level: String,
    val exams: List<String>, val instructions: String, val passage: String?, val timeLimitSec: Int?,
    val items: List<app.examelon.server.domain.exercises.ItemFields>, val status: String,
)

/** One learner's plan as the dashboard shows it. `plan` is `free` when there is no record or it has ended. */
@Serializable
data class PlanAdminDto(
    val userId: String,
    val plan: String,
    val source: String?,
    val status: String?,
    val endsAt: String?,
    val note: String?,
    val updatedAt: String?,
    /** The e-mail the learner signed up with, when the dashboard can read it. */
    val email: String? = null,
)

@Serializable
data class PlanOverviewDto(val total: Int, val activeNow: Int, val recent: List<PlanAdminDto>)

/** `PUT /plans/{userId}`: [days] empty means premium with no end. */
@Serializable
data class GrantRequest(val days: Int? = null, val note: String? = null)

/** One learner in the Users list. */
@Serializable
data class UserRowDto(
    val id: String, val email: String, val createdAt: String?, val lastSignInAt: String?,
    val suspended: Boolean = false,
    /** The name they gave in the questions after sign-up, if any. */
    val name: String?,
    val plan: String,
    /** Overall CEFR level from their last test, or null before the first. */
    val level: String?,
    val tests: Int,
)

@Serializable
data class UserListDto(val total: Int, val page: Int, val pageSize: Int, val users: List<UserRowDto>)

/** What a learner told the app about themselves (fixed codes, see `ProfileOptions`). Only shown to a signed-in administrator. */
@Serializable
data class UserProfileDto(
    val name: String?, val birthYear: Int, val country: String?, val nativeLanguage: String,
    val goals: List<String>, val targetExam: String, val dailyMinutes: Int,
)

/** One learner in full: account, answers, plan, level and the tests taken (outcomes only; reviews and answers are never shown here). */
@Serializable
data class UserDetailDto(
    val id: String, val email: String, val createdAt: String?, val lastSignInAt: String?,
    val suspended: Boolean = false,
    val profile: UserProfileDto?,
    val plan: PlanAdminDto,
    val level: app.examelon.shared.api.LevelSnapshot?,
    val tests: List<app.examelon.shared.api.TestResult>,
)

/** `PUT /users/{id}/suspended`. */
@Serializable
data class SuspendRequest(val suspended: Boolean)

/** `POST /users/{id}/delete`: the learner's e-mail, typed again, so a wrong click cannot delete an account. */
@Serializable
data class DeleteUserRequest(val confirmEmail: String = "")
