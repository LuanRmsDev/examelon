package app.examelon.core

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.request
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The one JSON configuration of the app: older apps meet newer servers, so unknown fields are ignored. */
val ApiJson = Json { ignoreUnknownKeys = true }

/**
 * The app's only HTTP client for the Examelon server. It owns the timeouts, the JSON setup, the bearer token (added here
 * and nowhere else) and the translation of every failure into an [ApiException] the learner can read.
 *
 * @param accessToken the signed-in learner's token, or null when nobody is signed in.
 */
class ApiClient(
    val baseUrl: String,
    private val accessToken: suspend () -> String?,
    private val http: HttpClient = defaultHttpClient(),
) {
    val json: Json = ApiJson

    /** [auth] false leaves the token off (public endpoints). */
    suspend fun get(path: String, auth: Boolean = true, configure: HttpRequestBuilder.() -> Unit = {}): HttpResponse =
        execute(HttpMethod.Get, path, auth, configure)

    suspend fun post(path: String, auth: Boolean = true, configure: HttpRequestBuilder.() -> Unit = {}): HttpResponse =
        execute(HttpMethod.Post, path, auth, configure)

    suspend fun put(path: String, auth: Boolean = true, configure: HttpRequestBuilder.() -> Unit = {}): HttpResponse =
        execute(HttpMethod.Put, path, auth, configure)

    suspend fun delete(path: String, auth: Boolean = true, configure: HttpRequestBuilder.() -> Unit = {}): HttpResponse =
        execute(HttpMethod.Delete, path, auth, configure)

    // The block is called `configure`, never `build`: inside a request block `build()` is HttpRequestBuilder's own function,
    // which would win over the parameter and silently drop the caller's body, headers and query.
    private suspend fun execute(method: HttpMethod, path: String, auth: Boolean, configure: HttpRequestBuilder.() -> Unit): HttpResponse {
        val token = if (auth) accessToken() ?: throw ApiException("Your session has expired. Sign in again.") else null
        val response = try {
            http.request("$baseUrl$path") {
                this.method = method
                token?.let { bearerAuth(it) }
                configure()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            throw ApiException(SLOW)
        } catch (e: ConnectTimeoutException) {
            throw ApiException(SLOW)
        } catch (e: SocketTimeoutException) {
            throw ApiException(SLOW)
        } catch (e: Throwable) {
            // Throwable, not Exception: on the web Ktor reports a blocked or failed fetch as a kotlin.Error (JsError).
            println("Examelon API request failed: $e")
            throw ApiException("Can't reach the Examelon server. Check your connection and try again.")
        }
        if (!response.status.isSuccess()) {
            val message = runCatching { json.parseToJsonElement(response.bodyAsText()).jsonObject["error"]?.jsonPrimitive?.content }.getOrNull()
            throw ApiException(message ?: "Something went wrong (${response.status.value}). Try again.", response.status.value)
        }
        return response
    }

    private companion object {
        const val SLOW = "This is taking longer than expected. Try again in a moment."
    }
}

fun defaultHttpClient(): HttpClient = HttpClient {
    install(ContentNegotiation) { json(ApiJson) }
    install(HttpTimeout) {
        connectTimeoutMillis = 15_000
        socketTimeoutMillis = 30_000
        requestTimeoutMillis = 45_000
    }
}

/** What the learner reads when the server's answer is not in a form this version of the app understands. */
const val UNREADABLE_ANSWER = "The server's answer could not be read. Reload the app to get the latest version, then try again."

/**
 * The body of a successful answer as [T]. An answer the app cannot read (an older app talking to a newer server, a reply cut off on the
 * way) becomes an [ApiException] like every other failure, so a screen shows an error with "Try again" instead of waiting for ever.
 */
suspend inline fun <reified T> HttpResponse.read(): T = try {
    body<T>()
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    // Throwable, not Exception: on the web a failed decode can arrive as a kotlin.Error.
    println("Examelon API answer could not be read: $e")
    throw ApiException(UNREADABLE_ANSWER)
}
