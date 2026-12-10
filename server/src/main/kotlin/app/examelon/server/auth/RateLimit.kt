package app.examelon.server.auth

import app.examelon.server.platform.ApiError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.header
import io.ktor.server.response.respond
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Semaphore

/**
 * At most [max] requests per key in any [window]. In memory, which is enough for the one server we run: the limit
 * exists to stop a signed-in account from hammering the endpoints that cost something (speech recognition, database writes).
 */
class RateLimiter(
    private val max: Int,
    private val window: Duration,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val hits = HashMap<String, ArrayDeque<Instant>>()

    /** Counts a request. False, and not counted, when the key has used up its allowance. */
    fun tryAcquire(key: String): Boolean = synchronized(hits) {
        val now = clock.instant()
        if (hits.size > MAX_KEYS) hits.keys.toList().forEach { prune(it, now) }
        val recent = prune(key, now) ?: ArrayDeque<Instant>().also { hits[key] = it }
        if (recent.size >= max) false else { recent.addLast(now); true }
    }

    /** Seconds until the key may try again. */
    fun retryAfterSeconds(key: String): Long = synchronized(hits) {
        val oldest = hits[key]?.firstOrNull() ?: return 1
        (Duration.between(clock.instant(), oldest.plus(window)).seconds + 1).coerceAtLeast(1)
    }

    /** Drops what has left the window; forgets keys with nothing left. */
    private fun prune(key: String, now: Instant): ArrayDeque<Instant>? {
        val list = hits[key] ?: return null
        val cutoff = now.minus(window)
        while (list.isNotEmpty() && list.first().isBefore(cutoff)) list.removeFirst()
        if (list.isEmpty()) { hits.remove(key); return null }
        return list
    }

    private companion object { const val MAX_KEYS = 10_000 }
}

/** Limits that apply to signed-in learners, per account. */
class RateLimits(
    /** Speech recognition: each attempt runs a Whisper process. */
    val attempts: RateLimiter = RateLimiter(12, Duration.ofMinutes(1)),
    /** Speaking answers run Whisper on up to two minutes of audio, so fewer per minute than a clip repeat. */
    val speakingAttempts: RateLimiter = RateLimiter(6, Duration.ofMinutes(1)),
    val checks: RateLimiter = RateLimiter(60, Duration.ofMinutes(1)),
    /** Finished tests are stored, so cap how many a day can add. */
    val submits: RateLimiter = RateLimiter(30, Duration.ofHours(1)),
    /** How many recordings are analysed at once. The server has one CPU: more would slow everyone down. */
    val scoringSlots: Semaphore = Semaphore(2),
)

/** Answers 429 and returns true when the signed-in learner is over the limit. */
suspend fun ApplicationCall.limited(limiter: RateLimiter): Boolean {
    val key = authUser.id
    if (limiter.tryAcquire(key)) return false
    response.header(HttpHeaders.RetryAfter, limiter.retryAfterSeconds(key).toString())
    respond(HttpStatusCode.TooManyRequests, ApiError("Too many requests. Wait a moment and try again."))
    return true
}
