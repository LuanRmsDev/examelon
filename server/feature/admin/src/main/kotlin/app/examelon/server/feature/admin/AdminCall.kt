package app.examelon.server.feature.admin

import app.examelon.server.core.ApiError
import app.examelon.server.domain.admin.AdminException
import app.examelon.server.domain.admin.GoTrueSession
import io.ktor.http.Cookie
import io.ktor.http.CookieEncoding
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.callid.callId
import io.ktor.server.response.respond
import org.slf4j.LoggerFactory

val log = LoggerFactory.getLogger("app.examelon.server.admin")

const val ACCESS = "exl_admin"
const val REFRESH = "exl_refresh"
const val PENDING = "exl_pending"
const val CSRF_HEADER = "X-Examelon-Admin"
const val PENDING_SECONDS = 600L

/** Every dashboard request: same-origin, signed in with a second factor, e-mail on the list, session alive. */
suspend fun ApplicationCall.admin(d: AdminDeps, block: suspend (AdminPrincipal) -> Unit) {
    if (!csrfOk()) return blocked()
    val token = request.cookies[ACCESS] ?: return respond(HttpStatusCode.Unauthorized, ApiError("Sign in required"))
    val checked = d.verifier.verify(token) ?: return respond(HttpStatusCode.Unauthorized, ApiError("Sign in required"))
    if (checked.assurance != "aal2" || !checked.usedTotp) return respond(HttpStatusCode.Unauthorized, ApiError("Sign in required"))
    val email = checked.email
    if (!d.config.isAdmin(email)) return respond(HttpStatusCode.Forbidden, ApiError("This account is not an admin"))
    val sessionId = checked.sessionId ?: return respond(HttpStatusCode.Unauthorized, ApiError("Sign in required"))
    if (!d.sessions.touch(sessionId)) return respond(HttpStatusCode.Unauthorized, ApiError("Your session ended. Sign in again"))
    try {
        block(AdminPrincipal(email!!, checked.userId, sessionId, checked.expiresAt))
    } catch (e: AdminException) {
        respond(HttpStatusCode.fromValue(e.status), ApiError(e.message ?: "Request refused"))
    } catch (e: Exception) {
        log.error("Admin request failed [${callId}]: ${request.local.method.value} ${request.local.uri}", e)
        respond(HttpStatusCode.InternalServerError, ApiError("Something went wrong on the server"))
    }
}

fun VerifiedToken.isAdminSession(d: AdminDeps) =
    assurance == "aal2" && usedTotp && d.config.isAdmin(email) && sessionId != null

class Pending(val token: String, val userId: String, val email: String)

/** The half-signed-in state between the password and the code. It can only reach the two MFA endpoints. */
fun ApplicationCall.pending(d: AdminDeps): Pending? {
    val token = request.cookies[PENDING] ?: return null
    val checked = d.verifier.verify(token) ?: return null
    if (!d.config.isAdmin(checked.email)) return null
    return Pending(token, checked.userId, checked.email!!)
}

fun ApplicationCall.startSession(s: GoTrueSession) {
    val maxAge = s.expiresInSeconds.coerceIn(60, 3600)
    cookie(ACCESS, s.accessToken, maxAge)
    cookie(REFRESH, s.refreshToken, 12 * 3600)
    cookie(PENDING, "", 0)
}

fun ApplicationCall.clearSession() {
    cookie(ACCESS, "", 0); cookie(REFRESH, "", 0); cookie(PENDING, "", 0)
}

fun ApplicationCall.cookie(name: String, value: String, maxAgeSeconds: Long) {
    response.cookies.append(
        Cookie(name, value, CookieEncoding.RAW, maxAge = maxAgeSeconds.toInt(), path = "/admin", secure = isHttps(), httpOnly = true, extensions = mapOf("SameSite" to "Strict")),
    )
}

fun ApplicationCall.isHttps() =
    request.headers["X-Forwarded-Proto"]?.substringBefore(',')?.trim().equals("https", ignoreCase = true) || request.local.scheme == "https"

/** Behind Caddy, which replaces any X-Forwarded-For a visitor sends with the real address. */
fun ApplicationCall.clientIp(): String =
    request.headers["X-Forwarded-For"]?.substringBefore(',')?.trim()?.takeIf { it.isNotEmpty() }?.take(64) ?: request.local.remoteAddress

/**
 * Writes must come from the dashboard page itself: our own header (which a browser will not add to a cross-site
 * request without a CORS preflight, which we never grant) and, when the browser sends it, a matching Origin.
 */
fun ApplicationCall.csrfOk(): Boolean {
    val method = request.local.method
    if (method == HttpMethod.Get || method == HttpMethod.Head) return true
    if (request.headers[CSRF_HEADER] != "1") return false
    val origin = request.headers[HttpHeaders.Origin] ?: return true
    val scheme = if (isHttps()) "https" else "http"
    // A browser leaves the port out of Origin when it is the default one, and a Host header may or may not carry it.
    val host = (request.headers[HttpHeaders.Host] ?: "${request.local.serverHost}:${request.local.serverPort}")
        .removeSuffix(if (scheme == "https") ":443" else ":80")
    return origin.equals("$scheme://$host", ignoreCase = true)
}

suspend fun ApplicationCall.blocked() = respond(HttpStatusCode.Forbidden, ApiError("Blocked request"))
suspend fun ApplicationCall.tooMany() = respond(HttpStatusCode.TooManyRequests, ApiError("Too many attempts. Try again in 15 minutes"))
suspend fun ApplicationCall.unavailable(e: Exception): Unit {
    log.error("Supabase Auth problem", e)
    respond(HttpStatusCode.ServiceUnavailable, ApiError("Sign-in is unavailable right now. Try again in a minute"))
}
