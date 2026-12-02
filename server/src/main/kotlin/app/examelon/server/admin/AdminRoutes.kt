package app.examelon.server.admin

import app.examelon.server.db.AuditLog
import app.examelon.server.db.ClipQuery
import app.examelon.server.db.ClipSort
import app.examelon.server.listenrepeat.ApiError
import io.ktor.http.ContentType
import io.ktor.http.Cookie
import io.ktor.http.CookieEncoding
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.server.application.install
import io.ktor.server.http.content.staticResources
import io.ktor.server.request.receive
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
import org.slf4j.LoggerFactory
import java.time.Clock

/** Everything the dashboard routes need. Built once at startup; null means the dashboard is switched off. */
class AdminDeps(
    val config: AdminConfig,
    val gotrue: GoTrue,
    val verifier: AdminTokenVerifier,
    val sessions: AdminSessions,
    val loginLimiter: AttemptLimiter,
    val listenRepeat: ListenRepeatAdmin,
    /** The listening tests part of the dashboard; null leaves its routes out. */
    val listening: ListeningAdmin? = null,
    val audit: AuditLog,
    val system: () -> SystemDto,
    val publicBaseUrl: String,
    val clock: Clock = Clock.systemUTC(),
)

private val log = LoggerFactory.getLogger("app.examelon.server.admin")

private const val ACCESS = "exl_admin"
private const val REFRESH = "exl_refresh"
private const val PENDING = "exl_pending"
private const val CSRF_HEADER = "X-Examelon-Admin"
private const val PENDING_SECONDS = 600L

private val indexHtml: ByteArray by lazy {
    requireNotNull(AdminDeps::class.java.classLoader.getResourceAsStream("admin/index.html")) { "admin/index.html is missing" }.use { it.readBytes() }
}

private val docsHtml: ByteArray by lazy {
    requireNotNull(AdminDeps::class.java.classLoader.getResourceAsStream("admin/docs.html")) { "admin/docs.html is missing" }.use { it.readBytes() }
}

/** The hand-written OpenAPI description of every endpoint, shown by Swagger UI at /admin/docs. */
private val openApiYaml: ByteArray by lazy {
    requireNotNull(AdminDeps::class.java.classLoader.getResourceAsStream("admin/openapi.yaml")) { "admin/openapi.yaml is missing" }.use { it.readBytes() }
}

/** Swagger UI, bundled from the webjar so the page loads nothing from outside. */
private const val SWAGGER_UI_PACKAGE = "META-INF/resources/webjars/swagger-ui/5.36.0"
private val SWAGGER_UI_FILES = setOf("swagger-ui-bundle.js", "swagger-ui.css")

/** Headers that lock the pages down: no scripts but our own, no framing, no caching, no referrer. */
private fun securityHeaders(publicBaseUrl: String) = createRouteScopedPlugin("AdminSecurityHeaders") {
    onCall { call ->
        val h = call.response.headers
        h.append(HttpHeaders.CacheControl, "no-store")
        // Swagger UI sets style attributes, which 'self' alone would block. Only the docs page gets this allowance.
        val styles = if (call.request.local.uri.startsWith("/admin/docs")) "'self' 'unsafe-inline'" else "'self'"
        h.append("Content-Security-Policy",
            "default-src 'none'; script-src 'self'; style-src $styles; img-src 'self' data:; media-src ${publicBaseUrl.trimEnd('/')} blob:; " +
                "connect-src 'self'; font-src 'self'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'")
        h.append("X-Frame-Options", "DENY")
        h.append("X-Content-Type-Options", "nosniff")
        h.append("Referrer-Policy", "no-referrer")
        h.append("Cross-Origin-Opener-Policy", "same-origin")
        h.append("Cross-Origin-Resource-Policy", "same-origin")
        h.append("Permissions-Policy", "camera=(), microphone=(), geolocation=(), payment=()")
    }
}

fun Route.adminRoutes(d: AdminDeps) {
    route("/admin") {
        install(securityHeaders(d.publicBaseUrl))
        get { call.respondBytes(indexHtml, ContentType.Text.Html) }
        get("/") { call.respondRedirect("/admin", permanent = false) }
        staticResources("/assets", "admin/assets")
        // The page and the Swagger UI files are not secret. The API description is, and needs an admin session.
        get("/docs") { call.respondBytes(docsHtml, ContentType.Text.Html) }
        get("/docs/") { call.respondRedirect("/admin/docs", permanent = false) }
        get("/docs/ui/{file}") {
            // Not staticResources: it reads the dots in the version folder as package separators.
            val name = call.parameters["file"].orEmpty()
            val bytes = if (name in SWAGGER_UI_FILES) AdminDeps::class.java.classLoader.getResourceAsStream("$SWAGGER_UI_PACKAGE/$name")?.use { it.readBytes() } else null
            if (bytes == null) call.respond(HttpStatusCode.NotFound, ApiError("Not found"))
            else call.respondBytes(bytes, (if (name.endsWith(".css")) ContentType.Text.CSS else ContentType.Text.JavaScript))
        }
        route("/api") {
            authRoutes(d)
            dataRoutes(d)
        }
    }
}

