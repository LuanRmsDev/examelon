package app.examelon.listenrepeat

import app.examelon.AppConfig
import app.examelon.core.ApiException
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
import app.examelon.storage.KeyValueStore
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import kotlin.time.Clock
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Clips asked for at a time. Small on purpose: every batch is a request the server pays for. */
const val BATCH_SIZE = 10
private const val FILTERS_KEY = "cache.filters"
private const val FILTERS_TTL_MS = 60 * 60 * 1000L

/** What the Listen & repeat screens need from the server. A fake stands in for it in tests. */
interface ListenRepeatBackend {
    /** The audio URL of a clip: the CDN address the server gave, or the server's own endpoint. */
    fun audioUrl(clip: ClipSummary): String
    suspend fun filterOptions(): FilterOptions
    suspend fun clips(accents: Set<String> = emptySet(), lengths: Set<ClipLength> = emptySet(), seed: Long? = null, offset: Int = 0, limit: Int = BATCH_SIZE): ClipListResponse
    suspend fun attempt(clipId: String, wav: ByteArray): AttemptResponse
}

class ListenRepeatApi(
    /** Where answers are kept between launches. Null caches nothing. */
    private val store: KeyValueStore? = null,
    private val baseUrl: String = AppConfig.apiBaseUrl,
    private val accessToken: suspend () -> String? = { supabase.auth.currentAccessTokenOrNull() },
) : ListenRepeatBackend {
    private val json = Json { ignoreUnknownKeys = true }
    private val http = HttpClient {
        install(ContentNegotiation) { json(json) }
        // Scoring runs speech recognition on the server, which can take well over the 10 seconds some engines allow by default.
        install(HttpTimeout) {
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 60_000
            requestTimeoutMillis = 75_000
        }
    }

    /** The CDN URL the server gave for the clip, or the server's own audio endpoint when it has none. */
    override fun audioUrl(clip: ClipSummary) = clip.audioUrl ?: "$baseUrl/v1/listen-repeat/clips/${clip.id}/audio"

    /**
     * The accents and lengths on offer. Fresh for an hour; when the server cannot be reached the last answer is used
     * however old it is, so Settings and the filters still work offline.
     */
    override suspend fun filterOptions(): FilterOptions {
        cached<FilterOptions>(FILTERS_KEY, maxAgeMs = FILTERS_TTL_MS)?.let { return it }
        return try {
            call { http.get("$baseUrl/v1/listen-repeat/filters") }.body<FilterOptions>().also { remember(FILTERS_KEY, it) }
        } catch (e: ApiException) {
            cached<FilterOptions>(FILTERS_KEY, maxAgeMs = null) ?: throw e
        }
    }

    /**
     * One small batch of clips from a random order. The first call (`seed` null) starts a new order and the answer carries
     * its seed; send that seed back with `offset = nextOffset` for the following batch.
     * Without a connection the last first batch for the same filters is shown instead, so practice can start offline.
     */
    override suspend fun clips(
        accents: Set<String>,
        lengths: Set<ClipLength>,
        seed: Long?,
        offset: Int,
        limit: Int,
    ): ClipListResponse {
        val key = "cache.clips." + accents.sorted().joinToString("|") + "." + lengths.map { it.name }.sorted().joinToString("|")
        return try {
            call {
                http.get("$baseUrl/v1/listen-repeat/clips") {
                    accents.forEach { parameter("accent", it) }
                    lengths.forEach { parameter("length", it.name.lowercase()) }
                    parameter("limit", limit)
                    parameter("offset", offset)
                    seed?.let { parameter("seed", it) }
                }
            }.body<ClipListResponse>().also { if (seed == null) remember(key, it) }
        } catch (e: ApiException) {
            if (seed == null) cached<ClipListResponse>(key, maxAgeMs = null) ?: throw e else throw e
        }
    }

    private inline fun <reified T> cached(key: String, maxAgeMs: Long?): T? {
        val text = store?.getString(key) ?: return null
        return runCatching {
            val entry = json.parseToJsonElement(text).jsonObject
            val savedAt = entry["at"]!!.jsonPrimitive.content.toLong()
            if (maxAgeMs != null && Clock.System.now().toEpochMilliseconds() - savedAt > maxAgeMs) null
            else json.decodeFromJsonElement<T>(entry["value"]!!)
        }.getOrNull()
    }

    private inline fun <reified T> remember(key: String, value: T) {
        val target = store ?: return
        runCatching {
            target.putString(key, buildJsonObject {
                put("at", Clock.System.now().toEpochMilliseconds().toString())
                put("value", json.encodeToJsonElement(value))
            }.toString())
        }
    }

    override suspend fun attempt(clipId: String, wav: ByteArray): AttemptResponse {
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
