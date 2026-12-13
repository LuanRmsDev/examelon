package app.examelon.server

import io.ktor.server.plugins.callid.CallId
import io.ktor.server.plugins.callid.callId
import app.examelon.server.admin.adminRoutes
import app.examelon.server.listening.listeningRoutes
import app.examelon.server.exercises.ExerciseRepository
import app.examelon.server.exercises.ExerciseService
import app.examelon.server.exercises.exerciseRoutes
import app.examelon.server.limits.UsageRepository
import app.examelon.server.limits.UsageService
import app.examelon.server.plan.NoPlans
import app.examelon.server.billing.BillingConfig
import app.examelon.server.billing.BillingEventStore
import app.examelon.server.billing.BillingService
import app.examelon.server.billing.billingRoutes
import app.examelon.server.placement.PlacementRepository
import app.examelon.server.results.InMemoryTestReviewRepository
import app.examelon.server.results.TestReviewRepository
import app.examelon.server.placement.PlacementService
import app.examelon.server.placement.placementRoutes
import app.examelon.server.results.ResultsRepository
import app.examelon.server.results.ResultsService
import app.examelon.server.results.resultsRoutes
import app.examelon.server.plan.PlanRepository
import app.examelon.server.plan.PlanService
import app.examelon.server.profile.InMemoryProfileRepository
import app.examelon.server.profile.ProfileRepository
import app.examelon.server.profile.ProfileService
import app.examelon.server.profile.profileRoutes
import app.examelon.server.plan.planRoutes
import app.examelon.server.speaking.SpeakingRepository
import app.examelon.server.speaking.SpeakingService
import app.examelon.server.speaking.speakingRoutes
import app.examelon.server.listenrepeat.listenRepeatRoutes
import app.examelon.server.admin.AdminDeps
import app.examelon.server.auth.SUPABASE_AUTH
import app.examelon.server.auth.RateLimits
import app.examelon.server.auth.SupabaseAuthConfig
import app.examelon.server.auth.authUser
import app.examelon.server.auth.supabaseJwt
import app.examelon.server.db.ListeningRepository
import app.examelon.server.listening.ListeningService
import app.examelon.server.platform.InvalidInput
import app.examelon.server.platform.LimitReached
import app.examelon.server.platform.PremiumRequired
import app.examelon.server.platform.NotFound
import app.examelon.server.platform.ServerProblem
import app.examelon.server.platform.Unavailable
import app.examelon.server.platform.UpstreamFailure
import app.examelon.server.listenrepeat.ClipCatalog
import app.examelon.server.listenrepeat.Transcriber
import app.examelon.server.listenrepeat.WhisperCliTranscriber
import app.examelon.server.listenrepeat.ListenRepeatService
import app.examelon.shared.api.HealthResponse
import app.examelon.shared.api.LimitReachedError
import app.examelon.shared.api.MeResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.plugins.ContentTransformationException
import kotlinx.coroutines.CancellationException
import app.examelon.server.platform.ApiError
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.authenticate
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.minutes

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    val auth = SupabaseAuthConfig.fromEnv()
    val transcriber = WhisperCliTranscriber.fromEnv()
    val wiring = Wiring.fromEnv(auth)
    auth.sessionCheck = wiring.sessions
    embeddedServer(Netty, port = port, host = "0.0.0.0", module = { module(auth, wiring.catalog, transcriber, wiring.admin, listening = wiring.listening, speaking = wiring.speaking, exercises = wiring.exercises, plans = wiring.plans, profiles = wiring.profiles, usage = wiring.usage, results = wiring.results, testReviews = wiring.testReviews, placementSessions = wiring.placement, billing = wiring.billing, billingEvents = wiring.billingEvents, cdnBaseUrl = wiring.cdnBaseUrl) })
        .start(wait = true)
}