private fun Route.authRoutes(d: AdminDeps) {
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

private fun Route.dataRoutes(d: AdminDeps) {
    val lr = d.listenRepeat

    get("/session") { call.admin(d) { who -> call.respond(SessionResponse(who.email, who.expiresAt.epochSecond)) } }
    get("/features") { call.admin(d) { call.respond(listOf(lr.card())) } }
    get("/system") { call.admin(d) { call.respond(d.system()) } }
    get("/openapi.yaml") { call.admin(d) { call.respondBytes(openApiYaml, ContentType.parse("application/yaml")) } }

    get("/audit") {
        call.admin(d) {
            val q = call.request.queryParameters
            val page = d.audit.list(q["page"]?.toIntOrNull() ?: 1, q["pageSize"]?.toIntOrNull() ?: 50, q["action"]?.take(64))
            call.respond(AuditPageDto(page.items.map { AuditEntryDto(it.id, it.at.toString(), it.actor, it.action, it.target, it.detail, it.ip) }, page.total, page.page, page.pageSize))
        }
    }

    d.listening?.let { la ->
        route("/listening") {
            get("/tests") { call.admin(d) { call.respond(la.tests()) } }
            get("/passages") { call.admin(d) { call.respond(la.passages()) } }

            post("/import") {
                call.admin(d) { who ->
                    val form = call.readBundleForm()
                    val bundle = form.bundle ?: throw AdminException(HttpStatusCode.BadRequest, "Choose listening.json")
                    call.respond(HttpStatusCode.Created, la.import(who.email, call.clientIp(), bundle, form.audio, form.status))
                }
            }

            patch("/tests/{id}/status") {
                call.admin(d) { who ->
                    val body = runCatching { call.receive<StatusRequest>() }.getOrNull() ?: throw AdminException(HttpStatusCode.BadRequest, "Invalid request")
                    call.respond(la.setTestStatus(who.email, call.clientIp(), call.contentId(), body.status))
                }
            }

            patch("/passages/{id}/status") {
                call.admin(d) { who ->
                    val body = runCatching { call.receive<StatusRequest>() }.getOrNull() ?: throw AdminException(HttpStatusCode.BadRequest, "Invalid request")
                    call.respond(la.setPassageStatus(who.email, call.clientIp(), call.contentId(), body.status))
                }
            }
        }
    }

    route("/listen-repeat") {
        get("/summary") { call.admin(d) { call.respond(lr.summary()) } }
        get("/accents") { call.admin(d) { call.respond(lr.accents()) } }

        get("/clips") {
            call.admin(d) {
                val q = call.request.queryParameters
                val sort = ClipSort.entries.firstOrNull { it.name.equals(q["sort"], ignoreCase = true) } ?: ClipSort.ID
                val page = lr.list(
                    ClipQuery(
                        text = q["q"]?.take(100), accent = q["accent"]?.take(64), length = q["length"]?.lowercase()?.takeIf { it in setOf("short", "medium", "long") },
                        active = q["active"]?.let { it == "true" }.takeIf { q["active"] in setOf("true", "false") },
                        sort = sort, descending = q["dir"] == "desc", page = q["page"]?.toIntOrNull() ?: 1, pageSize = q["pageSize"]?.toIntOrNull() ?: 25,
                    ),
                )
                call.respond(ClipPageDto(page.items, page.total, page.page, page.pageSize))
            }
        }

        post("/clips") {
            call.admin(d) { who ->
                val form = call.readForm()
                val audio = form.file ?: throw AdminException(HttpStatusCode.BadRequest, "Choose an MP3 file")
                val created = lr.create(
                    who.email, call.clientIp(),
                    NewClip(audio, form.fileName, form.fields["text"].orEmpty(), form.fields["accent"].orEmpty(), form.fields["license"]?.ifBlank { null },
                        form.fields["source"]?.ifBlank { null }, form.fields["allowDuplicateText"] == "true"),
                )
                call.respond(HttpStatusCode.Created, created)
            }
        }

        patch("/clips/{id}") {
            call.admin(d) { who ->
                val body = runCatching { call.receive<EditRequest>() }.getOrNull() ?: throw AdminException(HttpStatusCode.BadRequest, "Invalid request")
                call.respond(lr.edit(who.email, call.clientIp(), call.clipId(), body))
            }
        }

        put("/clips/{id}/audio") {
            call.admin(d) { who ->
                val audio = call.readForm().file ?: throw AdminException(HttpStatusCode.BadRequest, "Choose an MP3 file")
                call.respond(lr.replaceAudio(who.email, call.clientIp(), call.clipId(), audio))
            }
        }

        post("/clips/active") {
            call.admin(d) { who ->
                val body = runCatching { call.receive<BulkActiveRequest>() }.getOrNull() ?: throw AdminException(HttpStatusCode.BadRequest, "Invalid request")
                body.ids.forEach { requireClipId(it) }
                call.respond(BulkActiveResponse(lr.setActive(who.email, call.clientIp(), body.ids, body.active)))
            }
        }

        delete("/clips/{id}") {
            call.admin(d) { who ->
                val id = call.clipId()
                // Deleting is final, so the id must be typed back in the confirmation header.
                if (call.request.headers["X-Confirm-Delete"] != id) throw AdminException(HttpStatusCode.PreconditionFailed, "Type the clip id to confirm the deletion")
                call.respond(lr.delete(who.email, call.clientIp(), id))
            }
        }

        post("/refresh") {
            call.admin(d) { who -> call.respond(mapOf("clips" to lr.refreshCatalog(who.email, call.clientIp()))) }
        }
    }
}

/** Every dashboard request: same-origin, signed in with a second factor, e-mail on the list, session alive. */
private suspend fun ApplicationCall.admin(d: AdminDeps, block: suspend (AdminPrincipal) -> Unit) {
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
        respond(e.status, ApiError(e.message ?: "Request refused"))
    } catch (e: Exception) {
        log.error("Admin request failed: ${request.local.method.value} ${request.local.uri}", e)
        respond(HttpStatusCode.InternalServerError, ApiError("Something went wrong on the server"))
    }
}

