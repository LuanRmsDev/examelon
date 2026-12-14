package app.examelon.server.domain.billing

import app.examelon.server.core.InvalidInput
import app.examelon.server.domain.plan.PlanRepository
import app.examelon.server.domain.plan.StoredSubscription
import app.examelon.shared.api.PlanNames
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/** What happened to a webhook call. Everything but a bad request is answered 200, so the provider stops retrying. */
enum class BillingOutcome { APPLIED, IGNORED, DUPLICATE }

/**
 * Turns RevenueCat's webhook events into the learner's row in `subscriptions` (docs/14, step 7). The server never talks to the
 * stores: the provider does, and tells us. What the server believes about a purchase is only what a verified webhook says.
 *
 * Rules:
 * - the learner is the event's `app_user_id`, which the app sets to the Supabase user id; anything that is not a UUID is ignored;
 * - only events for the configured entitlement count;
 * - an event older than the last one applied to that learner is ignored;
 * - a change by hand (source `admin`) is only replaced by a purchase, never removed by an expiry;
 * - each event id is applied once.
 */
class BillingService(
    private val plans: PlanRepository,
    private val events: BillingEventStore,
    private val entitlement: String = "premium",
    private val clock: Clock = Clock.systemUTC(),
) {
    fun handle(body: String): BillingOutcome {
        val event = try {
            Json.parseToJsonElement(body).jsonObject["event"] as? JsonObject
        } catch (e: Exception) {
            null
        } ?: throw InvalidInput("Not a webhook event")
        val id = event.text("id")?.takeIf { it.length in 1..100 } ?: throw InvalidInput("Not a webhook event")
        val type = event.text("type") ?: throw InvalidInput("Not a webhook event")
        val status = statusOf(type) ?: return BillingOutcome.IGNORED
        val user = event.text("app_user_id")?.takeIf(::isUuid) ?: return BillingOutcome.IGNORED
        val entitlements = (event["entitlement_ids"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
        if (entitlement !in entitlements) return BillingOutcome.IGNORED
        val at = event.long("event_timestamp_ms")?.let(Instant::ofEpochMilli) ?: clock.instant()
        val end = event.long("expiration_at_ms")?.let(Instant::ofEpochMilli)
        val source = if (event.text("store") == "STRIPE") "stripe" else "store"

        val now = clock.instant()
        events.purgeBefore(now.minus(KEEP))
        if (!events.firstTime(id, now)) return BillingOutcome.DUPLICATE
        try {
            val current = plans.subscription(user)
            if (current != null) {
                if (current.providerEventAt != null && !at.isAfter(current.providerEventAt)) return BillingOutcome.IGNORED
                if (current.source == "admin" && status != "active") return BillingOutcome.IGNORED
            }
            plans.save(StoredSubscription(user, PlanNames.PREMIUM, source, status, end, null, now, at))
            return BillingOutcome.APPLIED
        } catch (e: Exception) {
            // Let the provider's retry try again instead of swallowing the event.
            events.forget(id)
            throw e
        }
    }

    private fun statusOf(type: String): String? = when (type) {
        "INITIAL_PURCHASE", "RENEWAL", "PRODUCT_CHANGE", "UNCANCELLATION", "SUBSCRIPTION_EXTENDED", "REFUND_REVERSED",
        "NON_RENEWING_PURCHASE", "TEMPORARY_ENTITLEMENT_GRANT" -> "active"
        "CANCELLATION" -> "canceled" // still premium until the period ends
        "BILLING_ISSUE" -> "grace"
        "EXPIRATION" -> "expired"
        else -> null // TEST, TRANSFER, SUBSCRIPTION_PAUSED and anything newer: nothing to do
    }

    private fun isUuid(s: String) = runCatching { UUID.fromString(s) }.isSuccess && s.length == 36
    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
    private fun JsonObject.long(key: String) = (this[key] as? JsonPrimitive)?.longOrNull

    private companion object { val KEEP: Duration = Duration.ofDays(30) }
}
