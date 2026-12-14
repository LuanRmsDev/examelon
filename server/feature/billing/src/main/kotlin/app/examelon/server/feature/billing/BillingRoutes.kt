package app.examelon.server.feature.billing

import app.examelon.server.core.ApiError
import app.examelon.server.domain.billing.BillingService
import app.examelon.server.platform.RateLimiter
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.header
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.utils.io.readRemaining
import java.security.MessageDigest
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray

/** The settings of the payment webhook. Switched on only when `REVENUECAT_WEBHOOK_SECRET` is set. */
class BillingConfig(val secret: String, val entitlement: String = "premium") {
    init { require(secret.length >= MIN_SECRET) { "REVENUECAT_WEBHOOK_SECRET must be at least $MIN_SECRET characters" } }

    companion object {
        const val MIN_SECRET = 24

        fun fromEnv(): BillingConfig? {
            fun env(name: String) = System.getenv(name)?.takeIf { it.isNotBlank() }
            val secret = env("REVENUECAT_WEBHOOK_SECRET") ?: return null
            return BillingConfig(secret, env("REVENUECAT_ENTITLEMENT") ?: "premium")
        }
    }
}

private const val MAX_BODY = 64 * 1024L

/**
 * `POST /billing/revenuecat`: the payment provider's webhook. **A public route**: no learner token. It is closed by a shared secret
 * in the `Authorization` header (compared in constant time), a size limit and a rate limit, and every event is applied once.
 * Nothing about the caller is trusted but that secret.
 */
fun Route.billingRoutes(service: BillingService, config: BillingConfig, limiter: RateLimiter = RateLimiter(120, Duration.ofMinutes(1))) {
    post("/billing/revenuecat") {
        if (!limiter.tryAcquire("revenuecat")) return@post call.respond(HttpStatusCode.TooManyRequests, ApiError("Too many requests"))
        val given = call.request.header("Authorization").orEmpty()
        val expected = "Bearer ${config.secret}"
        // A fixed-length digest first, so the comparison time does not depend on how much of the secret was right.
        val sha = MessageDigest.getInstance("SHA-256")
        if (!MessageDigest.isEqual(sha.digest(given.toByteArray()), sha.digest(expected.toByteArray()))) {
            return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Unauthorized"))
        }
        val bytes = call.receiveChannel().readRemaining(MAX_BODY + 1).readByteArray()
        if (bytes.size > MAX_BODY) return@post call.respond(HttpStatusCode.PayloadTooLarge, ApiError("Too large"))
        withContext(Dispatchers.IO) { service.handle(bytes.decodeToString()) }
        call.respond(HttpStatusCode.OK, mapOf("ok" to true))
    }
}
