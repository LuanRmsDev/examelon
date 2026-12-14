package app.examelon.server.feature.admin

import app.examelon.server.core.ApiError
import app.examelon.server.domain.admin.EnrollResponse
import app.examelon.server.domain.admin.GoTrueUnavailable
import app.examelon.server.domain.admin.LoginRequest
import app.examelon.server.domain.admin.LoginResponse
import app.examelon.server.domain.admin.SessionResponse
import app.examelon.server.domain.admin.VerifyRequest
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post

fun Route.authRoutes(d: AdminDeps) {
    post("/login") {
        if (!call.csrfOk()) return@post call.blocked()
        val ip = call.clientIp()
        val body = runCatching { call.receive<LoginRequest>() }.getOrNull()
        if (body == null || body.email.length > 254 || body.password.length !in 1..256) {
            return@post call.respond(HttpStatusCode.BadRequest, ApiError("Enter your e-mail and password"))
        }
        val byIp = AttemptLimiter.key("ip", ip)
        val byAccount = AttemptLimiter.key("acct", body.email)
        if (!d.loginLimiter.allowed(byIp) || !d.loginLimiter.allowed(byAccount)) return@post call.tooMany()
        val session = try { d.gotrue.passwordLogin(body.email.trim(), body.password) } catch (e: GoTrueUnavailable) { return@post call.unavailable(e) }
        // One answer for every refusal, so the form never reveals which e-mails exist or are admins.
        if (session == null || !session.emailConfirmed || !d.config.isAdmin(session.email)) {
            d.loginLimiter.fail(byIp); d.loginLimiter.fail(byAccount)
            runCatching { d.audit.record(body.email.trim().take(254), "login.denied", null, null, ip) }
            return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Wrong e-mail or password"))
        }
        val factors = try { d.gotrue.factors(session.accessToken) } catch (e: GoTrueUnavailable) { return@post call.unavailable(e) }
        val totp = factors.firstOrNull { it.type == "totp" && it.verified }
        call.cookie(PENDING, session.accessToken, PENDING_SECONDS)
        call.respond(LoginResponse(if (totp != null) "mfa_verify" else "mfa_enroll", totp?.id))
    }

    post("/mfa/enroll") {
        if (!call.csrfOk()) return@post call.blocked()
        val pending = call.pending(d) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Sign in again"))
        try {
            val factors = d.gotrue.factors(pending.token)
            if (factors.any { it.type == "totp" && it.verified }) {
                return@post call.respond(HttpStatusCode.Conflict, ApiError("An authenticator is already set up. Use its code"))
            }
            // A half-finished earlier attempt would make Supabase refuse the same name.
            factors.filter { !it.verified }.forEach { d.gotrue.deleteFactor(pending.token, it.id) }
            val e = d.gotrue.enrollTotp(pending.token)
            call.respond(EnrollResponse(e.factorId, e.qrCode, e.secret))
        } catch (e: GoTrueUnavailable) { call.unavailable(e) }
    }

    post("/mfa/verify") {
        if (!call.csrfOk()) return@post call.blocked()
        val ip = call.clientIp()
        val pending = call.pending(d) ?: return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Sign in again"))
        val body = runCatching { call.receive<VerifyRequest>() }.getOrNull()
        if (body == null || !Regex("^\\d{6}$").matches(body.code) || !Regex("^[A-Za-z0-9-]{8,64}$").matches(body.factorId)) {
            return@post call.respond(HttpStatusCode.BadRequest, ApiError("Enter the 6-digit code"))
        }
        val byIp = AttemptLimiter.key("ip", ip)
        val byUser = AttemptLimiter.key("mfa", pending.userId)
        if (!d.loginLimiter.allowed(byIp) || !d.loginLimiter.allowed(byUser)) return@post call.tooMany()
        val session = try {
            // The factor must be one of this user's own.
            if (d.gotrue.factors(pending.token).none { it.id == body.factorId && it.type == "totp" }) null
            else d.gotrue.challenge(pending.token, body.factorId)?.let { d.gotrue.verify(pending.token, body.factorId, it, body.code) }
        } catch (e: GoTrueUnavailable) { return@post call.unavailable(e) }
        val checked = session?.let { d.verifier.verify(it.accessToken) }
        if (session == null || checked == null || !checked.isAdminSession(d)) {
            d.loginLimiter.fail(byIp); d.loginLimiter.fail(byUser)
            runCatching { d.audit.record(pending.email, "login.mfa_failed", null, null, ip) }
            return@post call.respond(HttpStatusCode.Unauthorized, ApiError("That code did not work. Check the time on your phone and try the next code"))
        }
        d.loginLimiter.reset(byIp); d.loginLimiter.reset(byUser)
        call.startSession(session)
        d.audit.record(pending.email, "login", null, null, ip)
        call.respond(SessionResponse(pending.email, checked.expiresAt.epochSecond))
    }

    post("/refresh") {
        if (!call.csrfOk()) return@post call.blocked()
        val refresh = call.request.cookies[REFRESH]
        if (refresh.isNullOrBlank() || refresh.length > 512) return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Sign in again"))
        val session = try { d.gotrue.refresh(refresh) } catch (e: GoTrueUnavailable) { return@post call.unavailable(e) }
        val checked = session?.let { d.verifier.verify(it.accessToken) }
        if (session == null || checked == null || !checked.isAdminSession(d) || checked.sessionId?.let { d.sessions.touch(it) } != true) {
            call.clearSession()
            return@post call.respond(HttpStatusCode.Unauthorized, ApiError("Sign in again"))
        }
        call.startSession(session)
        call.respond(SessionResponse(checked.email.orEmpty(), checked.expiresAt.epochSecond))
    }

    post("/logout") {
        if (!call.csrfOk()) return@post call.blocked()
        val token = call.request.cookies[ACCESS]
        val checked = token?.let { d.verifier.verify(it) }
        checked?.sessionId?.let { d.sessions.revoke(it) }
        if (token != null) runCatching { d.gotrue.signOut(token) }
        checked?.email?.let { runCatching { d.audit.record(it, "logout", null, null, call.clientIp()) } }
        call.clearSession()
        call.respond(HttpStatusCode.NoContent)
    }
}
