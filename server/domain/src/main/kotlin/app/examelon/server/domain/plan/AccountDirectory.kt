package app.examelon.server.domain.plan

/** A learner's account as the dashboard needs to name it: the id the rest of the server uses, and the e-mail they signed up with. */
data class AccountRef(val id: String, val email: String)

/** One account as the user list shows it. The times are ISO-8601 instants, or null when Supabase has none. */
data class AccountInfo(val id: String, val email: String, val createdAt: String?, val lastSignInAt: String?, val suspended: Boolean = false)

/** One page of accounts, newest sign-up first, with how many match in all. */
data class AccountPage(val total: Int, val accounts: List<AccountInfo>)

/** The list of accounts cannot be read (no Supabase database here, or the read failed). Said out loud, never shown as "no users". */
class AccountsUnavailable(message: String) : RuntimeException(message)

/**
 * Lets an administrator find a learner by e-mail instead of pasting a user id. The adapter reads Supabase's own user list;
 * the server has no Supabase secret key and never writes there.
 */
interface AccountDirectory {
    /** The account that signed up with [email] (compared without regard to case), or null. */
    fun findByEmail(email: String): AccountRef?

    /** The e-mail of each id that is known, for showing a name next to an id. Ids it does not know are left out. */
    fun emailsOf(ids: Collection<String>): Map<String, String>

    /** A page of accounts whose e-mail contains [query] (empty means all), newest first. Throws [AccountsUnavailable] when it cannot be read. */
    fun list(query: String, limit: Int, offset: Int): AccountPage = throw AccountsUnavailable("The list of learners cannot be read here.")

    /** One account by id, or null. */
    fun find(id: String): AccountInfo? = null
}

/** Used when the user list cannot be read (local development without Supabase): nothing is found, and the dashboard says so. */
object NoAccounts : AccountDirectory {
    override fun findByEmail(email: String): AccountRef? = null
    override fun emailsOf(ids: Collection<String>): Map<String, String> = emptyMap()
    override fun list(query: String, limit: Int, offset: Int): AccountPage =
        throw AccountsUnavailable("The list of learners needs the Supabase database, which this server is not connected to.")
}
