package app.examelon.server.plan

/** A learner's account as the dashboard needs to name it: the id the rest of the server uses, and the e-mail they signed up with. */
data class AccountRef(val id: String, val email: String)

/**
 * Lets an administrator find a learner by e-mail instead of pasting a user id. The adapter reads Supabase's own user list;
 * the server has no Supabase secret key and never writes there.
 */
interface AccountDirectory {
    /** The account that signed up with [email] (compared without regard to case), or null. */
    fun findByEmail(email: String): AccountRef?

    /** The e-mail of each id that is known, for showing a name next to an id. Ids it does not know are left out. */
    fun emailsOf(ids: Collection<String>): Map<String, String>
}

/** Used when the user list cannot be read (local development without Supabase): nothing is found, and the dashboard says so. */
object NoAccounts : AccountDirectory {
    override fun findByEmail(email: String): AccountRef? = null
    override fun emailsOf(ids: Collection<String>): Map<String, String> = emptyMap()
}