fun Application.module(
    auth: SupabaseAuthConfig,
    clips: ClipCatalog = ClipCatalog.fromResources(),
    transcriber: Transcriber? = null,
    admin: AdminDeps? = null,
    /** Listening practice tests; null when there is no database (local development without one). */
    listening: ListeningRepository? = null,
    /** Speaking practice; null when there is no database (local development without one). */
    speaking: SpeakingRepository? = null,
    /** Grammar, vocabulary and reading sets; null when there is no database. */
    exercises: ExerciseRepository? = null,
    /** Premium plans; null when there is no database, and every learner is then on the free plan. */
    plans: PlanRepository? = null,
    /** What learners say about themselves; kept in memory when there is no database. */
    profiles: ProfileRepository = InMemoryProfileRepository(),
    /** Daily counters for the free plan's limits; null turns the limits off (tests that are about something else). */
    usage: UsageRepository? = null,
    /** The payment webhook's settings and storage; null switches the webhook off (it does not exist then). */
    billing: BillingConfig? = null,
    billingEvents: BillingEventStore? = null,
    /** Open placement tests; null when there is no database (the test is then not offered). */
    placementSessions: PlacementRepository? = null,
    /** Test results and levels; null when there is no database. */
    results: ResultsRepository? = null,
    /** The reviews of finished tests; in memory when there is no database. */
    testReviews: TestReviewRepository = InMemoryTestReviewRepository(),
    /** Where the recordings are served from; needed with [listening]. */
    cdnBaseUrl: String? = null,
    /** Per-account limits on the endpoints that cost something. */
    limits: RateLimits = RateLimits(),
    /** This server's own public origin, e.g. `https://api.examelon.app` (`PUBLIC_ORIGIN`). */
    selfOrigin: String? = System.getenv("PUBLIC_ORIGIN"),
    /** Other origins allowed to call the API from a browser, comma separated (`CORS_ORIGINS`). */
    corsOrigins: String? = System.getenv("CORS_ORIGINS"),
    /** Whether attempts, answers and transcripts of learners are stored. Off: a product decision, to be revisited. */
    recordAttempts: Boolean = false,
) {
    if (clips.canRefresh) {
        // Changes made outside the dashboard (a SQL edit, a second server) reach the apps within minutes.
        launch {
            while (isActive) {
                delay(5.minutes)
                runCatching { clips.refresh() }.onFailure { environment.log.warn("Could not refresh the clip catalog", it) }
            }
        }
    }
    install(ContentNegotiation) { json() }
    install(CallId) {
        // One id per request, echoed in X-Request-Id so a learner's report can be matched to a log line.
        // An id sent by a client is kept only when it is short and plain: it ends up in our logs.
        retrieveFromHeader(HttpHeaders.XRequestId)
        generate { java.util.UUID.randomUUID().toString() }
        verify { it.length in 8..64 && it.all { c -> c.isLetterOrDigit() || c == '-' } }
        replyToHeader(HttpHeaders.XRequestId)
    }
    install(StatusPages) {
        // One error shape for the apps, and nothing about the server's insides in it. Details go to the log only.
        exception<LimitReached> { call, e ->
            call.response.header(HttpHeaders.RetryAfter, java.time.Duration.between(java.time.Instant.now(), e.resetsAt).seconds.coerceAtLeast(1).toString())
            call.respond(HttpStatusCode.TooManyRequests, LimitReachedError(e.message.orEmpty(), metric = e.metric, resetsAt = e.resetsAt.toString()))
        }
        exception<PremiumRequired> { call, e -> call.respond(HttpStatusCode.Forbidden, ApiError(e.message.orEmpty())) }
        exception<NotFound> { call, e -> call.respond(HttpStatusCode.NotFound, ApiError(e.message.orEmpty())) }
        exception<InvalidInput> { call, e -> call.respond(HttpStatusCode.BadRequest, ApiError(e.message.orEmpty())) }
        exception<ServerProblem> { call, e -> call.respond(HttpStatusCode.InternalServerError, ApiError(e.message.orEmpty())) }
        exception<Unavailable> { call, e ->
            e.retryAfterSeconds?.let { call.response.header(HttpHeaders.RetryAfter, it.toString()) }
            call.respond(HttpStatusCode.ServiceUnavailable, ApiError(e.message.orEmpty()))
        }
        exception<UpstreamFailure> { call, e ->
            call.application.environment.log.error("Upstream failure", e.cause ?: e)
            call.respond(HttpStatusCode.BadGateway, ApiError(e.message.orEmpty()))
        }
        exception<BadRequestException> { call, _ -> call.respond(HttpStatusCode.BadRequest, ApiError("Invalid request")) }
        exception<ContentTransformationException> { call, _ -> call.respond(HttpStatusCode.BadRequest, ApiError("Invalid request")) }
        exception<Throwable> { call, cause ->
            if (cause is CancellationException) throw cause
            call.application.environment.log.error("Unhandled error [${call.callId}]: ${call.request.local.method.value} ${call.request.local.uri}", cause)
            call.respond(HttpStatusCode.InternalServerError, ApiError("Something went wrong on the server"))
        }
    }
    install(CORS) {
        // The web app runs on another origin during development (localhost:3000 -> localhost:8080).
        // Native apps are not subject to CORS. Set CORS_ORIGINS="https://app.example.com,..." for deployments.
        val origins = corsOrigins?.split(',')?.map { it.trim().trimEnd('/') }?.filter { it.isNotEmpty() }.orEmpty().toSet()
        val own = selfOrigin?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() }
        // The server's own origin must always pass: browsers send Origin even on same-site module scripts and form
        // posts, and this plugin answers 403 to any origin it does not know, which would lock the admin dashboard out.
        // Localhost is for development only: a deployment (which has a PUBLIC_ORIGIN) never accepts it, even when CORS_ORIGINS is forgotten.
        allowOrigins { origin ->
            origin == own || origin in origins ||
                (own == null && origins.isEmpty() && (origin.startsWith("http://localhost:") || origin.startsWith("http://127.0.0.1:")))
        }
        allowHeader(HttpHeaders.Authorization)
        allowHeader(HttpHeaders.ContentType)
        allowMethod(HttpMethod.Post)
        // The dashboard's own PUT, PATCH and DELETE carry an Origin header too. Only the trusted origins above reach this check,
        // and the admin routes still need the session cookie (SameSite=Strict) and the X-Examelon-Admin header, which no other origin may send.
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Patch)
        allowMethod(HttpMethod.Delete)
    }
    install(Authentication) { supabaseJwt(auth) }
    routing {
        if (admin != null) adminRoutes(admin)
        get("/health") {
            call.respond(HealthResponse(status = "ok", version = "0.1.0"))
        }
        route("/v1") {
            val planService = PlanService(plans ?: NoPlans)
            val usageService = usage?.let { UsageService(planService, it) }
            val listenRepeatService = ListenRepeatService(clips, transcriber, limits.scoringSlots)
            listenRepeatRoutes(listenRepeatService, limits, usageService)
            val exerciseService = exercises?.let { ExerciseService(it, audioUrlOf = { id -> clips[id]?.let { clips.audioUrl(id) ?: "/v1/listen-repeat/clips/$id/audio" } }, recordAttempts = recordAttempts) }
            if (exerciseService != null) exerciseRoutes(exerciseService, limits, usageService)
            if (speaking != null) speakingRoutes(SpeakingService(speaking, transcriber, limits.scoringSlots, recordAttempts = recordAttempts), limits, usageService)
            if (listening != null) listeningRoutes(ListeningService(listening, requireNotNull(cdnBaseUrl) { "listening needs cdnBaseUrl" }, recordAttempts), limits, usageService)
            val resultsService = results?.let { ResultsService(it, reviews = testReviews) }
            planRoutes(planService, limits, usageService, resultsService)
            profileRoutes(ProfileService(profiles), limits)
            if (billing != null && billingEvents != null && plans != null) billingRoutes(BillingService(plans, billingEvents, billing.entitlement), billing)
            if (resultsService != null) resultsRoutes(resultsService, limits)
            if (resultsService != null && exercises != null && exerciseService != null && placementSessions != null) {
                placementRoutes(PlacementService(exercises, exerciseService, placementSessions, resultsService, planService, usageService, clips = clips, speech = listenRepeatService), limits)
            }
            authenticate(SUPABASE_AUTH) {
                get("/me") {
                    val user = call.authUser
                    call.respond(MeResponse(id = user.id, email = user.email))
                }
            }
        }
    }
}
