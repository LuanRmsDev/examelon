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
            if (credential.payload.subject.isNullOrBlank()) null else JWTPrincipal(credential.payload)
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
