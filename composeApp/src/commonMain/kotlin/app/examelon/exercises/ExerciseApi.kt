package app.examelon.exercises

import app.examelon.core.ApiClient
import app.examelon.shared.api.ExerciseFacets
import app.examelon.shared.api.ExerciseResult
import app.examelon.shared.api.ExerciseSet
import app.examelon.shared.api.ExerciseSetList
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.ExerciseSubmit
import io.ktor.client.call.body
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

/** Sets asked for at a time. Small on purpose: the bank can be thousands of sets. */
const val SET_PAGE_SIZE = 10

/** What the exercise screens need from the server. A fake stands in for it in tests. */
interface ExerciseBackend {
    suspend fun facets(skill: ExerciseSkill): ExerciseFacets

    /** One page of sets from a random order. The first call (`seed` null) starts an order; send its seed back with the next offset. */
    suspend fun sets(skill: ExerciseSkill, topic: String?, level: String?, seed: Long?, offset: Int, limit: Int = SET_PAGE_SIZE): ExerciseSetList
    suspend fun set(id: String): ExerciseSet
    suspend fun submit(setId: String, request: ExerciseSubmit): ExerciseResult
}

class ExerciseApi(private val api: ApiClient) : ExerciseBackend {
    override suspend fun facets(skill: ExerciseSkill): ExerciseFacets = api.get("/v1/exercises/${skill.wire}/facets").body()

    override suspend fun sets(skill: ExerciseSkill, topic: String?, level: String?, seed: Long?, offset: Int, limit: Int): ExerciseSetList =
        api.get("/v1/exercises/${skill.wire}/sets") {
            topic?.let { parameter("topic", it) }
            level?.let { parameter("level", it) }
            seed?.let { parameter("seed", it) }
            parameter("offset", offset)
            parameter("limit", limit)
        }.body()

    override suspend fun set(id: String): ExerciseSet =
        api.get("/v1/exercises/sets/$id").body<ExerciseSet>().let { s ->
            // A path on the API (no CDN configured) becomes a full address for the player.
            s.copy(items = s.items.map { q -> q.audioUrl?.takeIf { it.startsWith("/") }?.let { q.copy(audioUrl = api.baseUrl + it) } ?: q })
        }

    override suspend fun submit(setId: String, request: ExerciseSubmit): ExerciseResult =
        api.post("/v1/exercises/sets/$setId/submit") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()
}
