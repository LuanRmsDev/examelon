package app.examelon.server.domain.users

import app.examelon.server.domain.plan.AccountsUnavailable

/**
 * What an administrator may do to a learner's account itself. The adapter writes to Supabase's own tables with the server's
 * database role (the server has no Supabase secret key); a fake stands in for it in tests.
 */
interface AccountAdmin {
    /**
     * Blocks or unblocks signing in. Blocking also ends the learner's sessions, so they cannot get a new access token; one they
     * already hold works until it expires (at most an hour). False when there is no such account.
     */
    fun setSuspended(id: String, suspended: Boolean): Boolean

    /** Deletes the account and everything stored about the learner, in one transaction. False when there is no such account. */
    fun delete(id: String): Boolean
}

/** Used when there is no Supabase database (local development): nothing can be changed, and the dashboard says so. */
object NoAccountAdmin : AccountAdmin {
    override fun setSuspended(id: String, suspended: Boolean): Boolean = throw AccountsUnavailable("Accounts cannot be changed here: the server is not connected to the Supabase database.")
    override fun delete(id: String): Boolean = throw AccountsUnavailable("Accounts cannot be changed here: the server is not connected to the Supabase database.")
}
