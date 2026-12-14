package app.examelon.server.feature.admin

import app.examelon.server.core.ApiError
import app.examelon.server.domain.admin.AdminException
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.callid.callId
import io.ktor.server.response.respond
import java.security.MessageDigest
import java.time.Clock
import java.time.Instant

/**
 * A long random token that may only load listening content (the import and the status changes), so content can be
 * uploaded from a script. The server keeps its SHA-256 hash and an expiry, never the token. Without the setting the
 * feature does not exist. Nothing else in the dashboard accepts it.
 */
class ImportToken(private val sha256Hex: String, val expiresAt: Instant, private val clock: Clock = Clock.systemUTC()) {
    fun accepts(presented: String): Boolean {
        if (clock.instant().isAfter(expiresAt)) return false
        val hash = MessageDigest.getInstance("SHA-256").digest(presented.toByteArray()).joinToString("") { "%02x".format(it) }
        return MessageDigest.isEqual(hash.toByteArray(), sha256Hex.toByteArray())
    }

    companion object {
        const val ACTOR = "import-token"
        private val HEX = Regex("^[0-9a-f]{64}$")

        /** [hash] is the hex SHA-256 of the token; [expires] an ISO date or instant (default: 30 days from [now]). Null when off or malformed. */
        fun parse(hash: String?, expires: String?, now: Instant = Instant.now(), clock: Clock = Clock.systemUTC()): ImportToken? {
            val h = hash?.trim()?.lowercase().orEmpty()
            if (!HEX.matches(h)) return null
            val until = expires?.trim().orEmpty().takeIf { it.isNotEmpty() }?.let {
                runCatching { Instant.parse(if ('T' in it) it else "${it}T23:59:59Z") }.getOrNull() ?: return null
            } ?: now.plusSeconds(30L * 24 * 3600)
            return ImportToken(h, until, clock)
        }
    }
}

/** An admin session as usual, or, for content loading only, the import token as `Authorization: Bearer`. */
suspend fun ApplicationCall.adminOrImportToken(d: AdminDeps, block: suspend (actor: String) -> Unit) {
    val header = request.headers[HttpHeaders.Authorization]
    val token = d.importToken
    if (header == null || token == null) return admin(d) { who -> block(who.email) }
    val ip = clientIp()
    if (!d.loginLimiter.allowed("import:$ip")) return respond(HttpStatusCode.TooManyRequests, ApiError("Too many attempts. Try again later"))
    val presented = header.removePrefix("Bearer ").takeIf { header.startsWith("Bearer ") }?.trim().orEmpty()
    if (presented.length < 32 || !token.accepts(presented)) {
        d.loginLimiter.fail("import:$ip")
        return respond(HttpStatusCode.Unauthorized, ApiError("Sign in required"))
    }
    d.loginLimiter.reset("import:$ip")
    try {
        block(ImportToken.ACTOR)
    } catch (e: AdminException) {
        respond(HttpStatusCode.fromValue(e.status), ApiError(e.message ?: "Request refused"))
    } catch (e: Exception) {
        log.error("Import request failed [${callId}]: ${request.local.method.value} ${request.local.uri}", e)
        respond(HttpStatusCode.InternalServerError, ApiError("Something went wrong on the server"))
    }
}