private fun VerifiedToken.isAdminSession(d: AdminDeps) =
    assurance == "aal2" && usedTotp && d.config.isAdmin(email) && sessionId != null

private class Pending(val token: String, val userId: String, val email: String)

/** The half-signed-in state between the password and the code. It can only reach the two MFA endpoints. */
private fun ApplicationCall.pending(d: AdminDeps): Pending? {
    val token = request.cookies[PENDING] ?: return null
    val checked = d.verifier.verify(token) ?: return null
    if (!d.config.isAdmin(checked.email)) return null
    return Pending(token, checked.userId, checked.email!!)
}

private fun ApplicationCall.startSession(s: GoTrueSession) {
    val maxAge = s.expiresInSeconds.coerceIn(60, 3600)
    cookie(ACCESS, s.accessToken, maxAge)
    cookie(REFRESH, s.refreshToken, 12 * 3600)
    cookie(PENDING, "", 0)
}

private fun ApplicationCall.clearSession() {
    cookie(ACCESS, "", 0); cookie(REFRESH, "", 0); cookie(PENDING, "", 0)
}

private fun ApplicationCall.cookie(name: String, value: String, maxAgeSeconds: Long) {
    response.cookies.append(
        Cookie(name, value, CookieEncoding.RAW, maxAge = maxAgeSeconds.toInt(), path = "/admin", secure = isHttps(), httpOnly = true, extensions = mapOf("SameSite" to "Strict")),
    )
}

private fun ApplicationCall.isHttps() =
    request.headers["X-Forwarded-Proto"]?.substringBefore(',')?.trim().equals("https", ignoreCase = true) || request.local.scheme == "https"

/** Behind Caddy, which replaces any X-Forwarded-For a visitor sends with the real address. */
private fun ApplicationCall.clientIp(): String =
    request.headers["X-Forwarded-For"]?.substringBefore(',')?.trim()?.takeIf { it.isNotEmpty() }?.take(64) ?: request.local.remoteAddress

/**
 * Writes must come from the dashboard page itself: our own header (which a browser will not add to a cross-site
 * request without a CORS preflight, which we never grant) and, when the browser sends it, a matching Origin.
 */
