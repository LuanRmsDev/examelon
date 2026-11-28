package app.examelon.listenrepeat

import app.examelon.AppConfig
import app.examelon.auth.supabase
import app.examelon.shared.api.AttemptResponse
import app.examelon.shared.api.ClipLength
import app.examelon.shared.api.ClipListResponse
import app.examelon.shared.api.FilterOptions
import app.examelon.shared.api.ClipSummary
import io.github.jan.supabase.auth.auth
import io.ktor.client.HttpClient
import io.ktor.client.call.body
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A failure with a message that is safe to show to the learner. */
class ApiException(message: String) : Exception(message)

class ListenRepeatApi(
    private val baseUrl: String = AppConfig.apiBaseUrl,
    private val accessToken: suspend () -> String? = { supabase.auth.currentAccessTokenOrNull() },
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val http = HttpClient { install(ContentNegotiation) { json(json) } }

    /** The CDN URL the server gave for the clip, or the server's own audio endpoint when it has none. */
    fun audioUrl(clip: ClipSummary) = clip.audioUrl ?: "$baseUrl/v1/listen-repeat/clips/${clip.id}/audio"

    suspend fun filterOptions(): FilterOptions = call { http.get("$baseUrl/v1/listen-repeat/filters") }.body()

    /** Clips matching the filters, in random order. An empty filter means "any". */
    suspend fun clips(accents: Set<String> = emptySet(), lengths: Set<ClipLength> = emptySet()): List<ClipSummary> =
        call {
            http.get("$baseUrl/v1/listen-repeat/clips") {
                accents.forEach { parameter("accent", it) }
                lengths.forEach { parameter("length", it.name.lowercase()) }
            }
        }.body<ClipListResponse>().clips

    suspend fun attempt(clipId: String, wav: ByteArray): AttemptResponse {
        val token = accessToken() ?: throw ApiException("Your session has expired. Sign in again.")
        return call {
            http.post("$baseUrl/v1/listen-repeat/clips/$clipId/attempt") {
                bearerAuth(token)
                contentType(ContentType.parse("audio/wav"))
                setBody(wav)
            }
        }.body()
    }

    private suspend fun call(request: suspend () -> HttpResponse): HttpResponse {
        val response = try {
            request()
        } catch (e: Exception) {
            throw ApiException("Can't reach the Examelon server. Check your connection and that the backend is running.")
        }
        if (!response.status.isSuccess()) {
            val message = runCatching { json.parseToJsonElement(response.bodyAsText()).jsonObject["error"]?.jsonPrimitive?.content }.getOrNull()
            throw ApiException(message ?: "Something went wrong (${response.status.value}). Try again.")
        }
        return response
    }
}
