package app.examelon.server

import app.examelon.server.admin.AdminConfig
import app.examelon.server.admin.AdminDeps
import app.examelon.server.admin.AdminSessions
import app.examelon.server.admin.AdminTokenVerifier
import app.examelon.server.admin.AttemptLimiter
import app.examelon.server.admin.CheckDto
import app.examelon.server.admin.HttpGoTrue
import app.examelon.server.admin.ImportToken
import app.examelon.server.listenrepeat.ListenRepeatAdmin
import app.examelon.server.listening.ListeningAdmin
import app.examelon.server.admin.SystemDto
import app.examelon.server.auth.SessionCheck
import app.examelon.server.auth.SupabaseAuthConfig
import app.examelon.server.db.JdbcSessionCheck
import app.examelon.server.db.Database
import app.examelon.server.db.JdbcAuditLog
import app.examelon.server.db.JdbcClipAdminRepository
import app.examelon.server.db.JdbcClipRepository
import app.examelon.server.db.JdbcListeningRepository
import app.examelon.server.db.ListeningRepository
import app.examelon.server.db.JdbcExerciseRepository
import app.examelon.server.db.JdbcSpeakingRepository
import app.examelon.server.exercises.ExerciseAdmin
import app.examelon.server.exercises.ExerciseRepository
import app.examelon.server.db.JdbcAccountAdmin
import app.examelon.server.db.JdbcAccountDirectory
import app.examelon.server.users.UserAdmin
import app.examelon.server.db.JdbcPlanRepository
import app.examelon.server.db.JdbcProfileRepository
import app.examelon.server.billing.BillingConfig
import app.examelon.server.billing.BillingEventStore
import app.examelon.server.db.JdbcBillingEventStore
import app.examelon.server.db.JdbcPlacementRepository
import app.examelon.server.db.JdbcTestReviewRepository
import app.examelon.server.results.InMemoryTestReviewRepository
import app.examelon.server.results.TestReviewRepository
import app.examelon.server.db.JdbcResultsRepository
import app.examelon.server.placement.InMemoryPlacementRepository
import app.examelon.server.placement.PlacementRepository
import app.examelon.server.db.JdbcUsageRepository
import app.examelon.server.results.InMemoryResultsRepository
import app.examelon.server.results.ResultsRepository
import app.examelon.server.limits.InMemoryUsageRepository
import app.examelon.server.limits.UsageRepository
import app.examelon.server.plan.PlanAdmin
import app.examelon.server.plan.PlanRepository
import app.examelon.server.profile.InMemoryProfileRepository
import app.examelon.server.profile.ProfileRepository
import app.examelon.server.speaking.SpeakingAdmin
import app.examelon.server.speaking.SpeakingRepository
import app.examelon.server.listenrepeat.ClipCatalog
import app.examelon.server.storage.R2Storage
import org.slf4j.LoggerFactory
import java.io.File
import java.lang.management.ManagementFactory
import java.time.Instant