private fun ApplicationCall.csrfOk(): Boolean {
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

private suspend fun ApplicationCall.blocked() = respond(HttpStatusCode.Forbidden, ApiError("Blocked request"))
private suspend fun ApplicationCall.tooMany() = respond(HttpStatusCode.TooManyRequests, ApiError("Too many attempts. Try again in 15 minutes"))
private suspend fun ApplicationCall.unavailable(e: Exception): Unit {
    log.error("Supabase Auth problem", e)
    respond(HttpStatusCode.ServiceUnavailable, ApiError("Sign-in is unavailable right now. Try again in a minute"))
}

private fun requireClipId(id: String) {
    if (!Regex("^[a-z0-9][a-z0-9-]{0,63}$").matches(id)) throw AdminException(HttpStatusCode.BadRequest, "Invalid clip id")
}

private fun ApplicationCall.clipId(): String = (parameters["id"] ?: "").also(::requireClipId)

private class Form(val fields: Map<String, String>, val file: ByteArray?, val fileName: String?)

private suspend fun ApplicationCall.readForm(): Form {
    val fields = mutableMapOf<String, String>()
    var file: ByteArray? = null
    var fileName: String? = null
    // The parser also refuses anything over this limit, but by failing the whole request, so say no first and cleanly.
    val limit = ListenRepeatAdmin.MAX_AUDIO_BYTES + 256 * 1024L
    if ((request.headers[HttpHeaders.ContentLength]?.toLongOrNull() ?: 0L) > limit) {
        throw AdminException(HttpStatusCode.PayloadTooLarge, "The upload is too large. Audio files can be up to 2 MB")
    }
    try {
        receiveMultipart(formFieldLimit = limit).forEachPart { part ->
            when (part) {
                is PartData.FormItem -> if (fields.size < 20) fields[part.name.orEmpty()] = part.value
                is PartData.FileItem -> if (part.name == "file" && file == null) {
                    file = part.provider().readRemaining(ListenRepeatAdmin.MAX_AUDIO_BYTES + 1L).readByteArray()
                    fileName = part.originalFileName
                }
                else -> {}
            }
            part.dispose()
        }
    } catch (e: java.io.IOException) {
        throw AdminException(HttpStatusCode.PayloadTooLarge, "The upload is too large. Audio files can be up to 2 MB")
    }
    return Form(fields, file, fileName)
}

private fun ApplicationCall.contentId(): String = (parameters["id"] ?: "").also {
    if (!app.examelon.server.listening.ListeningBundle.ID.matches(it)) throw AdminException(HttpStatusCode.BadRequest, "Invalid id")
}

private class BundleForm(val bundle: String?, val audio: Map<String, ByteArray>, val status: String)

/** `bundle` is listening.json, each `audio` part is a recording, and `status` (optional) is where new content starts. */
private suspend fun ApplicationCall.readBundleForm(): BundleForm {
    var bundle: String? = null
    val audio = mutableMapOf<String, ByteArray>()
    var status = "draft"
    var total = 0L
    try {
        // A ceiling for the parser; the checks below enforce the real limits as each part is read.
        receiveMultipart(formFieldLimit = ListeningAdmin.MAX_BUNDLE_BYTES + ListeningAdmin.MAX_FILES * ListeningAdmin.MAX_AUDIO_BYTES.toLong()).forEachPart { part ->
            when (part) {
                is PartData.FormItem -> if (part.name == "status") status = part.value.trim()
                is PartData.FileItem -> when (part.name) {
                    "bundle" -> {
                        val bytes = part.provider().readRemaining(ListeningAdmin.MAX_BUNDLE_BYTES + 1L).readByteArray()
                        if (bytes.size > ListeningAdmin.MAX_BUNDLE_BYTES) throw AdminException(HttpStatusCode.PayloadTooLarge, "listening.json is too large")
                        bundle = bytes.decodeToString()
                    }
                    "audio" -> {
                        val name = part.originalFileName.orEmpty()
                        if (audio.size >= ListeningAdmin.MAX_FILES) throw AdminException(HttpStatusCode.PayloadTooLarge, "At most ${ListeningAdmin.MAX_FILES} audio files per import")
                        val bytes = part.provider().readRemaining(ListeningAdmin.MAX_AUDIO_BYTES + 1L).readByteArray()
                        total += bytes.size
                        if (total > ListeningAdmin.MAX_TOTAL_AUDIO_BYTES) throw AdminException(HttpStatusCode.PayloadTooLarge, "The audio files add up to more than ${ListeningAdmin.MAX_TOTAL_AUDIO_BYTES / 1_000_000} MB. Import fewer recordings at a time")
                        audio[name] = bytes
                    }
                }
                else -> {}
            }
            part.dispose()
        }
    } catch (e: java.io.IOException) {
        throw AdminException(HttpStatusCode.PayloadTooLarge, "The upload is too large")
    }
    return BundleForm(bundle, audio, status)
}
