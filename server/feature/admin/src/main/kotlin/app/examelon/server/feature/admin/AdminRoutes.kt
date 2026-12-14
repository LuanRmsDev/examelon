package app.examelon.server.feature.admin

import app.examelon.server.core.ApiError
import app.examelon.server.domain.admin.AuditLog
import app.examelon.server.domain.admin.GoTrue
import app.examelon.server.domain.admin.SystemDto
import app.examelon.server.domain.exercises.ExerciseAdmin
import app.examelon.server.domain.listening.ListeningAdmin
import app.examelon.server.domain.listenrepeat.ListenRepeatAdmin
import app.examelon.server.domain.speaking.SpeakingAdmin
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.server.application.install
import io.ktor.server.http.content.staticResources
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route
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
    /** The speaking prompts part of the dashboard; null leaves its routes out. */
    val speaking: SpeakingAdmin? = null,
    /** The grammar, vocabulary and reading sets part of the dashboard; null leaves its routes out. */
    val exercises: ExerciseAdmin? = null,
    /** The plans part of the dashboard (grant or remove premium by hand); null leaves its routes out. */
    val plans: app.examelon.server.domain.plan.PlanAdmin? = null,
    /** The Users page of the dashboard (every learner, one in full); null leaves its routes out. */
    val users: app.examelon.server.domain.users.UserAdmin? = null,
    val audit: AuditLog,
    /** Lets a script load listening content (and nothing else); null when not configured. */
    val importToken: ImportToken? = null,
    val system: () -> SystemDto,
    val publicBaseUrl: String,
    val clock: Clock = Clock.systemUTC(),
)

private val indexHtml: ByteArray by lazy {
    requireNotNull(AdminDeps::class.java.classLoader.getResourceAsStream("admin/index.html")) { "admin/index.html is missing" }.use { it.readBytes() }
}

private val docsHtml: ByteArray by lazy {
    requireNotNull(AdminDeps::class.java.classLoader.getResourceAsStream("admin/docs.html")) { "admin/docs.html is missing" }.use { it.readBytes() }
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
