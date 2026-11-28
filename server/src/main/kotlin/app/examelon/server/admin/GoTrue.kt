package app.examelon.server.admin

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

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

class HttpGoTrue(projectUrl: String, private val apiKey: String) : GoTrue {
    private val base = projectUrl.trimEnd('/') + "/auth/v1"
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()

    override fun passwordLogin(email: String, password: String) =
        session(post("/token?grant_type=password", null, buildJsonObject { put("email", email); put("password", password) }))

    override fun refresh(refreshToken: String) =
        session(post("/token?grant_type=refresh_token", null, buildJsonObject { put("refresh_token", refreshToken) }))

    override fun factors(accessToken: String): List<GoTrueFactor> {
        val user = send(request("/user", accessToken).GET().build()).takeIf { it.first == 200 }?.second?.jsonObject
            ?: throw GoTrueUnavailable("Could not read the user")
        return (user["factors"] as? JsonArray).orEmpty().map { f ->
            val o = f.jsonObject
            GoTrueFactor(o.str("id").orEmpty(), o.str("factor_type").orEmpty(), o.str("status") == "verified")
        }
    }

    override fun deleteFactor(accessToken: String, factorId: String) {
        send(request("/factors/$factorId", accessToken).DELETE().build())
    }

    override fun enrollTotp(accessToken: String): Enrollment {
        val (status, body) = post("/factors", accessToken, buildJsonObject {
            put("factor_type", "totp"); put("friendly_name", "Examelon admin"); put("issuer", "Examelon")
        })
        val o = body?.jsonObject
        val totp = o?.get("totp")?.jsonObject
        if (status !in 200..299 || o == null || totp == null) throw GoTrueUnavailable("Could not start MFA enrollment ($status)")
        return Enrollment(o.str("id").orEmpty(), totp.str("qr_code").orEmpty(), totp.str("secret").orEmpty())
    }

    override fun challenge(accessToken: String, factorId: String): String? {
        val (status, body) = post("/factors/$factorId/challenge", accessToken, buildJsonObject {})
        return if (status in 200..299) body?.jsonObject?.str("id") else null
    }

    override fun verify(accessToken: String, factorId: String, challengeId: String, code: String) =
        session(post("/factors/$factorId/verify", accessToken, buildJsonObject { put("challenge_id", challengeId); put("code", code) }))

    override fun signOut(accessToken: String) {
        runCatching { send(request("/logout?scope=local", accessToken).POST(HttpRequest.BodyPublishers.noBody()).build()) }
    }

    private fun session(response: Pair<Int, JsonElement?>): GoTrueSession? {
        val (status, body) = response
        if (status in 400..499) return null
        val o = body?.jsonObject
        if (status !in 200..299 || o == null) throw GoTrueUnavailable("Supabase Auth answered $status")
        val user = o["user"]?.jsonObject ?: return null
        return GoTrueSession(
            accessToken = o.str("access_token") ?: return null,
            refreshToken = o.str("refresh_token") ?: return null,
            expiresInSeconds = o["expires_in"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 3600,
            userId = user.str("id") ?: return null,
            email = user.str("email"),
            emailConfirmed = !user.str("email_confirmed_at").isNullOrBlank() || !user.str("confirmed_at").isNullOrBlank(),
        )
    }

    private fun post(path: String, token: String?, json: JsonObject) =
        send(request(path, token).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(json.toString())).build())

    private fun request(path: String, token: String?): HttpRequest.Builder =
        HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(10)).header("apikey", apiKey)
            .also { if (token != null) it.header("Authorization", "Bearer $token") }

    private fun send(request: HttpRequest): Pair<Int, JsonElement?> = try {
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        response.statusCode() to runCatching { Json.parseToJsonElement(response.body()) }.getOrNull()
    } catch (e: IOException) {
        throw GoTrueUnavailable("Supabase Auth is not reachable", e)
    } catch (e: InterruptedException) {
        Thread.currentThread().interrupt(); throw GoTrueUnavailable("Interrupted", e)
    }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
}
