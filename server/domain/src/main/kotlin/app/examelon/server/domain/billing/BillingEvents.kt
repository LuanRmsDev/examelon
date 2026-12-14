package app.examelon.server.domain.billing

import java.time.Instant

/** The event ids already applied, so a provider's retry does nothing the second time. */
interface BillingEventStore {
    /** Records [eventId]; false, and nothing changes, when it was recorded before. */
    fun firstTime(eventId: String, at: Instant): Boolean

    /** Forgets ids older than [before]: providers stop retrying long before that. */
    fun purgeBefore(before: Instant)

    /** Forgets [eventId], so a failed attempt can be retried by the provider. */
    fun forget(eventId: String)
}

class InMemoryBillingEventStore : BillingEventStore {
    private val seen = HashMap<String, Instant>()
    override fun firstTime(eventId: String, at: Instant) = synchronized(seen) { seen.putIfAbsent(eventId, at) == null }
    override fun purgeBefore(before: Instant) { synchronized(seen) { seen.values.removeAll { it.isBefore(before) } } }
    override fun forget(eventId: String) { synchronized(seen) { seen.remove(eventId) } }
}
