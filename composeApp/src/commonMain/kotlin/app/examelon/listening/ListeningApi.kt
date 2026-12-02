package app.examelon.listening

import app.examelon.AppConfig
import app.examelon.auth.supabase
import app.examelon.listenrepeat.ApiException
import app.examelon.shared.api.CheckRequest
import app.examelon.shared.api.ListeningResult
import app.examelon.shared.api.ListeningTest
import app.examelon.shared.api.ListeningTestList
import app.examelon.shared.api.QuestionReview
import app.examelon.shared.api.SubmitRequest
import io.github.jan.supabase.auth.auth
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** What the listening screens need from the server. A fake stands in for it in tests. */
interface ListeningBackend {
    suspend fun tests(exams: List<String>): ListeningTestList
    suspend fun test(id: String): ListeningTest
    suspend fun check(questionId: String, answer: List<String>): QuestionReview
    suspend fun submit(testId: String, request: SubmitRequest): ListeningResult
}

class ListeningApi(
    private val baseUrl: String = AppConfig.apiBaseUrl,
    private val accessToken: suspend () -> String? = { supabase.auth.currentAccessTokenOrNull() },
) : ListeningBackend {
    private val json = Json { ignoreUnknownKeys = true }
    private val http = HttpClient {
        install(ContentNegotiation) { json(json) }
        install(HttpTimeout) {
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 30_000
            requestTimeoutMillis = 45_000
        }
    }

    // Every listening call needs a signed-in learner: the tests are not served to visitors.
    override suspend fun tests(exams: List<String>): ListeningTestList {
        val token = token()
        return call { http.get("$baseUrl/v1/listening/tests") { bearerAuth(token); exams.forEach { parameter("exam", it) } } }.body()
    }

    override suspend fun test(id: String): ListeningTest {
        val token = token()
        return call { http.get("$baseUrl/v1/listening/tests/$id") { bearerAuth(token) } }.body()
    }

    override suspend fun check(questionId: String, answer: List<String>): QuestionReview {
        val token = token()
        return call {
            http.post("$baseUrl/v1/listening/questions/$questionId/check") {
                bearerAuth(token); contentType(ContentType.Application.Json); setBody(CheckRequest(answer))
            }
        }.body()
    }

    override suspend fun submit(testId: String, request: SubmitRequest): ListeningResult {
        val token = token()
        return call {
            http.post("$baseUrl/v1/listening/tests/$testId/submit") {
                bearerAuth(token); contentType(ContentType.Application.Json); setBody(request)
            }
        }.body()
    }

    private suspend fun token() = accessToken() ?: throw ApiException("Your session has expired. Sign in again.")

    private suspend fun call(request: suspend () -> HttpResponse): HttpResponse {
        val response = try {
            request()
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            throw ApiException("This is taking longer than expected. Try again in a moment.")
        } catch (e: ConnectTimeoutException) {
            throw ApiException("This is taking longer than expected. Try again in a moment.")
        } catch (e: SocketTimeoutException) {
            throw ApiException("This is taking longer than expected. Try again in a moment.")
        } catch (e: Throwable) {
            // Throwable, not Exception: on the web Ktor reports a blocked or failed fetch as a kotlin.Error (JsError).
            println("Examelon API request failed: $e")
            throw ApiException("Can't reach the Examelon server. Check your connection and try again.")
        }
        if (!response.status.isSuccess()) {
            val message = runCatching { json.parseToJsonElement(response.bodyAsText()).jsonObject["error"]?.jsonPrimitive?.content }.getOrNull()
            throw ApiException(message ?: "Something went wrong (${response.status.value}). Try again.")
        }
        return response
    }
}
