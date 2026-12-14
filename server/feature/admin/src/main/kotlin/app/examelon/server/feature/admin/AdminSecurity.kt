package app.examelon.server.feature.admin

import app.examelon.server.platform.SupabaseAuthConfig
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.auth0.jwt.exceptions.JWTVerificationException
import java.security.MessageDigest
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Who may open the dashboard: the e-mails in `ADMIN_EMAILS`, signed in with a password **and** a TOTP code.
 * Nothing else in the code names a person; the list lives in the deployment settings.
 */
class AdminConfig(emails: Collection<String>) {
    private val allowed = emails.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
    val adminCount: Int get() = allowed.size
    fun isAdmin(email: String?) = email != null && email.trim().lowercase() in allowed

    companion object {
        fun parse(raw: String?) = AdminConfig(raw.orEmpty().split(',', ';', ' ', '\n'))
    }
}

/** A request that passed every check: valid signature, second factor done, e-mail on the list, session alive. */
data class AdminPrincipal(val email: String, val userId: String, val sessionId: String, val expiresAt: Instant)

/** The claims of a Supabase access token that the dashboard cares about. */
data class VerifiedToken(
    val userId: String,
    val email: String?,
    val sessionId: String?,
    /** `aal2` once the user has passed a second factor in this session. */
    val assurance: String?,
    val usedTotp: Boolean,
    val expiresAt: Instant,
)

/** Checks a token against the project's public signing keys, exactly like the app's own API does. */
class AdminTokenVerifier(private val config: SupabaseAuthConfig) {
    fun verify(token: String): VerifiedToken? = try {
        val decoded = JWT.decode(token)
        val jwk = config.jwkProvider.get(decoded.keyId)
        val algorithm = when (jwk.algorithm ?: decoded.algorithm) {
            "ES256" -> Algorithm.ECDSA256(jwk.publicKey as ECPublicKey, null)
            "RS256" -> Algorithm.RSA256(jwk.publicKey as RSAPublicKey, null)
            else -> null
        }
        if (algorithm == null) null else {
            val checked = JWT.require(algorithm).withIssuer(config.issuer).withAudience(config.audience).acceptLeeway(5).build().verify(token)
            val amr = checked.getClaim("amr").asList(Map::class.java).orEmpty()
            VerifiedToken(
                userId = checked.subject ?: return null,
                email = checked.getClaim("email").asString(),
                sessionId = checked.getClaim("session_id").asString(),
                assurance = checked.getClaim("aal").asString(),
                usedTotp = amr.any { it["method"] == "totp" },
                expiresAt = checked.expiresAtAsInstant ?: return null,
            )
        }
    } catch (e: JWTVerificationException) {
        null
    } catch (e: Exception) {
        null
    }
}

/**
 * Dashboard sessions the server knows about. A token alone is not enough: the session must have been used in the
 * last [idle] and started less than [absolute] ago, and signing out ends it at once.
 * The registry lives in memory, so a restart starts everyone's clock again.
 */
class AdminSessions(
    private val clock: Clock = Clock.systemUTC(),
    private val idle: Duration = Duration.ofMinutes(30),
    private val absolute: Duration = Duration.ofHours(12),
) {
    private class Entry(val started: Instant, var lastSeen: Instant)
    private val live = ConcurrentHashMap<String, Entry>()
    private val revoked = ConcurrentHashMap<String, Instant>()

    /** Counts a request against the session. False when it is revoked, idle for too long, or too old. */
    fun touch(sessionId: String): Boolean {
        val now = clock.instant()
        purge(now)
        if (revoked.containsKey(sessionId)) return false
        val entry = live.computeIfAbsent(sessionId) { Entry(now, now) }
        if (Duration.between(entry.lastSeen, now) > idle || Duration.between(entry.started, now) > absolute) {
            revoke(sessionId)
            return false
        }
        entry.lastSeen = now
        return true
    }

    fun revoke(sessionId: String) {
        live.remove(sessionId)
        revoked[sessionId] = clock.instant()
    }

    fun activeCount(): Int = live.size

    private fun purge(now: Instant) {
        revoked.entries.removeIf { Duration.between(it.value, now) > Duration.ofHours(25) }
        live.entries.removeIf { Duration.between(it.value.lastSeen, now) > absolute }
    }
}

/** Slows down guessing: at most [max] failures per key inside [window]. */
class AttemptLimiter(
    private val max: Int = 5,
    private val window: Duration = Duration.ofMinutes(15),
    private val clock: Clock = Clock.systemUTC(),
) {
    private val failures = HashMap<String, ArrayDeque<Instant>>()

    fun allowed(key: String): Boolean = synchronized(failures) { recent(key).size < max }

    fun fail(key: String) = synchronized(failures) { failures.getOrPut(key) { ArrayDeque() }.addLast(clock.instant()) }

    fun reset(key: String) = synchronized(failures) { failures.remove(key); Unit }

    /** The failures still inside the window; drops the key once it has none. */
    private fun recent(key: String): List<Instant> {
        val list = failures[key] ?: return emptyList()
        val cutoff = clock.instant().minus(window)
        while (list.isNotEmpty() && list.first().isBefore(cutoff)) list.removeFirst()
        if (list.isEmpty()) failures.remove(key)
        return list
    }

    companion object {
        fun key(prefix: String, value: String) =
            prefix + ":" + MessageDigest.getInstance("SHA-256").digest(value.lowercase().toByteArray()).take(8).joinToString("") { "%02x".format(it) }
    }
}
