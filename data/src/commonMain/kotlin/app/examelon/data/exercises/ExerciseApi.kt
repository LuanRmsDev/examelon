package app.examelon.data.exercises

import app.examelon.core.ApiClient
import app.examelon.core.read
import app.examelon.domain.exercises.ExerciseBackend
import app.examelon.shared.api.ExerciseFacets
import app.examelon.shared.api.ExerciseResult
import app.examelon.shared.api.ExerciseSet
import app.examelon.shared.api.ExerciseSetList
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.ExerciseSubmit
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

class ExerciseApi(private val api: ApiClient) : ExerciseBackend {
    override suspend fun facets(skill: ExerciseSkill): ExerciseFacets = api.get("/v1/exercises/${skill.wire}/facets").read()

    override suspend fun sets(skill: ExerciseSkill, topic: String?, level: String?, seed: Long?, offset: Int, limit: Int): ExerciseSetList =
        api.get("/v1/exercises/${skill.wire}/sets") {
            topic?.let { parameter("topic", it) }
            level?.let { parameter("level", it) }
            seed?.let { parameter("seed", it) }
            parameter("offset", offset)
            parameter("limit", limit)
        }.read()

    override suspend fun set(id: String): ExerciseSet =
        api.get("/v1/exercises/sets/$id").read<ExerciseSet>().let { s ->
            // A path on the API (no CDN configured) becomes a full address for the player.
            s.copy(items = s.items.map { q -> q.audioUrl?.takeIf { it.startsWith("/") }?.let { q.copy(audioUrl = api.baseUrl + it) } ?: q })
        }

    override suspend fun submit(setId: String, request: ExerciseSubmit): ExerciseResult =
        api.post("/v1/exercises/sets/$setId/submit") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.read()
}
