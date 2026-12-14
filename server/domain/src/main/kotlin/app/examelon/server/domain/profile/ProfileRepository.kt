package app.examelon.server.domain.profile

import app.examelon.shared.api.ProfileRequest
import java.util.concurrent.ConcurrentHashMap

/** What [ProfileService] needs from storage. A fake stands in for it in tests. */
interface ProfileRepository {
    fun find(userId: String): ProfileRequest?

    /** Inserts or replaces the learner's answers. */
    fun save(userId: String, profile: ProfileRequest)
}

/** Used when the server runs without a database (local development): kept in memory until it restarts. */
class InMemoryProfileRepository : ProfileRepository {
    private val rows = ConcurrentHashMap<String, ProfileRequest>()
    override fun find(userId: String) = rows[userId]
    override fun save(userId: String, profile: ProfileRequest) { rows[userId] = profile }
}
