
package app.examelon.server

import app.examelon.server.platform.RateLimiter
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RateLimiterTest {
    private class Ticking(var now: Instant = Instant.parse("2026-12-02T10:00:00Z")) : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
        override fun instant(): Instant = now
    }

    @Test
    fun allowsTheLimitThenRefusesUntilTheWindowPasses() {
        val clock = Ticking()
        val limiter = RateLimiter(3, Duration.ofMinutes(1), clock)
        repeat(3) { assertTrue(limiter.tryAcquire("a")) }
        assertFalse(limiter.tryAcquire("a"))
        assertFalse(limiter.tryAcquire("a"), "a refused request is not counted, and does not extend the wait")
        clock.now = clock.now.plusSeconds(61)
        assertTrue(limiter.tryAcquire("a"))
    }

    @Test
    fun eachKeyHasItsOwnAllowance() {
        val limiter = RateLimiter(1, Duration.ofMinutes(1), Ticking())
        assertTrue(limiter.tryAcquire("a"))
        assertTrue(limiter.tryAcquire("b"))
        assertFalse(limiter.tryAcquire("a"))
    }

    @Test
    fun tellsHowLongToWait() {
        val clock = Ticking()
        val limiter = RateLimiter(1, Duration.ofMinutes(1), clock)
        limiter.tryAcquire("a")
        clock.now = clock.now.plusSeconds(20)
        assertEquals(41, limiter.retryAfterSeconds("a"))
        assertEquals(1, limiter.retryAfterSeconds("never-seen"))
    }
}
