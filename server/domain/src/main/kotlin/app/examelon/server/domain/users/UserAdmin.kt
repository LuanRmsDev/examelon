package app.examelon.server.domain.users

import app.examelon.server.domain.admin.AdminException
import app.examelon.server.domain.admin.AdminStatus
import app.examelon.server.domain.admin.AuditLog
import app.examelon.server.domain.admin.UserDetailDto
import app.examelon.server.domain.admin.UserListDto
import app.examelon.server.domain.admin.UserProfileDto
import app.examelon.server.domain.admin.UserRowDto
import app.examelon.server.domain.plan.AccountDirectory
import app.examelon.server.domain.plan.AccountInfo
import app.examelon.server.domain.plan.AccountsUnavailable
import app.examelon.server.domain.plan.PlanAdmin
import app.examelon.server.domain.profile.ProfileRepository
import app.examelon.server.domain.results.ResultsRepository
import app.examelon.shared.api.TestKinds

/**
 * The Users page of the dashboard: every account with its plan and level, and one learner in full. Read only here; premium is
 * given and removed through [PlanAdmin]. Opening a learner's details is written to the audit log, because it shows what they
 * told us about themselves. Never shows answers, reviews or recordings.
 */
class UserAdmin(
    private val accounts: AccountDirectory,
    private val plans: PlanAdmin,
    private val profiles: ProfileRepository,
    private val results: ResultsRepository,
    private val audit: AuditLog,
    private val accountAdmin: AccountAdmin = NoAccountAdmin,
    /** Whether an e-mail belongs to an administrator: those accounts are never suspended or deleted from here. */
    private val isAdmin: (String) -> Boolean = { false },
) {
    fun list(query: String, page: Int, pageSize: Int): UserListDto {
        val q = query.trim()
        if (q.length > MAX_QUERY || q.any { it.isISOControl() }) throw AdminException(AdminStatus.BadRequest, "Search with part of an e-mail address")
        val size = pageSize.coerceIn(1, MAX_PAGE)
        val number = page.coerceAtLeast(1)
        val found = unavailable { accounts.list(q, size, (number - 1) * size) }
        val users = found.accounts.map { a ->
            UserRowDto(
                a.id, a.email, a.createdAt, a.lastSignInAt, a.suspended, profiles.find(a.id)?.displayName, plans.planNameOf(a.id),
                results.latestSnapshot(a.id)?.overall?.cefr, results.countResults(a.id, TestKinds.PLACEMENT) + results.countResults(a.id, TestKinds.MOCK),
            )
        }
        return UserListDto(found.total, number, size, users)
    }

    fun detail(actor: String, ip: String?, userId: String): UserDetailDto {
        if (!USER_ID.matches(userId)) throw AdminException(AdminStatus.BadRequest, "That is not a user id")
        val id = userId.lowercase()
        val account = unavailable { accounts.find(id) } ?: throw AdminException(AdminStatus.NotFound, "No learner with this id")
        audit.record(actor, "user.view", id, null, ip)
        return detailOf(account)
    }

    private fun detailOf(account: AccountInfo): UserDetailDto {
        val id = account.id
        val p = profiles.find(id)
        return UserDetailDto(
            account.id, account.email, account.createdAt, account.lastSignInAt, account.suspended,
            p?.let { UserProfileDto(it.displayName, it.birthYear, it.country, it.nativeLanguage, it.goals, it.targetExam, it.dailyMinutes) },
            plans.lookup(id), results.latestSnapshot(id), results.results(id, MAX_TESTS),
        )
    }

    /** Blocks or unblocks signing in. Never an administrator, and never yourself. */
    fun setSuspended(actor: String, ip: String?, userId: String, suspended: Boolean): UserDetailDto {
        val account = target(actor, userId)
        unavailable { accountAdmin.setSuspended(account.id, suspended) }
        audit.record(actor, if (suspended) "user.suspend" else "user.unsuspend", account.id, null, ip)
        return detailOf(unavailable { accounts.find(account.id) } ?: account)
    }

    /**
     * Deletes the account and everything stored about the learner. The learner's e-mail must be typed again, and an account that
     * pays through a store or a card is refused: the server cannot cancel their subscription, so they cancel it there first.
     */
    fun delete(actor: String, ip: String?, userId: String, confirmEmail: String) {
        val account = target(actor, userId)
        if (!confirmEmail.trim().equals(account.email, ignoreCase = true)) throw AdminException(AdminStatus.BadRequest, "Type the learner's e-mail address to confirm")
        val plan = plans.lookup(account.id)
        if (plan.plan == "premium" && plan.source != null && plan.source != "admin") {
            throw AdminException(AdminStatus.Conflict, "This learner pays through ${plan.source}. They must cancel there first, or the subscription keeps charging.")
        }
        if (!unavailable { accountAdmin.delete(account.id) }) throw AdminException(AdminStatus.NotFound, "No learner with this id")
        // The audit entry names the account by id only: their e-mail leaves with them.
        audit.record(actor, "user.delete", account.id, null, ip)
    }

    private fun target(actor: String, userId: String): AccountInfo {
        if (!USER_ID.matches(userId)) throw AdminException(AdminStatus.BadRequest, "That is not a user id")
        val account = unavailable { accounts.find(userId.lowercase()) } ?: throw AdminException(AdminStatus.NotFound, "No learner with this id")
        if (account.email.equals(actor, ignoreCase = true) || isAdmin(account.email)) {
            throw AdminException(AdminStatus.BadRequest, "This is an administrator account. It cannot be suspended or deleted from here.")
        }
        return account
    }

    /** A directory that cannot be read is an error the administrator sees, not an empty list. */
    private fun <T> unavailable(read: () -> T): T = try {
        read()
    } catch (e: AccountsUnavailable) {
        throw AdminException(AdminStatus.ServiceUnavailable, e.message ?: "The learners cannot be read")
    }

    private companion object {
        const val MAX_QUERY = 100
        const val MAX_PAGE = 50
        const val MAX_TESTS = 50
        val USER_ID = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
    }
}
