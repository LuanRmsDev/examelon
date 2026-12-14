package app.examelon.server.domain.admin

class GoTrueSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
    val userId: String,
    val email: String?,
    val emailConfirmed: Boolean,
)

class GoTrueFactor(val id: String, val type: String, val verified: Boolean)

class Enrollment(val factorId: String, val qrCode: String, val secret: String)

/** Supabase Auth could not be reached or misbehaved: the caller should say "try again later", not "wrong password". */
class GoTrueUnavailable(message: String, cause: Throwable? = null) : Exception(message, cause)

/** The slice of Supabase Auth (GoTrue) the dashboard sign-in needs. Null results mean "refused". */
interface GoTrue {
    fun passwordLogin(email: String, password: String): GoTrueSession?
    fun refresh(refreshToken: String): GoTrueSession?
    fun factors(accessToken: String): List<GoTrueFactor>
    fun deleteFactor(accessToken: String, factorId: String)
    fun enrollTotp(accessToken: String): Enrollment
    fun challenge(accessToken: String, factorId: String): String?
    fun verify(accessToken: String, factorId: String, challengeId: String, code: String): GoTrueSession?
    fun signOut(accessToken: String)
}
