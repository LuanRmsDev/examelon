package app.examelon.server.auth

import com.auth0.jwk.JwkProvider
import com.auth0.jwk.JwkProviderBuilder
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.AuthenticationConfig
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.auth.principal
import java.net.URI
import java.util.concurrent.TimeUnit

/** Name of the authentication provider; use it in `authenticate(SUPABASE_AUTH) { ... }`. */
const val SUPABASE_AUTH = "supabase"

/**
 * Whether the login session a token belongs to still exists. A signed token stays valid until it expires (up to an
 * hour), so without this a deleted or signed-out account could keep calling the API until then.
 */
fun interface SessionCheck {
    fun isActive(sessionId: String): Boolean
}

/**
 * How the server verifies access tokens issued by Supabase Auth.
 *
 * Tokens are signed with the project's asymmetric signing keys and checked against its public
 * JWKS, so the server never needs a Supabase secret.
 */
class SupabaseAuthConfig(
    val issuer: String,
    val jwkProvider: JwkProvider,
    val audience: String = "authenticated",
) {
    /** When set, a token is also refused once its session is gone. Null checks the signature and expiry only. */
    @Volatile var sessionCheck: SessionCheck? = null

    companion object {
        /** Builds the config from `SUPABASE_URL`, e.g. `https://<project-ref>.supabase.co`. */
        fun fromEnv(): SupabaseAuthConfig {
            val url = System.getenv("SUPABASE_URL")?.trimEnd('/')
            require(!url.isNullOrBlank()) {
                "SUPABASE_URL is not set. Example: SUPABASE_URL=https://<project-ref>.supabase.co"
            }
            return forProject(url)
        }

        fun forProject(projectUrl: String): SupabaseAuthConfig {
            val issuer = "$projectUrl/auth/v1"
            val jwks = JwkProviderBuilder(URI("$issuer/.well-known/jwks.json").toURL())
                // Supabase caches JWKS for up to ~20 minutes; refreshing on an unknown kid is still allowed.
                .cached(10, 15, TimeUnit.MINUTES)
                .rateLimited(10, 1, TimeUnit.MINUTES)
                .build()
            return SupabaseAuthConfig(issuer = issuer, jwkProvider = jwks)
        }
    }
}

fun AuthenticationConfig.supabaseJwt(config: SupabaseAuthConfig) {
    jwt(SUPABASE_AUTH) {
        realm = "examelon"
        verifier(config.jwkProvider, config.issuer) {
            withAudience(config.audience)
            acceptLeeway(5)
        }
        validate { credential ->
            // `sub` is the Supabase user ID; anonymous or service tokens without it are rejected.
            val payload = credential.payload
            if (payload.subject.isNullOrBlank()) return@validate null
            // Anonymous sign-ins get the same audience as real accounts. Examelon has no anonymous users.
            if (payload.getClaim("is_anonymous").asBoolean() == true) return@validate null
            // Supabase user tokens carry the id of the session they were issued for (`session_id`).
            val check = config.sessionCheck
            if (check != null) {
                val session = payload.getClaim("session_id").asString()
                if (session.isNullOrBlank() || !check.isActive(session)) return@validate null
            }
            JWTPrincipal(payload)
        }
    }
}

/** The authenticated user, available inside `authenticate(SUPABASE_AUTH)` routes. */
data class AuthUser(val id: String, val email: String?)

val ApplicationCall.authUser: AuthUser
    get() {
        val payload = requireNotNull(principal<JWTPrincipal>()) { "Route is not behind authenticate()" }.payload
        return AuthUser(id = payload.subject, email = payload.getClaim("email").asString())
    }
