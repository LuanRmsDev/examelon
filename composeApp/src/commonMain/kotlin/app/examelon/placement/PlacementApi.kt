package app.examelon.placement

import app.examelon.core.ApiClient
import app.examelon.shared.api.PlacementResult
import app.examelon.shared.api.PlacementSession
import app.examelon.shared.api.PlacementSubmit
import io.ktor.client.call.body
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

/** What the placement test needs from the server. A fake stands in for it in tests. */
interface PlacementBackend {
    /** Builds the test. It counts as the day's test from here, so call it only when the learner chose to start. */
    suspend fun start(): PlacementSession
    suspend fun submit(sessionId: String, request: PlacementSubmit): PlacementResult
}

class PlacementApi(private val api: ApiClient) : PlacementBackend {
    override suspend fun start(): PlacementSession =
        api.post("/v1/placement/start").body<PlacementSession>().let { s ->
            // A path on the API (no CDN configured) becomes a full address for the player.
            s.copy(parts = s.parts.map { p -> p.copy(set = p.set.copy(items = p.set.items.map { q -> q.audioUrl?.takeIf { it.startsWith("/") }?.let { q.copy(audioUrl = api.baseUrl + it) } ?: q })) })
        }

    override suspend fun submit(sessionId: String, request: PlacementSubmit): PlacementResult =
        api.post("/v1/placement/$sessionId/submit") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()
}
