package app.examelon.data.profile

import app.examelon.core.ApiClient
import app.examelon.core.read
import app.examelon.domain.profile.ProfileBackend
import app.examelon.shared.api.ProfileRequest
import app.examelon.shared.api.ProfileResponse
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

class ProfileApi(private val api: ApiClient) : ProfileBackend {
    override suspend fun profile(): ProfileResponse = api.get("/v1/me/profile").read()

    override suspend fun save(request: ProfileRequest): ProfileResponse =
        api.put("/v1/me/profile") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.read()
}