/** What the server runs on: where the clips come from and whether the admin dashboard is on. */
class Wiring(
    val catalog: ClipCatalog,
    val admin: AdminDeps?,
    val sessions: SessionCheck? = null,
    val listening: ListeningRepository? = null,
    val speaking: SpeakingRepository? = null,
    val exercises: ExerciseRepository? = null,
    val plans: PlanRepository? = null,
    val cdnBaseUrl: String? = null,
    /** The free plan's daily counters: in the database in production, in memory when there is none. */
    val usage: UsageRepository = InMemoryUsageRepository(),
    /** Test results and levels: in the database in production, in memory when there is none. */
    val results: ResultsRepository = InMemoryResultsRepository(),
    val testReviews: TestReviewRepository = InMemoryTestReviewRepository(),
    /** The payment webhook: null (off) unless `REVENUECAT_WEBHOOK_SECRET` is set. */
    val billing: BillingConfig? = null,
    val billingEvents: BillingEventStore? = null,
    /** Open placement tests. */
    val placement: PlacementRepository = InMemoryPlacementRepository(),
    /** What learners say about themselves: in the database in production, in memory when there is none. */
    val profiles: ProfileRepository = InMemoryProfileRepository(),
) {
    companion object {
        private val log = LoggerFactory.getLogger(Wiring::class.java)
        private fun env(name: String) = System.getenv(name)?.takeIf { it.isNotBlank() }

        /**
         * Production (`DATABASE_URL` and `R2_PUBLIC_BASE_URL` set): clips from the database, audio from the bucket.
         * Local development without either: the bundled clips. Setting only one of them is a mistake and fails at startup.
         *
         * The dashboard is on only when the e-mails (`ADMIN_EMAILS`), the Supabase key (`SUPABASE_ANON_KEY`) and the
         * R2 write settings are all there; otherwise its routes do not exist at all.
         */
        fun fromEnv(auth: SupabaseAuthConfig): Wiring {
            val cdn = env("R2_PUBLIC_BASE_URL")
            val db = Database.fromEnv()
            if (db == null && cdn == null) {
                if (env("ADMIN_EMAILS") != null) log.warn("ADMIN_EMAILS is set but the dashboard needs DATABASE_URL and R2_PUBLIC_BASE_URL: it is off")
                return Wiring(ClipCatalog.fromResources(), null)
            }
            requireNotNull(db) { "R2_PUBLIC_BASE_URL is set but DATABASE_URL is not" }
            requireNotNull(cdn) { "DATABASE_URL is set but R2_PUBLIC_BASE_URL is not" }
            Database.migrate(db)
            val catalog = ClipCatalog.fromRepository(JdbcClipRepository(db), cdn)
            val listening = JdbcListeningRepository(db)
            val speaking = JdbcSpeakingRepository(db)
            val exercises = JdbcExerciseRepository(db)
            val plans = JdbcPlanRepository(db)
            val billing = BillingConfig.fromEnv()
            if (billing == null) log.info("REVENUECAT_WEBHOOK_SECRET is not set: the payment webhook is off") else log.info("The payment webhook is on at /v1/billing/revenuecat")
            return Wiring(
                catalog, adminOrNull(auth, db, catalog, cdn, listening, speaking, exercises, plans), JdbcSessionCheck(db), listening, speaking, exercises, plans, cdn,
                usage = JdbcUsageRepository(db), results = JdbcResultsRepository(db), testReviews = JdbcTestReviewRepository(db), billing = billing, billingEvents = JdbcBillingEventStore(db),
                placement = JdbcPlacementRepository(db), profiles = JdbcProfileRepository(db),
            )
        }

        private fun adminOrNull(auth: SupabaseAuthConfig, db: javax.sql.DataSource, catalog: ClipCatalog, cdn: String, listening: ListeningRepository, speaking: SpeakingRepository, exercises: ExerciseRepository, plans: PlanRepository): AdminDeps? {
            val emails = env("ADMIN_EMAILS") ?: return null.also { log.info("ADMIN_EMAILS is not set: the admin dashboard is off") }
            val missing = buildList {
                if (env("SUPABASE_ANON_KEY") == null) add("SUPABASE_ANON_KEY")
                addAll(R2Storage.missingSettings())
            }
            if (missing.isNotEmpty()) {
                log.error("The admin dashboard is off: missing {}", missing.joinToString())
                return null
            }
            val bucket = env("R2_BUCKET").orEmpty()
            if (!R2Storage.BUCKET_NAME.matches(bucket)) {
                log.error("The admin dashboard is off: R2_BUCKET [{}] is not a valid bucket name (lowercase letters, digits, hyphens)", bucket)
                return null
            }
            val config = AdminConfig.parse(emails)
            if (config.adminCount == 0) {
                log.error("The admin dashboard is off: ADMIN_EMAILS has no valid e-mail")
                return null
            }
            val store = R2Storage.fromEnv()
            val repository = JdbcClipAdminRepository(db)
            val audit = JdbcAuditLog(db)
            val sessions = AdminSessions()
            val started = Instant.now()
            val whisper = whisperCheck()
            val system = {
                val runtime = Runtime.getRuntime()
                val mb = 1024 * 1024
                SystemDto(
                    version = env("GIT_SHA")?.take(7) ?: "dev",
                    startedAt = started.toString(),
                    uptimeSeconds = ManagementFactory.getRuntimeMXBean().uptime / 1000,
                    heapUsedMb = (runtime.totalMemory() - runtime.freeMemory()) / mb,
                    heapMaxMb = runtime.maxMemory() / mb,
                    database = repository.ping().let { CheckDto(it, if (it) "Schema version ${repository.schemaVersion() ?: "unknown"}" else "Cannot reach the database") },
                    storage = store.problem().let { CheckDto(it == null, it ?: "Bucket reachable") },
                    whisper = whisper(),
                    catalog = CheckDto(catalog.clips.isNotEmpty(), "${catalog.clips.size} clips, read at ${catalog.loadedAt}"),
                    admins = config.adminCount,
                    activeSessions = sessions.activeCount(),
                    mfaRequired = true,
                )
            }
            val importToken = ImportToken.parse(env("LISTENING_IMPORT_TOKEN_SHA256"), env("LISTENING_IMPORT_TOKEN_EXPIRES"))
            if (importToken != null) log.info("The listening import token is on until {}", importToken.expiresAt)
            log.info("The admin dashboard is on for {} admin(s) at /admin", config.adminCount)
            val accounts = JdbcAccountDirectory(db)
            val planAdmin = PlanAdmin(plans, audit, accounts)
            return AdminDeps(
                config = config,
                gotrue = HttpGoTrue(requireNotNull(env("SUPABASE_URL")), requireNotNull(env("SUPABASE_ANON_KEY"))),
                verifier = AdminTokenVerifier(auth),
                sessions = sessions,
                loginLimiter = AttemptLimiter(),
                listenRepeat = ListenRepeatAdmin(repository, audit, store, catalog, cdn),
                listening = ListeningAdmin(listening, audit, store, cdn),
                speaking = SpeakingAdmin(speaking, audit),
                exercises = ExerciseAdmin(exercises, audit, clipExists = { catalog[it] != null }),
                plans = planAdmin,
                users = UserAdmin(accounts, planAdmin, JdbcProfileRepository(db), JdbcResultsRepository(db), audit, JdbcAccountAdmin(db), config::isAdmin),
                audit = audit,
                importToken = importToken,
                system = system,
                publicBaseUrl = cdn,
            )
        }

        /** Whether speech recognition can run here: the model file and the executable are both in place. */
        private fun whisperCheck(): () -> CheckDto = {
            val model = env("WHISPER_MODEL")
            val cli = env("WHISPER_CLI") ?: "whisper-cli"
            val onPath = if (cli.contains('/')) File(cli).canExecute()
            else System.getenv("PATH").orEmpty().split(File.pathSeparator).any { File(it, cli).canExecute() }
            when {
                model == null -> CheckDto(false, "WHISPER_MODEL is not set")
                !File(model).canRead() -> CheckDto(false, "Model file not found")
                !onPath -> CheckDto(false, "$cli is not installed")
                else -> CheckDto(true, "${File(model).name}, ${File(model).length() / (1024 * 1024)} MB")
            }
        }
    }
}
