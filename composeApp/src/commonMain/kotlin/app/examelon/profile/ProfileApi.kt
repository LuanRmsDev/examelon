package app.examelon.profile

import app.examelon.core.ApiClient
import app.examelon.shared.api.ProfileRequest
import app.examelon.shared.api.ProfileResponse
import io.ktor.client.call.body
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

/** What the app needs from the server about what the learner said about themselves. A fake stands in for it in tests. */
interface ProfileBackend {
    suspend fun profile(): ProfileResponse
    suspend fun save(request: ProfileRequest): ProfileResponse
}

class ProfileApi(private val api: ApiClient) : ProfileBackend {
    override suspend fun profile(): ProfileResponse = api.get("/v1/me/profile").body()

    override suspend fun save(request: ProfileRequest): ProfileResponse =
        api.put("/v1/me/profile") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()
}
