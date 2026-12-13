package app.examelon.server.plan

import app.examelon.server.admin.AdminException
import app.examelon.server.admin.FeatureCard
import app.examelon.server.admin.PlanAdminDto
import app.examelon.server.admin.PlanOverviewDto
import app.examelon.server.db.AuditLog
import app.examelon.shared.api.PlanNames
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Clock
import java.time.Duration

private fun bad(message: String): Nothing = throw AdminException(HttpStatusCode.BadRequest, message)
private fun conflict(message: String): Nothing = throw AdminException(HttpStatusCode.Conflict, message)

/**
 * What the dashboard can do about plans: see who is premium and give or take away premium by hand (support, gifts, testing).
 * It only ever changes a plan it gave itself (`source = admin`): a plan that comes from a store or a card belongs to the
 * payment provider, and is changed there. Every change is audited.
 */
class PlanAdmin(
    private val repository: PlanRepository,
    private val audit: AuditLog,
    private val accounts: AccountDirectory = NoAccounts,
    private val clock: Clock = Clock.systemUTC(),
) {
    fun card(): FeatureCard {
        val rows = repository.recent(MAX_LIST)
        val now = clock.instant()
        return FeatureCard(
            "plans", "Plans and premium",
            "Who is premium, and a way to give or remove premium by hand for support, gifts and testing. Payments will write the same records.",
            "Accounts", repository.count(), rows.count { PlanService.isActive(it, now) },
        )
    }

    fun overview(): PlanOverviewDto {
        val now = clock.instant()
        val rows = repository.recent(MAX_LIST)
        val emails = accounts.emailsOf(rows.map { it.userId })
        return PlanOverviewDto(repository.count(), rows.count { PlanService.isActive(it, now) }, rows.map { dto(it, emails[it.userId]) })
    }

    fun lookup(userId: String): PlanAdminDto {
        val id = checkId(userId)
        val email = accounts.emailsOf(listOf(id))[id]
        return repository.subscription(id)?.let { dto(it, email) } ?: PlanAdminDto(id, PlanNames.FREE, null, null, null, null, null, email)
    }

    /** Finds a learner by the e-mail they signed up with and answers as [lookup] does. */
    fun lookupByEmail(email: String): PlanAdminDto {
        val clean = email.trim()
        if (clean.length > MAX_EMAIL || !clean.contains('@') || clean.any { it.isWhitespace() || it.isISOControl() }) bad("That is not an e-mail address")
        val account = accounts.findByEmail(clean) ?: throw AdminException(HttpStatusCode.NotFound, "No learner signed up with that e-mail")
        return lookup(account.id)
    }

    /** Gives premium for [days] days from now, or with no end when [days] is null. */
    fun grant(actor: String, ip: String?, userId: String, days: Int?, note: String?): PlanAdminDto {
        val id = checkId(userId)
        if (days != null && days !in 1..MAX_DAYS) bad("days must be between 1 and $MAX_DAYS, or empty for no end")
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanNote != null && (cleanNote.length > MAX_NOTE || cleanNote.any { it.isISOControl() })) bad("The note is at most $MAX_NOTE characters on one line")
        repository.subscription(id)?.let { if (it.source != SOURCE_ADMIN) conflict("This learner pays through ${it.source}. Change it there, not here.") }
        val end = days?.let { clock.instant().plus(Duration.ofDays(it.toLong())) }
        repository.save(StoredSubscription(id, PlanNames.PREMIUM, SOURCE_ADMIN, "active", end, cleanNote, clock.instant()))
        audit.record(actor, "plan.grant", id, buildJsonObject { put("days", days?.let { JsonPrimitive(it) } ?: JsonNull); put("note", cleanNote?.let { JsonPrimitive(it) } ?: JsonNull) }.toString(), ip)
        return lookup(id)
    }

    fun revoke(actor: String, ip: String?, userId: String): PlanAdminDto {
        val id = checkId(userId)
        val existing = repository.subscription(id) ?: throw AdminException(HttpStatusCode.NotFound, "This learner has no premium record")
        if (existing.source != SOURCE_ADMIN) conflict("This learner pays through ${existing.source}. Change it there, not here.")
        repository.delete(id)
        audit.record(actor, "plan.revoke", id, null, ip)
        return lookup(id)
    }

    private fun checkId(userId: String): String {
        if (!USER_ID.matches(userId)) bad("That is not a user id (it looks like 3f2b8c1e-0000-4000-8000-000000000000)")
        return userId.lowercase()
    }

    private fun dto(s: StoredSubscription, email: String? = null): PlanAdminDto {
        val active = PlanService.isActive(s, clock.instant())
        return PlanAdminDto(s.userId, if (active) PlanNames.PREMIUM else PlanNames.FREE, s.source, s.status, s.currentPeriodEnd?.toString(), s.note, s.updatedAt.toString(), email)
    }

    private companion object {
        const val SOURCE_ADMIN = "admin"
        const val MAX_LIST = 200
        const val MAX_DAYS = 3650
        const val MAX_NOTE = 200
        const val MAX_EMAIL = 254
        val USER_ID = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
    }
}
